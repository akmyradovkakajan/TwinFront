package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.server.game.GameEngine;
import com.twinfront.shared.game.CommandResult;
import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.GameSnapshot;
import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.model.*;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.GameWireAdapter;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Student 3 公共接口适配验证。JUnit入口与独立Java入口共享相同断言。 */
public final class ProtocolCompatibilityChecks {
    private static final String A="00000000-0000-4000-8000-000000000001",B="00000000-0000-4000-8000-000000000002";
    interface Check {void run() throws Exception;}
    private static void require(boolean b,String reason){if(!b)throw new AssertionError(reason);}
    private static void eq(Object expected,Object actual){require(java.util.Objects.equals(expected,actual),"Expected "+expected+" got "+actual);}
    private static void rejects(Check c)throws Exception{try{c.run();throw new AssertionError("Invalid value accepted");}catch(IllegalArgumentException expected){}}
    private static ObjectNode obj(String json)throws Exception{return (ObjectNode)Frames.JSON.readTree(json);}
    private static GameWireAdapter adapter()throws Exception{return new GameWireAdapter(OfficialMatchMetadata.loadDefault());}
    private static GameEngine engine()throws Exception{
        return GameEngine.createDefault("network-adapter-probe",
                new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),
                new GameEngine.PlayerSpec(B,2,FactionType.OTTOMAN));
    }
    private static GameCommand one(GameWireAdapter a,String type,String json)throws Exception{
        var d=a.decode(type,obj(json));require(!d.grouped()&&d.commands().size()==1,"Expected single command");return d.commands().getFirst();
    }
    public static void officialMetadata()throws Exception{
        var m=OfficialMatchMetadata.loadDefault();
        eq("default",m.mapId());eq("2.2",m.mapVersion());eq("1.4",m.balanceVersion());eq(160,m.width());eq(160,m.height());
        eq("7f5c68c9a17132b06f0a1038352c394136483d6e55fdb5ee9f4dfddbc917fc11",m.mapHash());
        var g=engine().snapshot();
        eq(m.mapId(),g.mapId());eq(m.mapVersion(),g.mapVersion());eq(m.mapHash(),g.mapHash());eq(m.balanceVersion(),g.configVersion());
        var cfg=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        eq(200,cfg.maxPopulation);eq(36000,cfg.maxMatchTicks);
        System.out.println("Official map "+m.mapVersion()+" "+m.width()+"x"+m.height()+" balance "+m.balanceVersion()+" hash="+m.mapHash());
    }
    public static void digestRejection()throws Exception{
        var m=OfficialMatchMetadata.loadDefault();
        byte[] bytes;
        try(var in=ProtocolCompatibilityChecks.class.getClassLoader().getResourceAsStream(OfficialMatchMetadata.MAP_RESOURCE)){
            require(in!=null,"map resource missing");bytes=in.readAllBytes();
        }
        byte[] crlf=new String(bytes,StandardCharsets.UTF_8).replace("\r\n","\n").replace("\n","\r\n").getBytes(StandardCharsets.UTF_8);
        var cfg=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        eq(m,OfficialMatchMetadata.validate(crlf,m.mapHash(),cfg));
        require(!m.mapHash().equals(ConfigLoader.sha256(new ByteArrayInputStream(bytes))),"Raw/canonical hashes accidentally treated as equal");
        rejects(()->OfficialMatchMetadata.validate(bytes,"0".repeat(64),cfg));
        String tampered=new String(bytes,StandardCharsets.UTF_8).replaceFirst("Lords Of Kings — Anatolian Borderlands","Tampered Map");
        require(!tampered.equals(new String(bytes,StandardCharsets.UTF_8)),"Tamper fixture ineffective");
        rejects(()->OfficialMatchMetadata.validate(tampered.getBytes(StandardCharsets.UTF_8),m.mapHash(),cfg));
    }
    public static void entityIds()throws Exception{
        eq(1L,GameWireAdapter.parseEntityId(Frames.JSON.readTree("\"1\"")));
        eq(Long.MAX_VALUE,GameWireAdapter.parseEntityId(Frames.JSON.readTree("\"9223372036854775807\"")));
        eq("9223372036854775807",GameWireAdapter.entityId(Long.MAX_VALUE));
        for(String v:new String[]{"1","1.0","null","true","\"0\"","\"01\"","\"-1\"","\"+1\"","\" 1\"","\"9223372036854775808\"","\"a\""}) {
            JsonNode n=Frames.JSON.readTree(v);rejects(()->GameWireAdapter.parseEntityId(n));
        }
        rejects(()->GameWireAdapter.entityId(0));
    }
    public static void commandMappings()throws Exception{
        var a=adapter();
        eq(GameCommand.move(23,new GridCell(159,0)),one(a,"MOVE_UNIT","{\"unitId\":\"23\",\"targetX\":159,\"targetY\":0}"));
        eq(GameCommand.gather(23,1),one(a,"GATHER","{\"unitId\":\"23\",\"resourceNodeId\":\"1\"}"));
        eq(GameCommand.build(23,BuildingType.BARRACKS,new GridCell(20,20)),one(a,"BUILD","{\"unitId\":\"23\",\"buildingType\":\"barracks\",\"x\":20,\"y\":20}"));
        // 过渡期旧设计大写输入和Shared json() 输入映射为同一enum。
        eq(one(a,"BUILD","{\"unitId\":\"23\",\"buildingType\":\"BARRACKS\",\"x\":20,\"y\":20}"),
                one(a,"BUILD","{\"unitId\":\"23\",\"buildingType\":\"barracks\",\"x\":20,\"y\":20}"));
        eq(GameCommand.resume(23,44),one(a,"RESUME_BUILD","{\"workerId\":\"23\",\"buildingId\":\"44\"}"));
        eq(GameCommand.train(44,UnitType.HORSE_ARCHER),one(a,"TRAIN","{\"buildingId\":\"44\",\"unitType\":\"horseArcher\"}"));
        eq(GameCommand.attack(23,25),one(a,"ATTACK","{\"unitId\":\"23\",\"targetId\":\"25\"}"));
        eq(GameCommand.stop(23),one(a,"STOP","{\"unitId\":\"23\"}"));
        eq(GameCommand.surrender(),one(a,"SURRENDER","{}"));
        eq(GameCommand.gate(44,true),one(a,"SET_GATE","{\"buildingId\":\"44\",\"open\":true}"));
        eq(GameCommand.enterKeep(23,21),one(a,"ENTER_KEEP","{\"commanderId\":\"23\",\"keepId\":\"21\"}"));
        eq(GameCommand.exitKeep(23,21),one(a,"EXIT_KEEP","{\"commanderId\":\"23\",\"keepId\":\"21\"}"));
        var group=a.decode("MOVE_UNIT",obj("{\"unitIds\":[\"23\",\"24\"],\"targetX\":30,\"targetY\":30}"));
        require(group.grouped(),"group flag");eq(2,group.commands().size());eq(24L,group.commands().getLast().actorId());
    }
    public static void invalidCommandData()throws Exception{
        var a=adapter();
        rejects(()->a.decode("RESUME_BUILD",obj("{\"workerId\":\"23\",\"buildingId\":21}")));
        rejects(()->a.decode("RESUME_BUILD",obj("{\"unitId\":\"23\",\"buildingId\":\"21\"}")));
        rejects(()->a.decode("GATHER",obj("{\"unitId\":\"23\",\"resourceNodeId\":\"1\",\"ownerPlayerId\":\"forged\"}")));
        rejects(()->a.decode("MOVE_UNIT",obj("{\"unitId\":\"23\",\"unitIds\":[\"23\"],\"targetX\":4,\"targetY\":4}")));
        rejects(()->a.decode("MOVE_UNIT",obj("{\"unitIds\":[\"23\",\"23\"],\"targetX\":4,\"targetY\":4}")));
        rejects(()->a.decode("MOVE_UNIT",obj("{\"unitId\":\"23\",\"targetX\":160,\"targetY\":10}")));
        rejects(()->a.decode("MOVE_UNIT",obj("{\"unitId\":\"23\",\"targetX\":1.0,\"targetY\":10}")));
        rejects(()->a.decode("SET_GATE",obj("{\"buildingId\":\"23\",\"open\":\"true\"}")));
        rejects(()->a.decode("SURRENDER",obj("{\"playerId\":\"forged\"}")));
        rejects(()->a.decode("ENTER_KEEP",obj("{\"commanderId\":\"23\",\"keepId\":21}")));
        rejects(()->a.decode("EXIT_KEEP",obj("{\"commanderId\":\"23\"}")));
        ObjectNode tooMany=obj("{\"targetX\":10,\"targetY\":10}");
        var many=tooMany.putArray("unitIds");
        for(int i=1;i<=201;i++)many.add(Integer.toString(i));
        rejects(()->a.decode("MOVE_UNIT",tooMany));
    }
    public static void snapshotProjection()throws Exception{
        var a=adapter();var g=engine();var s=g.snapshot();var wire=a.snapshotData(s);
        eq("2.2",wire.path("mapVersion").asText());eq("1.4",wire.path("balanceVersion").asText());
        eq(0L,wire.path("matchTick").asLong());eq(2,wire.path("players").size());
        var p=wire.path("players").get(0);
        eq("OTTOMAN",p.path("factionId").asText());
        Set<String> keys=new java.util.HashSet<>();p.path("resources").fieldNames().forEachRemaining(keys::add);
        eq(Set.of("wood","stone","food","gold","iron"),keys);eq(300,p.path("resources").path("wood").asInt());
        var u=wire.path("units").get(0);var b=wire.path("buildings").get(0);var r=wire.path("resourceNodes").get(0);
        require(u.path("unitId").isTextual()&&b.path("buildingId").isTextual()&&r.path("nodeId").isTextual(),"wire IDs must be strings");
        eq("worker",u.path("type").asText());eq("keep",b.path("type").asText());
        require(u.path("targetId").isNull(),"null target");
        require(u.path("garrisonedInBuildingId").isNull()&&b.path("garrisonedCommanderId").isNull(),"Unoccupied links must be explicit JSON null");
        require(!wire.has("snapshotId")&&!wire.has("partCount"),"Fragment envelope belongs to future transport");
        var wrong=new GameSnapshot(s.gameId(),s.mapId(),"1.2",s.mapHash(),s.configVersion(),s.tick(),s.status(),s.width(),s.height(),
                s.players(),s.units(),s.buildings(),s.resourceNodes(),s.outcome());
        rejects(()->a.snapshotData(wrong));
        System.out.println("Actual PLAYER_PAYLOAD "+p);
        System.out.println("Actual UNIT_PAYLOAD "+u);
        System.out.println("Actual BUILDING_PAYLOAD "+b);
    }
    public static void commandResultAndMixedForfeit()throws Exception{
        var a=adapter();var g=engine();
        var r=a.resultData(CommandResult.ok(44));eq("44",r.path("entityId").asText());require(r.path("entityId").isTextual(),"response entity ID");
        eq("NOT_OWNER",a.resultData(CommandResult.reject(CommandResult.Code.NOT_OWNER,"Rejected")).path("code").asText());
        require(g.execute(A,one(a,"SURRENDER","{}")).accepted(),"internal command mapping failed");
        require(g.disconnectTimeout(B).accepted(),"trusted engine timeout call failed");
        g.advanceTick();var outcome=g.snapshot().outcome();
        require(outcome!=null&&outcome.draw(),"expected mixed draw");
        var wire=a.outcomeData(outcome);
        require(wire.path("winnerPlayerId").isNull(),"draw winner must be null");
        eq("DRAW_MIXED_FORFEIT",wire.path("resultReason").asText());
        eq(wire,a.snapshotData(g.snapshot()).path("outcome"));
        System.out.println("Actual OUTCOME_PAYLOAD "+wire);
    }
    public static void main(String[] args)throws Exception{
        Map<String,Check> cases=new LinkedHashMap<>();
        cases.put("officialMetadata",ProtocolCompatibilityChecks::officialMetadata);
        cases.put("digestRejection",ProtocolCompatibilityChecks::digestRejection);
        cases.put("entityIds",ProtocolCompatibilityChecks::entityIds);
        cases.put("commandMappings",ProtocolCompatibilityChecks::commandMappings);
        cases.put("invalidCommandData",ProtocolCompatibilityChecks::invalidCommandData);
        cases.put("snapshotProjection",ProtocolCompatibilityChecks::snapshotProjection);
        cases.put("commandResultAndMixedForfeit",ProtocolCompatibilityChecks::commandResultAndMixedForfeit);
        int passed=0;
        for(var e:cases.entrySet()){e.getValue().run();System.out.println("PASS "+e.getKey());passed++;}
        System.out.println("RESULT "+passed+"/"+cases.size()+" PASS (standalone Java runner; adapter only, not actual network match)");
    }
}
