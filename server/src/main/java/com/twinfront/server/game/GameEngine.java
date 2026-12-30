package com.twinfront.server.game;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;
import static com.twinfront.shared.game.CommandResult.Code.*;

/**
 * 每场比赛对应一个权威模拟实例，所有公开操作均在该实例上同步。
 * 房间服务负责验证玩家身份、对网络请求 ID 去重，并按顺序处理命令，
 * 在 advanceTick() 前执行命令，每 50 毫秒推进一次逻辑帧。客户端不得提供生命值或资源余额。
 */
public final class GameEngine {
    public record PlayerSpec(String playerId, int slot, FactionType faction) {
        public PlayerSpec {
            if(playerId==null || playerId.isBlank() || (slot!=1 && slot!=2) || faction==null)
                throw new IllegalArgumentException("Invalid player");
        }
    }
    public record TickUpdate(long tick, List<GameEvent> events, GameSnapshot snapshot) {
        public TickUpdate { events=List.copyOf(events); }
    }
    private static final class PlayerData {
        final PlayerSpec spec;
        final EnumMap<ResourceType,Integer> resources=new EnumMap<>(ResourceType.class);
        final EnumMap<ResourceType,Long> gathered=new EnumMap<>(ResourceType.class);
        long unitsTrained,unitsLost,buildingsCompleted,buildingsLost,damageDealt;
        int peakPopulation;
        PlayerData(PlayerSpec s, Map<String,Integer> start) {
            spec=s; for(var r:ResourceType.values()){
                resources.put(r,start.get(r.name().toLowerCase(Locale.ROOT)));gathered.put(r,0L);
            }
        }
    }
    private abstract static class Entity {
        final long id; final PlayerData owner;
        GridCell pos; int hp; final int maxHp;
        Entity(long id,PlayerData owner,GridCell p,int hp) { this.id=id;this.owner=owner;pos=p;this.hp=maxHp=hp; }
    }
    private static final class U extends Entity {
        final UnitType type; final UnitConfig cfg;
        UnitState state=UnitState.IDLE; Facing facing=Facing.SOUTH;
        Long target, pendingKeep, garrisonedIn; GridCell destination, groupAnchor;
        final Deque<GridCell> path=new ArrayDeque<>();
        double moveCredit;
        int gatherTicks, cooldown, groupRadius;
        long retryPathAt, blockedSince, autoScanAt;
        GridCell autoOrigin;
        boolean autoHold;
        U(long id,PlayerData owner,GridCell p,UnitType t,UnitConfig cfg) {
            super(id,owner,p,cfg.hp);type=t;this.cfg=cfg;
        }
    }
    private static final class B extends Entity {
        final BuildingType type; final BuildingConfig cfg; final int rotationDegrees;
        int progress, cooldown; Long builder, garrisonedCommander; boolean open;
        final Deque<TrainingReservation> queue=new ArrayDeque<>();
        B(long id,PlayerData owner,GridCell p,BuildingType t,BuildingConfig cfg) {
            this(id,owner,p,t,cfg,0);
        }
        B(long id,PlayerData owner,GridCell p,BuildingType t,BuildingConfig cfg,int rotationDegrees) {
            super(id,owner,p,cfg.hp);type=t;this.cfg=cfg;this.rotationDegrees=rotationDegrees;
        }
        GridCell topLeft() { return pos; }
        List<GridCell> cells() {
            GridCell a=topLeft(); List<GridCell> l=new ArrayList<>();
            for(int y=0;y<cfg.footprintH;y++)for(int x=0;x<cfg.footprintW;x++)l.add(new GridCell(a.x()+x,a.y()+y));
            return l;
        }
        int distance(GridCell p) {
            GridCell a=topLeft();
            int dx=Math.max(0,Math.max(a.x()-p.x(),p.x()-(a.x()+cfg.footprintW-1)));
            int dy=Math.max(0,Math.max(a.y()-p.y(),p.y()-(a.y()+cfg.footprintH-1)));
            return dx+dy;
        }
    }
    /** 已扣费但尚未出生的预约；队首倒计时归零后仍需等待合法出口。 */
    private static final class TrainingReservation {
        final UnitType type;
        final int populationCost;
        int remaining;
        TrainingReservation(UnitType type,int remaining,int populationCost){
            this.type=type;this.remaining=remaining;this.populationCost=populationCost;
        }
    }
    private static final class R {
        final long id; final ResourceType type; final GridCell pos; final int initial;
        int remaining;
        R(long id,MapConfig.ResourceNode r){this.id=id;type=ResourceType.valueOf(r.type.toUpperCase(Locale.ROOT));pos=new GridCell(r.x,r.y);initial=remaining=r.amount;}
    }
    private final GameConfig config;
    private final WorldMap world;
    private final String gameId,mapId,mapVersion,mapHash;
    private final Map<String,PlayerData> players=new LinkedHashMap<>();
    private final Map<Long,U> units=new LinkedHashMap<>();
    private final Map<Long,B> buildings=new LinkedHashMap<>();
    private final Map<Long,R> nodes=new LinkedHashMap<>();
    private final Map<GridCell,U> unitAt=new HashMap<>();
    private final Map<GridCell,B> buildingAt=new HashMap<>();
    private final Set<String> surrender=new HashSet<>(), timeout=new HashSet<>();
    private final List<GameEvent> events=new ArrayList<>();
    private long lastId,lastEventId,tick;
    private Outcome outcome;

    public static GameEngine createDefault(String gameId,PlayerSpec first,PlayerSpec second) throws IOException {
        byte[] data;
        try(var in=GameEngine.class.getClassLoader().getResourceAsStream("maps/default.json")) {
            if(in==null)throw new IOException("Map not found");
            data=in.readAllBytes();
        }
        String hash;
        try(var in=GameEngine.class.getClassLoader().getResourceAsStream("maps/default.sha256")){
            if(in==null)throw new IOException("Map digest not found");
            hash=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).trim().split("\\s+")[0];
        }
        return createValidated(gameId,ConfigLoader.loadGameConfigFromResource("config/game-config.json"),data,hash,first,second);
    }

    /** 正式比赛：使用成员4的规范化摘要与配置验证，摘要必须与实际地图内容一致。 */
    public static GameEngine createValidated(String gameId,GameConfig cfg,byte[] mapJson,String expectedHash,
                                             PlayerSpec first,PlayerSpec second) throws IOException {
        if(cfg==null || mapJson==null || expectedHash==null || !expectedHash.matches("[0-9a-fA-F]{64}"))
            throw new IllegalArgumentException("Missing configuration, map or invalid SHA-256");
        byte[] bytes=mapJson.clone();
        String actual=ConfigLoader.mapContentSha256(new java.io.ByteArrayInputStream(bytes));
        if(!actual.equalsIgnoreCase(expectedHash))throw new IllegalArgumentException("Map SHA-256 mismatch");
        MapConfig map;
        GameConfig copy=new ObjectMapper().convertValue(cfg,GameConfig.class);
        try {
            map=ConfigLoader.loadMap(new java.io.ByteArrayInputStream(bytes));
            ConfigLoader.validateAll(copy,map);
        } catch(NullPointerException e){throw new IllegalArgumentException("Incomplete map or configuration",e);}
        GameEngine engine=new GameEngine(gameId,copy,map,actual,first,second);
        engine.world.validateCompetitive(map,engine.config);
        return engine;
    }

    /** 包内测试入口：仅用于可控的非正式比赛场景，不对网络层公开。 */
    GameEngine(String gameId,GameConfig cfg,MapConfig map,String mapHash,PlayerSpec a,PlayerSpec b) {
        if(gameId==null || gameId.isBlank() || a==null || b==null || a.slot()==b.slot()
                || a.playerId().equals(b.playerId()))
            throw new IllegalArgumentException("Two different players and slots required");
        if(cfg==null||map==null)throw new IllegalArgumentException("Missing configuration or map");
        this.gameId=gameId; this.mapId=map.id; this.mapVersion=map.version; this.mapHash=Objects.requireNonNull(mapHash);
        config=new ObjectMapper().convertValue(cfg,GameConfig.class);
        validateEconomy(config);
        if(config.tickRate!=20 || config.tickMs!=50 || config.maxPopulation!=200 || config.maxTrainingQueue!=5 || config.maxMatchTicks!=36000 || config.snapshotEveryTicks!=2)
            throw new IllegalArgumentException("Invalid SRS core limits");
        world=new WorldMap(map);
        if(map.initialBuildings==null||map.initialUnits==null||map.initialCommanders==null)
            throw new IllegalArgumentException("Missing starting entities");
        for(PlayerSpec p:List.of(a,b).stream().sorted(Comparator.comparingInt(PlayerSpec::slot)).toList())
            players.put(p.playerId(),new PlayerData(p,config.startingResources));
        for(var n:map.resources){R r=new R(++lastId,n);nodes.put(r.id,r);}
        for(var x:map.initialBuildings){
            PlayerData owner=slot(x.ownerSlot);
            B build=new B(++lastId,owner,new GridCell(x.x,x.y),buildingType(x.type),config.buildings.get(x.type));
            for(GridCell p:build.cells())if(!world.buildable(p)||buildingAt.containsKey(p))throw new IllegalArgumentException("Invalid initial building");
            build.progress=duration(build);add(build);
        }
        for(var x:map.initialUnits) {
            GridCell p=new GridCell(x.x,x.y);
            if(!passable(p,null))throw new IllegalArgumentException("Invalid initial unit");
            PlayerData owner=slot(x.ownerSlot);
            UnitType type=unitType(x.type);
            if(!correctFaction(uc(type).faction,owner))throw new IllegalArgumentException("Invalid initial faction");
            spawn(owner,type,p);
        }
        // 正式地图单独保存统帅出生格，类型取决于玩家锁定的阵营。
        for(var x:map.initialCommanders){
            GridCell p=new GridCell(x.x,x.y);
            if(!passable(p,null))throw new IllegalArgumentException("Invalid commander position");
            PlayerData owner=slot(x.ownerSlot);
            spawn(owner,unitType(config.factions.get(owner.spec.faction().name()).commander),p);
        }
        for(PlayerData p:players.values())if(keepCount(p)!=1 || units.values().stream().filter(u->u.owner==p&&u.type==UnitType.WORKER).count()!=2
                || population(p)!=3 || units.values().stream().filter(u->u.owner==p&&isCommander(u.type)).count()!=1)throw new IllegalArgumentException("Expected one Keep, two Workers and one Commander per player");
        for(PlayerData p:players.values())p.peakPopulation=population(p);
    }
    /** 先校验全部资源键和值，避免扣费途中才发现非法配置造成半完成事务。 */
    private static void validateEconomy(GameConfig cfg) {
        Set<String> keys=new HashSet<>();
        for(ResourceType r:ResourceType.values())keys.add(r.name().toLowerCase(Locale.ROOT));
        if(cfg.startingResources==null||!cfg.startingResources.keySet().equals(keys)
                || cfg.startingResources.values().stream().anyMatch(v->v==null||v<0)
                || cfg.workerGatherIntervalSeconds<=0||cfg.workerGatherAmount<=0
                || (long)cfg.workerGatherIntervalSeconds*cfg.tickRate>Integer.MAX_VALUE
                || cfg.units==null||cfg.buildings==null)
            throw new IllegalArgumentException("Invalid economy configuration");
        for(var u:cfg.units.values()){
            if(u==null)throw new IllegalArgumentException("Invalid unit configuration");
            validateCost(u.cost,keys);
            // 每个单位占一人口；训练时间必须能够安全转换为正整数 Tick。
            if(u.populationCost!=1 || u.hp<=0 || u.moveSpeed<0 || u.attack<0
                    || u.attackRange<0 || u.attackCooldownMs<0
                    || (u.trainable && (u.trainingTimeSeconds<=0
                    || (long)u.trainingTimeSeconds*cfg.tickRate>Integer.MAX_VALUE)))
                throw new IllegalArgumentException("Invalid unit attributes or training duration");
        }
        for(var entry:cfg.buildings.entrySet()){
            var b=entry.getValue();
            if(b==null||b.hp<=0||b.footprintW<=0||b.footprintW>160||b.footprintH<=0||b.footprintH>160
                    ||b.maxPerPlayer< -1||b.buildTimeSeconds<0
                    ||(!"keep".equals(entry.getKey())&&b.buildTimeSeconds==0)
                    ||(long)b.buildTimeSeconds*cfg.tickRate>Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid building attributes or construction duration");
            validateCost(b.cost,keys);
        }
    }
    private static void validateCost(Map<String,Integer> cost,Set<String> keys) {
        if(cost==null||!keys.containsAll(cost.keySet())||cost.values().stream().anyMatch(v->v==null||v<0))
            throw new IllegalArgumentException("Invalid resource cost");
    }
    private PlayerData slot(int slot){return players.values().stream().filter(p->p.spec.slot()==slot).findFirst().orElseThrow(()->new IllegalArgumentException("Invalid player slot"));}
    private static String key(Enum<?> t) {
        String[] parts=t.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder s=new StringBuilder(parts[0]);for(int i=1;i<parts.length;i++)s.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));return s.toString();
    }
    private static UnitType unitType(String s){return Arrays.stream(UnitType.values()).filter(t->key(t).equals(s)).findFirst().orElseThrow();}
    private static BuildingType buildingType(String s){return Arrays.stream(BuildingType.values()).filter(t->key(t).equals(s)).findFirst().orElseThrow();}
    private UnitConfig uc(UnitType t){return config.units.get(key(t));}
    private BuildingConfig bc(BuildingType t){return config.buildings.get(key(t));}
    private int duration(B b){return b.cfg.buildTimeSeconds*config.tickRate;}
    private boolean complete(B b){return b.progress>=duration(b);}
    private int cooldown(int ms){return (int)(((long)ms+config.tickMs-1)/config.tickMs);}
    private void add(B b){buildings.put(b.id,b);for(GridCell p:b.cells())buildingAt.put(p,b);}
    private U spawn(PlayerData p,UnitType t,GridCell pos){U u=new U(++lastId,p,pos,t,uc(t));units.put(u.id,u);unitAt.put(pos,u);return u;}
    private boolean passable(GridCell p,U self){
        if(!world.walkable(p))return false;
        B b=buildingAt.get(p); if(b!=null && !(b.type==BuildingType.GATE&&b.open&&complete(b)))return false;
        U u=unitAt.get(p);return u==null||u==self;
    }
    private boolean canStep(U u,GridCell next){
        return Pathfinder.canStep(world,u.pos,next,p->passable(p,u));
    }
    /** 四方向资源映射：比较位移绝对值，45度时X轴优先；面对同格时保留原方向。 */
    private void face(U u,GridCell p){
        int dx=p.x()-u.pos.x(),dy=p.y()-u.pos.y();
        if(dx==0&&dy==0)return;
        u.facing=Math.abs(dx)>=Math.abs(dy)?(dx>0?Facing.EAST:Facing.WEST):(dy>0?Facing.SOUTH:Facing.NORTH);
    }
    private void faceTarget(U u,Entity e){
        if(e instanceof B b){
            // 面向建筑占地范围中离自身最近的点，而非固定左上角。
            var p=b.topLeft();
            face(u,new GridCell(Math.clamp(u.pos.x(),p.x(),p.x()+b.cfg.footprintW-1),
                    Math.clamp(u.pos.y(),p.y(),p.y()+b.cfg.footprintH-1)));
        }else face(u,e.pos);
    }
    private String shortage(PlayerData p,Map<String,Integer> cost) {
        List<String> missing=new ArrayList<>();
        for(ResourceType r:ResourceType.values()){
            int need=cost.getOrDefault(r.name().toLowerCase(Locale.ROOT),0)-p.resources.get(r);
            if(need>0)missing.add(r.name()+": "+need);
        }
        return String.join(", ",missing);
    }
    private void charge(PlayerData p,Map<String,Integer> cost) {
        for(var e:cost.entrySet())p.resources.compute(ResourceType.valueOf(e.getKey().toUpperCase(Locale.ROOT)),(k,v)->v-e.getValue());
    }
    private int population(PlayerData p){return units.values().stream().filter(u->u.owner==p).mapToInt(u->u.cfg.populationCost).sum();}
    private int reserved(PlayerData p){return buildings.values().stream().filter(b->b.owner==p).flatMap(b->b.queue.stream()).mapToInt(t->t.populationCost).sum();}
    private static boolean isCommander(UnitType t){return t==UnitType.SULTAN||t==UnitType.EMPEROR;}
    private int keepCount(PlayerData p){return (int)buildings.values().stream().filter(b->b.owner==p&&b.type==BuildingType.KEEP).count();}
    private boolean correctFaction(String faction,PlayerData p){return faction==null||faction.equals("BOTH")||faction.equals(p.spec.faction().name());}
    private CommandResult reject(CommandResult.Code c,String m){return CommandResult.reject(c,m);}
    private void emit(GameEvent.Type t,long entity,String player,String detail){events.add(new GameEvent(++lastEventId,tick,t,entity,player,detail));}
    private void idle(U u){
        if(u.state==UnitState.BUILDING && u.target!=null){
            B b=buildings.get(u.target);if(b!=null&&Objects.equals(b.builder,u.id))b.builder=null;
        }
        u.autoOrigin=null;u.autoScanAt=Math.max(u.autoScanAt,tick+1);u.pendingKeep=null;u.state=UnitState.IDLE;u.path.clear();u.target=null;u.destination=null;u.groupAnchor=null;u.groupRadius=0;u.blockedSince=0;u.moveCredit=0;u.gatherTicks=0;u.retryPathAt=0;
    }
    private void order(U u,UnitState state,Long target,GridCell goal,List<GridCell> path){
        idle(u);u.autoHold=false;u.state=state;u.target=target;u.destination=goal;u.path.addAll(path);
    }
    private List<GridCell> find(U u,Predicate<GridCell> goal){return Pathfinder.find(world,u.pos,goal,p->passable(p,u));}
    private Entity entity(long id){Entity e=units.get(id);return e instanceof U u&&u.state==UnitState.GARRISONED?null:e!=null?e:buildings.get(id);}
    private int distance(GridCell p,Entity e){return e instanceof B b?b.distance(p):p.distance(e.pos);}
    private CommandResult ownerError(Entity e,PlayerData p){return p==null?reject(BAD_REQUEST,"Invalid player"):e==null?reject(BAD_REQUEST,"Entity no longer exists"):e.owner!=p?reject(NOT_OWNER,"Entity belongs to another player"):null;}

    /** 由可信的房间命令分发器在下一逻辑帧之前调用。 */
    public synchronized CommandResult execute(String playerId,GameCommand c){
        if(outcome!=null)return reject(MATCH_ENDED,"Match finished");
        PlayerData p=players.get(playerId);
        if(p==null || c==null || c.type()==null)return reject(BAD_REQUEST,"Invalid player or command");
        if(c.type()==GameCommand.Type.SURRENDER){surrender.add(playerId);return CommandResult.ok();}
        if(c.type()==GameCommand.Type.TRAIN || c.type()==GameCommand.Type.SET_GATE){
            B b=buildings.get(c.actorId());CommandResult err=ownerError(b,p);if(err!=null)return err;
            return c.type()==GameCommand.Type.TRAIN?train(b,c.unitType()):gate(b,c.open());
        }
        U u=units.get(c.actorId());CommandResult err=ownerError(u,p);if(err!=null)return err;
        if(u.state==UnitState.GARRISONED&&c.type()!=GameCommand.Type.EXIT_KEEP)
            return reject(INVALID_GARRISON,"Commander is inside Keep");
        return switch(c.type()){
            case ENTER_KEEP -> enterKeep(u,c.targetId());
            case EXIT_KEEP -> exitKeep(u,c.targetId());
            case MOVE_UNIT -> move(u,c.position());
            case GATHER -> gather(u,c.targetId());
            case BUILD -> build(u,c.buildingType(),c.position(),c.rotationDegrees(),false);
            case RESUME_BUILD -> resume(u,c.targetId());
            case ATTACK -> attack(u,c.targetId());
            case STOP -> {idle(u);u.autoHold=true;yield CommandResult.ok();}
            default -> reject(BAD_REQUEST,"Unsupported command");
        };
    }
    /** 仅在 30 秒重连窗口到期时由可信网络层调用。 */
    public synchronized CommandResult disconnectTimeout(String playerId){
        if(outcome!=null)return reject(MATCH_ENDED,"Match finished");
        if(!players.containsKey(playerId))return reject(BAD_REQUEST,"Invalid player");
        timeout.add(playerId);return CommandResult.ok();
    }
    private CommandResult move(U u,GridCell p){
        if(!world.contains(p))return reject(INVALID_POSITION,"Destination outside map");
        if(!passable(p,u))return reject(INVALID_POSITION,"Destination blocked");
        // 单体移动也遵守群体目标预留，避免两个任务争用同一目的格。
        if(destinationReserved(p,u))return reject(INVALID_POSITION,"Destination reserved");
        List<GridCell> path=Pathfinder.to(world,u.pos,p,c->passable(c,u));
        if(path==null)return reject(NO_PATH,"No path to destination");
        order(u,UnitState.MOVING,null,p,path);if(path.isEmpty())idle(u);return CommandResult.ok();
    }
    private boolean destinationReserved(GridCell p,U self){
        return units.values().stream().anyMatch(other->other!=self&&other.state==UnitState.MOVING&&p.equals(other.destination));
    }
    /** Stable for one synchronous search; avoid scanning every unit for every candidate cell. */
    private Set<GridCell> reservedDestinations(U self){
        Set<GridCell> result=new HashSet<>();
        for(U other:units.values())
            if(other!=self&&other.state==UnitState.MOVING&&other.destination!=null)result.add(other.destination);
        return result;
    }
    /** 群体移动按稳定 ID 顺序独立处理，为单位分配不同的最近可达空闲目标格。 */
    public synchronized Map<Long,CommandResult> moveGroup(String playerId,Collection<Long> ids,GridCell target){
        Map<Long,CommandResult> results=new LinkedHashMap<>();
        if(ids==null)return Collections.emptyMap();
        var sorted=ids.stream().filter(Objects::nonNull).distinct().sorted().toList();
        // 网络层校验请求格式；引擎同时防止超出 SRS 单条命令的 200 个不同 ID。
        if(sorted.size()>200){
            for(Long id:sorted)results.put(id,reject(BAD_REQUEST,"Group exceeds 200 units"));
            return Collections.unmodifiableMap(results);
        }
        // 规划阶段允许经过同一批合法成员当前所在格（这些单位将移动）。
        // 实际每一步仍必须通过 passable 检查，不能穿过任何占位。
        Set<U> selected=new HashSet<>();
        for(Long id:sorted){U member=units.get(id);if(member!=null&&member.state!=UnitState.GARRISONED&&member.owner==players.get(playerId))selected.add(member);}
        // 目标区域随有效成员数扩大，区域外可达格不作为命令成功的依据。
        int targetRadius=Math.max(4,(int)Math.ceil(Math.sqrt(selected.size()))+2);
        for(Long id:sorted){
            U u=units.get(id);
            CommandResult err=outcome!=null?reject(MATCH_ENDED,"Match finished"):ownerError(u,players.get(playerId));
            if(err!=null){results.put(id,err);continue;}
            if(u.state==UnitState.GARRISONED){results.put(id,reject(INVALID_GARRISON,"Commander is inside Keep"));continue;}
            if(!world.contains(target)){results.put(id,reject(INVALID_POSITION,"Destination outside map"));continue;}
            Set<GridCell> reservedGoals=reservedDestinations(u);
            List<GridCell> path=Pathfinder.closest(world,u.pos,target,p->{
                if(passable(p,u))return true;
                B b=buildingAt.get(p);
                return world.walkable(p)&&(b==null||b.type==BuildingType.GATE&&b.open&&complete(b))
                        &&selected.contains(unitAt.get(p));
            },p->passable(p,u)&&!reservedGoals.contains(p)
                    &&(!p.equals(u.pos)||p.equals(target)),targetRadius);
            if(path==null||path.isEmpty()&&!u.pos.equals(target)){results.put(id,reject(NO_PATH,"No reachable group destination"));continue;}
            GridCell goal=path.isEmpty()?u.pos:path.getLast();
            order(u,UnitState.MOVING,null,goal,path);
            if(path.isEmpty())idle(u);else u.groupAnchor=target;
            results.put(id,CommandResult.ok());
        }
        int radius=0;
        for(U member:selected)if(results.get(member.id)!=null&&results.get(member.id).accepted())
            radius=Math.max(radius,(member.destination==null?member.pos:member.destination).distance(target));
        for(U member:selected)if(results.get(member.id)!=null&&results.get(member.id).accepted()&&target!=null&&target.equals(member.groupAnchor))member.groupRadius=radius+2;
        return Collections.unmodifiableMap(results);
    }
    private CommandResult gather(U u,long node){
        if(u.type!=UnitType.WORKER)return reject(BAD_REQUEST,"Only workers gather");
        R r=nodes.get(node);if(r==null)return reject(BAD_REQUEST,"Resource not found");
        if(r.remaining<=0)return reject(INVALID_STATE,"Resource depleted");
        List<GridCell> path=find(u,p->p.distance(r.pos)==1);if(path==null)return reject(NO_PATH,"No route to resource");
        order(u,UnitState.GATHERING,r.id,null,path);return CommandResult.ok();
    }
    public synchronized CommandResult previewBuild(String playerId,long worker,BuildingType type,GridCell p){
        if(outcome!=null)return reject(MATCH_ENDED,"Match finished");
        U u=units.get(worker);CommandResult err=ownerError(u,players.get(playerId));return err!=null?err:u.state==UnitState.GARRISONED?reject(INVALID_GARRISON,"Commander is inside Keep"):build(u,type,p,0,true);
    }
    private CommandResult build(U u,BuildingType type,GridCell p,int rotationDegrees,boolean preview){
        if(!FortificationRotation.valid(type,rotationDegrees))return reject(BAD_REQUEST,"Invalid construction rotation");
        if(u.type!=UnitType.WORKER)return reject(BAD_REQUEST,"Only workers build");
        if(u.state!=UnitState.IDLE)return reject(INVALID_STATE,"Worker must be idle");
        if(type==null||type==BuildingType.KEEP||bc(type)==null)return reject(BAD_REQUEST,"Keep cannot be rebuilt");
        if(!world.contains(p))return reject(INVALID_POSITION,"Anchor outside map");
        var cfg=bc(type);if(!correctFaction(cfg.faction,u.owner))return reject(INVALID_FACTION,"Building belongs to other faction");
        long count=buildings.values().stream().filter(b->b.owner==u.owner&&b.type==type).count();
        if(cfg.maxPerPlayer>=0&&count>=cfg.maxPerPlayer)return reject(INVALID_STATE,"Building limit reached");
        // 在创建占地列表前确认完整矩形位于地图内，避免错误配置或坐标溢出。
        if(p.x()>world.width()-cfg.footprintW||p.y()>world.height()-cfg.footprintH)
            return reject(INVALID_POSITION,"Footprint outside map");
        B b=new B(lastId+1,u.owner,p,type,cfg,rotationDegrees);Set<GridCell> footprint=new HashSet<>(b.cells());
        for(GridCell cell:footprint){
            if(!world.contains(cell))return reject(INVALID_POSITION,"Footprint outside map");
            if(!world.buildable(cell)||buildingAt.containsKey(cell)||unitAt.containsKey(cell))return reject(INVALID_POSITION,"Footprint blocked");
        }
        String missing=shortage(u.owner,cfg.cost);if(!missing.isEmpty())return reject(INSUFFICIENT_RESOURCE,"Missing "+missing);
        List<GridCell> route=Pathfinder.find(world,u.pos,c->b.distance(c)==1,c->!footprint.contains(c)&&passable(c,u));
        if(route==null)return reject(NO_PATH,"No route to construction site");
        if(preview)return CommandResult.ok();
        charge(u.owner,cfg.cost);lastId++;add(b);
        order(u,UnitState.BUILDING,b.id,null,route);b.builder=u.id;
        emit(GameEvent.Type.BUILD_STARTED,b.id,u.owner.spec.playerId(),type.name());return CommandResult.ok(b.id);
    }
    /** 恢复施工仅分配建造者，不重置进度、不扣除资源；先完成所有校验。 */
    private CommandResult resume(U u,long id){
        if(u.type!=UnitType.WORKER)return reject(BAD_REQUEST,"Only workers build");
        if(u.state!=UnitState.IDLE)return reject(INVALID_STATE,"Worker must be idle");
        B b=buildings.get(id);CommandResult err=ownerError(b,u.owner);if(err!=null)return err;
        if(complete(b))return reject(INVALID_STATE,"Building complete");
        if(b.builder!=null)return reject(INVALID_STATE,"Another worker assigned");
        List<GridCell> path=find(u,p->b.distance(p)==1);if(path==null)return reject(NO_PATH,"No route to construction site");
        order(u,UnitState.BUILDING,id,null,path);b.builder=u.id;return CommandResult.ok(id);
    }
    private CommandResult train(B b,UnitType type){
        if(!complete(b))return reject(INVALID_STATE,"Building not complete");
        if(type!=null&&isCommander(type))return reject(COMMANDER_NOT_TRAINABLE,"Commander cannot be trained");
        if(type==null||uc(type)==null)return reject(BAD_REQUEST,"Unknown unit type");
        var cfg=uc(type);
        if(!cfg.trainable)return reject(BAD_REQUEST,"Unit cannot be trained");
        if(!correctFaction(cfg.faction,b.owner)||!config.factions.get(b.owner.spec.faction().name()).units.contains(key(type)))
            return reject(INVALID_FACTION,"Unit not available to faction");
        if(!key(b.type).equals(cfg.trainingBuilding)||b.cfg.trains==null||!b.cfg.trains.contains(key(type)))
            return reject(BAD_REQUEST,"Wrong training building");
        if(b.queue.size()>=config.maxTrainingQueue)return reject(QUEUE_FULL,"Training queue full");
        if(population(b.owner)+reserved(b.owner)+cfg.populationCost>config.maxPopulation)return reject(POPULATION_LIMIT,"Population cap reached");
        String missing=shortage(b.owner,cfg.cost);if(!missing.isEmpty())return reject(INSUFFICIENT_RESOURCE,"Missing "+missing);
        // 所有校验成功后一次扣费并入队；execute 同步保证并发命令不会超额预约。
        var reservation=new TrainingReservation(type,Math.multiplyExact(cfg.trainingTimeSeconds,config.tickRate),cfg.populationCost);
        charge(b.owner,cfg.cost);
        b.queue.addLast(reservation);
        return CommandResult.ok();
    }
    private CommandResult gate(B b,boolean open){
        if(b.type!=BuildingType.GATE)return reject(BAD_REQUEST,"Not a gate");
        if(!complete(b))return reject(INVALID_STATE,"Gate not complete");
        if(!open&&b.cells().stream().anyMatch(unitAt::containsKey))return reject(INVALID_POSITION,"Gate occupied");
        b.open=open;return CommandResult.ok();
    }
    private CommandResult attack(U u,long id){
        if(u.cfg.attack<=0)return reject(BAD_REQUEST,"Unit cannot attack");
        Entity e=entity(id);if(e==null||e.owner==u.owner)return reject(BAD_REQUEST,"Target must be a living enemy");
        List<GridCell> path=find(u,p->distance(p,e)<=u.cfg.attackRange);
        if(path==null)return reject(NO_PATH,"No route into range");
        order(u,UnitState.ATTACKING,id,null,path);faceTarget(u,e);return CommandResult.ok();
    }

    /** 入堡接受后由权威路径移动到己方完工主堡相邻格，驻守关系在同一 Tick 内更新。 */
    private CommandResult enterKeep(U u,long id){
        B b=buildings.get(id);
        if(b!=null&&b.owner!=u.owner)return reject(NOT_OWNER,"Keep belongs to another player");
        if(!config.commanderGarrison||!isCommander(u.type)||b==null||b.type!=BuildingType.KEEP
                ||!complete(b)||b.garrisonedCommander!=null)
            return reject(INVALID_GARRISON,"Invalid commander or Keep");
        List<GridCell> path=find(u,p->b.distance(p)==1);
        if(path==null)return reject(NO_PATH,"No route to Keep");
        order(u,UnitState.MOVING,null,path.isEmpty()?u.pos:path.getLast(),path);
        u.pendingKeep=b.id;
        return CommandResult.ok();
    }
    private CommandResult exitKeep(U u,long id){
        B b=buildings.get(id);
        if(b!=null&&b.owner!=u.owner)return reject(NOT_OWNER,"Keep belongs to another player");
        if(b==null||u.state!=UnitState.GARRISONED||!Objects.equals(u.garrisonedIn,id)
                ||!Objects.equals(b.garrisonedCommander,u.id))
            return reject(INVALID_GARRISON,"Commander is not inside this Keep");
        GridCell exit=exitCell(b,null);
        if(exit==null)return reject(NO_PATH,"No free Keep exit");
        leaveKeep(u,b,exit,null);
        return CommandResult.ok();
    }
    /** 只允许空闲且不被建筑占用的正交相邻格；距离并列时固定 x、y 顺序。 */
    private GridCell exitCell(B b,U enemy){
        Set<GridCell> perimeter=new HashSet<>();
        for(GridCell c:b.cells())for(GridCell n:Pathfinder.neighbors(c))if(b.distance(n)==1)perimeter.add(n);
        return perimeter.stream().filter(p->passable(p,null)&&!buildingAt.containsKey(p)&&!destinationReserved(p,null))
                .min(Comparator.comparingInt((GridCell p)->enemy==null?0:p.distance(enemy.pos))
                        .thenComparingInt(GridCell::x).thenComparingInt(GridCell::y)).orElse(null);
    }
    private void leaveKeep(U u,B b,GridCell exit,U enemy){
        u.garrisonedIn=null;b.garrisonedCommander=null;idle(u);
        u.pos=exit;unitAt.put(exit,u);
        if(enemy!=null){
            // 自动迎敌使用普通追击和攻击规则，不改变射程、冷却及伤害。
            var path=find(u,p->distance(p,enemy)<=u.cfg.attackRange);
            if(path!=null){order(u,UnitState.ATTACKING,enemy.id,null,path);faceTarget(u,enemy);}
            else {order(u,UnitState.ATTACKING,enemy.id,null,List.of());faceTarget(u,enemy);}
        }
        events.add(GameEvent.commanderExited(++lastEventId,tick,u.owner.spec.playerId(),u.id,b.id,
                enemy==null?null:enemy.id,enemy==null?GameEvent.ExitReason.MANUAL:GameEvent.ExitReason.AUTO_DEFEND));
    }
    private void enterArrived(U u,B b){
        idle(u);unitAt.remove(u.pos,u);u.pos=null;
        u.state=UnitState.GARRISONED;u.garrisonedIn=b.id;b.garrisonedCommander=u.id;
    }
    private void autoDefendTick(){
        for(B b:buildings.values()){
            if(b.garrisonedCommander==null)continue;
            U u=units.get(b.garrisonedCommander);
            U enemy=units.values().stream().filter(v->v.owner!=b.owner&&v.pos!=null&&
                    b.distance(v.pos)<=config.commanderAutoExitRange)
                    .min(Comparator.comparingInt((U v)->b.distance(v.pos)).thenComparingLong(v->v.id)).orElse(null);
            if(enemy==null)continue;
            GridCell exit=exitCell(b,enemy);
            if(exit!=null)leaveKeep(u,b,exit,enemy);
        }
    }
    /** Automatic orders are local, bounded and never replace player-issued work/movement/attack. */
    private static final int AUTO_NOTICE=4, AUTO_SCAN_INTERVAL=5;
    private int autoLeash(U u){return Math.max(9,u.cfg.attackRange+4);}
    private boolean autoEligible(U u){
        return u.state==UnitState.IDLE&&!u.autoHold&&u.hp>0&&u.pos!=null&&u.cfg.attack>0;
    }
    private List<GridCell> autoRoute(U u,Entity enemy,GridCell origin){
        if(distance(u.pos,enemy)<=u.cfg.attackRange)return List.of();
        return Pathfinder.find(world,u.pos,p->distance(p,enemy)<=u.cfg.attackRange,
                p->origin.distance(p)<=autoLeash(u)&&passable(p,u));
    }
    private boolean startAutoAttack(U defender,Entity enemy){
        if(!autoEligible(defender)||enemy==null||enemy.hp<=0||enemy.pos==null||enemy.owner==defender.owner)return false;
        GridCell origin=defender.pos;
        if(distance(origin,enemy)>autoLeash(defender)+defender.cfg.attackRange)return false;
        var route=autoRoute(defender,enemy,origin);
        if(route==null)return false;
        order(defender,UnitState.ATTACKING,enemy.id,null,route);
        defender.autoOrigin=origin;faceTarget(defender,enemy);return true;
    }
    private void autoEngageTick(){
        for(U u:units.values()){
            if(!autoEligible(u)||tick<u.autoScanAt)continue;
            u.autoScanAt=tick+AUTO_SCAN_INTERVAL;
            int radius=Math.max(AUTO_NOTICE,u.cfg.attackRange);
            // Deterministic closest enemy, only living armed ground units. No automatic worker harassment or building siege.
            U best=null;int closest=Integer.MAX_VALUE;
            for(U v:units.values()){
                if(v.owner==u.owner||v.pos==null||v.hp<=0||v.cfg.attack<=0)continue;
                int d=u.pos.distance(v.pos);
                if(d<=radius&&(d<closest||d==closest&&(best==null||v.id<best.id))){best=v;closest=d;}
            }
            if(best!=null)startAutoAttack(u,best);
        }
    }
    private Predicate<GridCell> goal(U u){
        if(u.pendingKeep!=null){
            B b=buildings.get(u.pendingKeep);
            return b==null||b.garrisonedCommander!=null?null:p->b.distance(p)==1;
        }
        return switch(u.state){
            case MOVING -> u.destination::equals;
            case GATHERING -> {R r=nodes.get(u.target);yield r==null||r.remaining==0?null:p->p.distance(r.pos)==1;}
            case BUILDING -> {B b=buildings.get(u.target);yield b==null||complete(b)?null:p->b.distance(p)==1;}
            case ATTACKING -> {Entity e=entity(u.target);yield e==null?null:p->distance(p,e)<=u.cfg.attackRange;}
            case IDLE, GARRISONED -> null;
        };
    }
    private void moveTick(U u){
        if(u.state==UnitState.IDLE||u.state==UnitState.GARRISONED)return;
        if(u.autoOrigin!=null){
            Entity enemy=entity(u.target);
            if(enemy==null||enemy.pos==null||distance(u.autoOrigin,enemy)>autoLeash(u)+u.cfg.attackRange){
                idle(u);return;
            }
        }
        Predicate<GridCell> goal=goal(u);if(goal==null){idle(u);return;}
        if(goal.test(u.pos)){
            if(u.pendingKeep!=null){enterArrived(u,buildings.get(u.pendingKeep));return;}
            u.path.clear();u.moveCredit=0;if(u.state==UnitState.MOVING)idle(u);return;
        }
        if(u.path.isEmpty()||!canStep(u,u.path.peek())||!goal.test(u.path.peekLast())){
            u.path.clear();
            if(tick<u.retryPathAt)return;
            List<GridCell> path=u.state==UnitState.MOVING&&u.pendingKeep==null
                    ?Pathfinder.to(world,u.pos,u.destination,p->passable(p,u))
                    :u.autoOrigin!=null?autoRoute(u,entity(u.target),u.autoOrigin):find(u,goal);
            if(path==null){
                if(u.autoOrigin!=null){idle(u);return;}
                // 群体目标在密集队形中可能被已到位成员完全围住。
                // 先等待临时阻挡；持续5秒不可达时，重新选择靠近原群体锚点的独立可达格。
                if(u.blockedSince==0)u.blockedSince=tick;
                if(u.groupAnchor!=null&&tick-u.blockedSince>=100){
                    // Only a strictly closer destination could be accepted below.
                    // Exclude all other cells before searching, rather than checking all
                    // moving units repeatedly during a full-map fallback.
                    int closerRadius=Math.min(u.groupRadius,u.pos.distance(u.groupAnchor)-1);
                    Set<GridCell> reservedGoals=reservedDestinations(u);
                    var alternative=Pathfinder.closest(world,u.pos,u.groupAnchor,p->passable(p,u),
                            p->!reservedGoals.contains(p)&&!p.equals(u.pos),closerRadius);
                    if(alternative!=null&&!alternative.isEmpty()
                            &&alternative.getLast().distance(u.groupAnchor)<u.pos.distance(u.groupAnchor)){
                        u.destination=alternative.isEmpty()?u.pos:alternative.getLast();
                        u.blockedSince=0;u.retryPathAt=0;u.path.addAll(alternative);
                        if(alternative.isEmpty())idle(u);
                        return;
                    }
                }
                if(u.groupAnchor!=null&&tick-u.blockedSince>=100&&alternativeStopAllowed(u)){
                    idle(u);return;
                }
                u.moveCredit=0;u.retryPathAt=tick+10;return;
            }
            u.blockedSince=0;u.path.addAll(path);
        }
        u.moveCredit+=u.cfg.moveSpeed;
        while(!u.path.isEmpty()){
            GridCell n=u.path.peek();if(!canStep(u,n)){u.moveCredit=0;return;}
            // 按实际世界距离消耗移动额度，斜向一步需√2倍额度，保留小数余量。
            double cost=config.tickRate*Pathfinder.stepCost(u.pos,n);
            if(u.moveCredit+1e-9<cost)break;
            u.path.remove();u.moveCredit-=cost;
            face(u,n);
            unitAt.remove(u.pos);u.pos=n;unitAt.put(n,u);
            if(goal.test(n)){
                if(u.pendingKeep!=null){enterArrived(u,buildings.get(u.pendingKeep));break;}
                u.path.clear();u.moveCredit=0;if(u.state==UnitState.MOVING)idle(u);break;
            }
        }
    }
    private boolean alternativeStopAllowed(U u){
        // 只允许在已进入目标队形附近时就地结束等待，避免被初始密集队形困住的成员提前停止。
        return u.pos.distance(u.groupAnchor)<=u.groupRadius;
    }
    private void workTick(U u){
        if(u.state==UnitState.GATHERING){
            R r=nodes.get(u.target);
            if(r==null||r.remaining<=0){idle(u);return;}
            if(u.pos.distance(r.pos)!=1){u.gatherTicks=0;return;}
            if(++u.gatherTicks>=config.workerGatherIntervalSeconds*config.tickRate){
                u.gatherTicks=0;
                // 余额为非负整数；先确定可转移数量，再同一逻辑帧修改两端，防止整数溢出。
                int balance=u.owner.resources.get(r.type);
                int n=Math.min(Math.min(config.workerGatherAmount,r.remaining),Integer.MAX_VALUE-balance);
                if(n==0){idle(u);return;}
                r.remaining-=n;
                u.owner.resources.put(r.type,balance+n);
                u.owner.gathered.merge(r.type,(long)n,Long::sum);
                emit(GameEvent.Type.RESOURCE_GATHERED,r.id,u.owner.spec.playerId(),r.type.name()+":"+n);
                if(r.remaining==0){
                    emit(GameEvent.Type.RESOURCE_DEPLETED,r.id,u.owner.spec.playerId(),r.type.name());
                    for(U other:units.values())if(other.state==UnitState.GATHERING&&Objects.equals(other.target,r.id))idle(other);
                }
            }
        }else if(u.state==UnitState.BUILDING){
            B b=buildings.get(u.target);
            if(b==null||complete(b)||!Objects.equals(b.builder,u.id)){idle(u);return;}
            if(b.distance(u.pos)==1&&++b.progress>=duration(b)){
                b.owner.buildingsCompleted++;
                emit(GameEvent.Type.BUILD_COMPLETED,b.id,b.owner.spec.playerId(),b.type.name());idle(u);
            }
        }
    }
    private void trainingTick(B b){
        if(!complete(b)||b.queue.isEmpty())return;
        TrainingReservation t=b.queue.peekFirst();
        if(t.remaining>0)t.remaining--;
        if(t.remaining>0)return;
        // 按确定性顺序在建筑周边相邻格生成单位；若出口全部堵塞，则保留训练预约。
        Set<GridCell> perimeter=new TreeSet<>(Comparator.comparingInt(GridCell::y).thenComparingInt(GridCell::x));
        for(GridCell c:b.cells())for(GridCell n:Pathfinder.neighbors(c))if(b.distance(n)==1)perimeter.add(n);
        GridCell pos=perimeter.stream().filter(p->passable(p,null)&&!buildingAt.containsKey(p)).findFirst().orElse(null);
        if(pos!=null){
            // 预约只转换一次，禁止在开放城门等仍被建筑占用的格子出生。
            U u=spawn(b.owner,t.type,pos);
            b.queue.removeFirst();
            b.owner.unitsTrained++;
            b.owner.peakPopulation=Math.max(b.owner.peakPopulation,population(b.owner));
            emit(GameEvent.Type.UNIT_TRAINED,u.id,b.owner.spec.playerId(),t.type.name());
        }
    }
    private void confirmedStrike(Entity source,Entity target,int attack,int cooldownTicks,
                                 Map<Entity,Long> damage,List<GameEvent.CombatStrike> hits){
        int effective=(int)Math.min(attack,Math.max(0L,target.hp-damage.getOrDefault(target,0L)));
        damage.merge(target,(long)attack,Long::sum);
        source.owner.damageDealt+=effective;
        GridCell from=source.pos;
        if(source instanceof B b)from=new GridCell(b.pos.x()+b.cfg.footprintW/2,b.pos.y()+b.cfg.footprintH/2);
        GridCell to=target.pos;
        if(target instanceof B b)to=new GridCell(Math.clamp(from.x(),b.pos.x(),b.pos.x()+b.cfg.footprintW-1),
                Math.clamp(from.y(),b.pos.y(),b.pos.y()+b.cfg.footprintH-1));
        hits.add(new GameEvent.CombatStrike(source.id,target.id,source instanceof U u?key(u.type):key(((B)source).type),
                source.owner.spec.playerId(),target.owner.spec.playerId(),from,to,cooldownTicks,effective));
    }
    private void combatTick(){
        Map<Entity,Long> damage=new LinkedHashMap<>();
        List<GameEvent.CombatStrike> strikes=new ArrayList<>();
        Map<U,Entity> retaliate=new LinkedHashMap<>();
        for(U u:units.values()){
            if(u.cooldown>0)u.cooldown--;
            if(u.state!=UnitState.ATTACKING)continue;
            Entity target=entity(u.target);
            if(target==null||target.owner==u.owner){idle(u);continue;}
            faceTarget(u,target);
            if(u.cooldown==0&&u.cfg.attack>0&&distance(u.pos,target)<=u.cfg.attackRange){
                u.cooldown=cooldown(u.cfg.attackCooldownMs);
                confirmedStrike(u,target,u.cfg.attack,Math.max(1,u.cooldown),damage,strikes);
                if(target instanceof U victim&&autoEligible(victim))retaliate.putIfAbsent(victim,u);
            }
        }
        for(B b:buildings.values()){
            if(b.cooldown>0)b.cooldown--;
            if(b.type!=BuildingType.TOWER||!complete(b)||b.cooldown!=0)continue;
            U target=units.values().stream().filter(u->u.owner!=b.owner&&u.pos!=null&&b.distance(u.pos)<=b.cfg.attackRange)
                    .min(Comparator.comparingInt((U u)->b.distance(u.pos)).thenComparingLong(u->u.id)).orElse(null);
            if(target!=null){
                b.cooldown=cooldown(b.cfg.attackCooldownMs);
                confirmedStrike(b,target,b.cfg.attack,Math.max(1,b.cooldown),damage,strikes);
                if(autoEligible(target))retaliate.putIfAbsent(target,b);
            }
        }
        // Emit bounded batches BEFORE death events and snapshots. No mutation of combat timing.
        for(int i=0;i<strikes.size();i+=64)
            events.add(GameEvent.combatHits(++lastEventId,tick,strikes.subList(i,Math.min(i+64,strikes.size()))));
        damage.forEach((e,d)->e.hp=(int)Math.max(0L,e.hp-d));
        for(U u:new ArrayList<>(units.values()))if(u.hp==0){
            u.owner.unitsLost++;
            idle(u);units.remove(u.id);unitAt.remove(u.pos);emit(GameEvent.Type.UNIT_DIED,u.id,u.owner.spec.playerId(),u.type.name());
        }
        for(B b:new ArrayList<>(buildings.values()))if(b.hp==0){
            // 建筑毁灭使所有未出生的预约失效，不返还训练费用。
            b.queue.clear();
            // 主堡被摧毁时仍驻守的统帅同步死亡，不能复活或残留无效快照关系。
            if(b.garrisonedCommander!=null){
                U commander=units.remove(b.garrisonedCommander);
                if(commander!=null){commander.owner.unitsLost++;commander.hp=0;emit(GameEvent.Type.UNIT_DIED,commander.id,commander.owner.spec.playerId(),commander.type.name());}
                b.garrisonedCommander=null;
            }
            b.owner.buildingsLost++;
            buildings.remove(b.id);for(GridCell c:b.cells())buildingAt.remove(c,b);
            emit(GameEvent.Type.BUILDING_DESTROYED,b.id,b.owner.spec.playerId(),b.type.name());
        }
        // Surviving idle defenders retaliate next combat tick, including against a firing tower.
        // Apply all simultaneous damage first; dead/hidden attackers and victims cannot engage.
        retaliate.forEach((victim,attacker)->{
            if(units.containsKey(victim.id)&&entity(attacker.id)!=null)startAutoAttack(victim,attacker);
        });
        for(U u:units.values())if((u.state==UnitState.ATTACKING&&entity(u.target)==null)
                ||(u.state==UnitState.BUILDING&&!buildings.containsKey(u.target)))idle(u);
    }
    private void finish(Set<String> losers,EndReason reason){
        String winner=losers.size()==1?players.keySet().stream().filter(id->!losers.contains(id)).findFirst().orElse(null):null;
        // All work, training, simultaneous combat and garrison losses for this tick are already settled.
        List<PlayerStatistics> statistics=players.values().stream().map(p->new PlayerStatistics(
                p.spec.playerId(),p.spec.slot(),p.spec.faction(),p.unitsTrained,p.unitsLost,
                units.values().stream().filter(u->u.owner==p).count(),p.buildingsCompleted,p.buildingsLost,
                buildings.values().stream().filter(b->b.owner==p).count(),p.damageDealt,p.peakPopulation,
                population(p),p.gathered,p.resources)).toList();
        outcome=new Outcome(winner,reason,tick,statistics);
        for(B b:buildings.values())b.queue.clear(); // 比赛结束释放预约，不退款。
        emit(GameEvent.Type.GAME_OVER,0,winner,reason.name());
    }
    private void victoryTick(){
        Set<String> lost=new HashSet<>();for(PlayerData p:players.values())if(keepCount(p)==0)lost.add(p.spec.playerId());
        if(!lost.isEmpty()){finish(lost,lost.size()==2?EndReason.DRAW_BOTH_KEEP:EndReason.KEEP_DESTROYED);return;}
        lost.addAll(surrender);lost.addAll(timeout);
        if(!lost.isEmpty()){
            EndReason reason;
            if(lost.size()==1)reason=surrender.isEmpty()?EndReason.DISCONNECT_TIMEOUT:EndReason.SURRENDER;
            else if(surrender.size()==2)reason=EndReason.DRAW_BOTH_SURRENDER;
            else if(timeout.size()==2)reason=EndReason.DRAW_BOTH_TIMEOUT;
            else reason=EndReason.DRAW_MIXED_FORFEIT; // 组长确认：同Tick一方认输、另一方断线超时，判平局。
            finish(lost,reason);return;
        }
        if(tick>=config.maxMatchTicks)finish(players.keySet(),EndReason.DRAW_TIME_LIMIT);
    }
    /** 每次推进恰好 50 毫秒的模拟时间；以 10 Hz 生成快照，结束帧立即生成快照。 */
    public synchronized TickUpdate advanceTick(){
        if(outcome!=null)return new TickUpdate(tick,List.of(),null);
        tick++;
        for(U u:units.values())moveTick(u);
        for(U u:units.values())workTick(u);
        for(B b:buildings.values())trainingTick(b);
        autoDefendTick();autoEngageTick();combatTick();victoryTick();
        List<GameEvent> emitted=new ArrayList<>();
        for(GameEvent e:events)emitted.add(e.withTick(tick));
        events.clear();
        return new TickUpdate(tick,emitted,(outcome!=null||tick%config.snapshotEveryTicks==0)?snapshot():null);
    }
    public synchronized GameSnapshot snapshot(){
        List<Player> ps=players.values().stream().map(p->new Player(p.spec.playerId(),p.spec.slot(),p.spec.faction(),p.resources,population(p),reserved(p),
                (int)units.values().stream().filter(u->u.owner==p&&isCommander(u.type)).count(),
                (int)buildings.values().stream().filter(b->b.owner==p).flatMap(b->b.queue.stream()).filter(t->isCommander(t.type)).count())).toList();
        List<Unit> us=units.values().stream().map(u->new Unit(u.id,u.owner.spec.playerId(),u.owner.spec.faction(),u.type,u.pos,u.hp,u.maxHp,u.cfg.attack,u.cfg.attackRange,u.cfg.moveSpeed,cooldown(u.cfg.attackCooldownMs),u.cooldown,u.state,u.facing,u.target,u.destination,u.garrisonedIn)).toList();
        List<Building> bs=buildings.values().stream().map(b->new Building(b.id,b.owner.spec.playerId(),b.owner.spec.faction(),b.type,b.pos,b.topLeft(),b.cfg.footprintW,b.cfg.footprintH,b.hp,b.maxHp,b.progress,duration(b),complete(b),b.open,b.queue.stream().map(t->new Training(t.type,t.remaining,t.populationCost)).toList(),b.garrisonedCommander,b.rotationDegrees)).toList();
        List<ResourceNode> rs=nodes.values().stream().map(r->new ResourceNode(r.id,r.type,r.pos,r.remaining,r.initial)).toList();
        return new GameSnapshot(gameId,mapId,mapVersion,mapHash,config.version,tick,outcome==null?Status.IN_GAME:Status.FINISHED,world.width(),world.height(),ps,us,bs,rs,outcome);
    }
}
