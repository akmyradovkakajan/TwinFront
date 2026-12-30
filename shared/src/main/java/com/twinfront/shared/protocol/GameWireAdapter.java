package com.twinfront.shared.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.game.CommandResult;
import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.GameEvent;
import com.twinfront.shared.game.GameSnapshot;
import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.game.FortificationRotation;
import com.twinfront.shared.model.BuildingType;
import com.twinfront.shared.model.ResourceType;
import com.twinfront.shared.model.UnitType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Student 3 线上与 Student 2 内部 DTO 之间的单一适配边界（团队待确认）。
 * 只转换已存在的公共模型，不执行指令、不接收客户端所有者/余额、不启动比赛。
 * 内部 long；线上建议十进制字符串；类别枚举输出使用 Student 4 现有 json() 名称。
 */
public final class GameWireAdapter {
    private static final int MAX_GROUP = 200;
    private final OfficialMatchMetadata metadata;

    public GameWireAdapter(OfficialMatchMetadata metadata) {
        this.metadata = Objects.requireNonNull(metadata);
    }

    /** grouped 为真时，网络层后续应按群体命令语义调用引擎，尤其 MOVE_UNIT 使用 moveGroup。 */
    public record Decoded(GameCommand.Type type, boolean grouped, List<GameCommand> commands) {
        public Decoded { commands = List.copyOf(commands); }
    }

    public Decoded decode(String type, ObjectNode payload) {
        if (type == null || payload == null) throw invalid("Command type/payload required");
        final GameCommand.Type commandType;
        try { commandType = GameCommand.Type.valueOf(type); }
        catch (IllegalArgumentException e) { throw invalid("Unsupported command: " + type); }
        List<GameCommand> commands = new ArrayList<>();
        boolean grouped = false;
        switch (commandType) {
            case MOVE_UNIT -> {
                grouped = payload.has("unitIds");
                fields(payload, grouped ? "unitIds" : "unitId", "targetX", "targetY");
                GridCell position = cell(payload, "targetX", "targetY");
                for (long id : actors(payload, grouped)) commands.add(GameCommand.move(id, position));
            }
            case GATHER -> {
                fields(payload, "unitId", "resourceNodeId");
                commands.add(GameCommand.gather(id(payload, "unitId"), id(payload, "resourceNodeId")));
            }
            case BUILD -> {
                boolean rotated=payload.has("rotationDegrees");
                if(rotated)fields(payload,"unitId","buildingType","x","y","rotationDegrees");
                else fields(payload,"unitId","buildingType","x","y");
                BuildingType building=buildingType(payload,"buildingType");
                int rotation=0;
                if(rotated){
                    var value=payload.get("rotationDegrees");
                    if(!value.isIntegralNumber()||!value.canConvertToInt())
                        throw invalid("Invalid rotationDegrees");
                    rotation=value.intValue();
                }
                if(!FortificationRotation.valid(building,rotation))throw invalid("Invalid rotationDegrees");
                commands.add(GameCommand.build(id(payload,"unitId"),building,cell(payload,"x","y"),rotation));
            }
            case RESUME_BUILD -> {
                fields(payload, "workerId", "buildingId");
                commands.add(GameCommand.resume(id(payload, "workerId"), id(payload, "buildingId")));
            }
            case TRAIN -> {
                fields(payload, "buildingId", "unitType");
                commands.add(GameCommand.train(id(payload, "buildingId"), unitType(payload, "unitType")));
            }
            case ATTACK -> {
                grouped = payload.has("unitIds");
                fields(payload, grouped ? "unitIds" : "unitId", "targetId");
                long target = id(payload, "targetId");
                for (long id : actors(payload, grouped)) commands.add(GameCommand.attack(id, target));
            }
            case STOP -> {
                grouped = payload.has("unitIds");
                fields(payload, grouped ? "unitIds" : "unitId");
                for (long id : actors(payload, grouped)) commands.add(GameCommand.stop(id));
            }
            case SURRENDER -> {
                fields(payload);
                commands.add(GameCommand.surrender());
            }
            case ENTER_KEEP, EXIT_KEEP -> {
                fields(payload, "commanderId", "keepId");
                long commander=id(payload,"commanderId"), keep=id(payload,"keepId");
                commands.add(commandType==GameCommand.Type.ENTER_KEEP
                        ?GameCommand.enterKeep(commander,keep):GameCommand.exitKeep(commander,keep));
            }
            case SET_GATE -> {
                fields(payload, "buildingId", "open");
                if (!payload.path("open").isBoolean()) throw invalid("open must be boolean");
                commands.add(GameCommand.gate(id(payload, "buildingId"), payload.path("open").booleanValue()));
            }
        }
        return new Decoded(commandType, grouped, commands);
    }

    /** 所有ID均由服务器分配，严格拒绝浮点、JSON数值、负数、前导零与long溢出。 */
    public static long parseEntityId(JsonNode value) {
        if (value == null || !value.isTextual() || !value.textValue().matches("[1-9][0-9]{0,18}")) {
            throw invalid("Expected positive decimal entity ID string");
        }
        try { return Long.parseLong(value.textValue()); }
        catch (NumberFormatException e) { throw invalid("Entity ID out of range"); }
    }

    public static String entityId(long value) {
        if (value <= 0) throw invalid("Entity ID must be positive");
        return Long.toString(value);
    }

    /** 命令回执的payload；requestId及playerId等消息外层由RoomService后续负责。 */
    public ObjectNode resultData(CommandResult result) {
        Objects.requireNonNull(result);
        ObjectNode o = Frames.JSON.createObjectNode();
        o.put("accepted", result.accepted());
        o.put("code", result.code().name());
        o.put("message", result.message());
        if (result.entityId() != null) o.put("entityId", entityId(result.entityId()));
        return o;
    }

    public ObjectNode outcomeData(GameSnapshot.Outcome result) {
        if (result == null) throw invalid("Missing outcome");
        ObjectNode o = Frames.JSON.createObjectNode();
        o.put("winnerPlayerId", result.winnerPlayerId());
        o.put("resultReason", result.resultReason().name());
        o.put("endTick", result.endTick());
        // Additive terminal metadata only: no per-tick traffic and old result readers remain valid.
        if(!result.statistics().isEmpty()){
            var rows=o.putArray("statistics");
            for(var p:result.statistics()){
                var row=rows.addObject().put("playerId",p.playerId()).put("slot",p.slot()).put("factionId",p.factionId().name())
                        .put("unitsTrained",p.unitsTrained()).put("unitsLost",p.unitsLost()).put("unitsRemaining",p.unitsRemaining())
                        .put("buildingsCompleted",p.buildingsCompleted()).put("buildingsLost",p.buildingsLost())
                        .put("buildingsRemaining",p.buildingsRemaining()).put("damageDealt",p.damageDealt())
                        .put("peakPopulation",p.peakPopulation()).put("finalPopulation",p.finalPopulation());
                var gathered=row.putObject("gathered");var stock=row.putObject("finalResources");
                for(var resource:com.twinfront.shared.model.ResourceType.values()){
                    gathered.put(resource.json(),p.gathered().getOrDefault(resource,0L));
                    stock.put(resource.json(),p.finalResources().getOrDefault(resource,0));
                }
            }
        }
        return o;
    }

    /** GAME_EVENT payload; RoomService owns the outer envelope, eventId and serverTick. */
    public ObjectNode eventData(GameEvent event) {
        Objects.requireNonNull(event);
        ObjectNode out=Frames.JSON.createObjectNode();
        out.put("eventType",event.type().name()).put("playerId",event.playerId()).put("detail",event.detail());
        if(event.entityId()>0)out.put("entityId",entityId(event.entityId()));
        if(event.data()!=null){
            var d=event.data();
            ObjectNode data=out.putObject("data");
            data.put("commanderId",entityId(d.commanderId())).put("keepId",entityId(d.keepId()));
            if(d.targetId()==null)data.putNull("targetId");else data.put("targetId",entityId(d.targetId()));
            data.put("reason",d.reason().name());
        }
        if(!event.hits().isEmpty()){
            var hits=out.putArray("hits");
            for(var hit:event.hits()){
                var row=hits.addObject().put("sourceId",entityId(hit.sourceId()))
                        .put("targetId",entityId(hit.targetId())).put("sourceType",hit.sourceType())
                        .put("sourceOwner",hit.sourceOwner()).put("targetOwner",hit.targetOwner())
                        .put("cooldownTicks",hit.cooldownTicks()).put("damage",hit.effectiveDamage());
                putCell(row,"from",hit.from());putCell(row,"to",hit.to());
            }
        }
        return out;
    }

    /** 实际权威快照的线上数据投影；驻守字段始终存在，未驻守时为JSON null。 */
    public ObjectNode snapshotData(GameSnapshot snap) {
        Objects.requireNonNull(snap);
        if (!metadata.mapId().equals(snap.mapId()) || !metadata.mapVersion().equals(snap.mapVersion()) ||
                !metadata.mapHash().equalsIgnoreCase(snap.mapHash()) ||
                !metadata.balanceVersion().equals(snap.configVersion()) ||
                metadata.width() != snap.width() || metadata.height() != snap.height()) {
            throw invalid("Snapshot map or balance metadata mismatch");
        }
        ObjectNode o = Frames.JSON.createObjectNode();
        o.put("matchTick", snap.tick()).put("mapId", snap.mapId()).put("mapVersion", snap.mapVersion())
                .put("mapHash", snap.mapHash()).put("balanceVersion", snap.configVersion())
                .put("status", snap.status().name()).put("width", snap.width()).put("height", snap.height());
        ArrayNode players = o.putArray("players");
        for (var p : snap.players()) {
            ObjectNode row = players.addObject();
            row.put("playerId", p.playerId()).put("slot", p.slot()).put("factionId", p.factionId().json());
            ObjectNode resources = row.putObject("resources");
            for (ResourceType t : ResourceType.values()) {
                Integer amount = p.resources().get(t);
                if (amount == null || amount < 0) throw invalid("Missing/invalid authoritative resource " + t);
                resources.put(t.json(), amount);
            }
            row.put("activePopulation", p.activePopulation()).put("reservedPopulation", p.reservedPopulation())
                    .put("activeCommanders", p.activeCommanders()).put("reservedCommanders", p.reservedCommanders());
        }
        ArrayNode units = o.putArray("units");
        for (var u : snap.units()) {
            ObjectNode row = units.addObject();
            row.put("unitId", entityId(u.unitId())).put("ownerPlayerId", u.ownerPlayerId())
                    .put("factionId", u.factionId().json()).put("type", u.type().json());
            putCell(row, "position", u.position());
            row.put("hp", u.hp()).put("maxHp", u.maxHp()).put("attack", u.attack()).put("range", u.range())
                    .put("moveSpeed", u.moveSpeed()).put("attackCooldownTicks", u.attackCooldownTicks())
                    .put("cooldownRemainingTicks", u.cooldownRemainingTicks())
                    .put("state", u.state().name()).put("facing", u.facing().name());
            if (u.targetId() == null) row.putNull("targetId");
            else row.put("targetId", entityId(u.targetId()));
            putCell(row, "destination", u.destination());
            if(u.garrisonedInBuildingId()==null)row.putNull("garrisonedInBuildingId");
            else row.put("garrisonedInBuildingId",entityId(u.garrisonedInBuildingId()));
        }
        ArrayNode buildings = o.putArray("buildings");
        for (var b : snap.buildings()) {
            ObjectNode row = buildings.addObject();
            row.put("buildingId", entityId(b.buildingId())).put("ownerPlayerId", b.ownerPlayerId())
                    .put("factionId", b.factionId().json()).put("type", b.type().json());
            putCell(row, "footprintTopLeft", b.footprintTopLeft());
            row.put("footprintW", b.footprintW()).put("footprintH", b.footprintH())
                    .put("hp", b.hp()).put("maxHp", b.maxHp()).put("buildTicks", b.buildTicks())
                    .put("requiredBuildTicks", b.requiredBuildTicks()).put("complete", b.complete())
                    .put("gateOpen", b.gateOpen());
            if(FortificationRotation.rotatable(b.type()))row.put("rotationDegrees",b.rotationDegrees());
            if(b.garrisonedCommanderId()==null)row.putNull("garrisonedCommanderId");
            else row.put("garrisonedCommanderId",entityId(b.garrisonedCommanderId()));
            ArrayNode queue = row.putArray("trainingQueue");
            for (var t : b.trainingQueue()) queue.addObject().put("unitType", t.unitType().json())
                    .put("remainingTicks", t.remainingTicks()).put("reservedPopulation", t.reservedPopulation());
        }
        ArrayNode resources = o.putArray("resourceNodes");
        for (var node : snap.resourceNodes()) {
            ObjectNode row = resources.addObject();
            row.put("nodeId", entityId(node.nodeId())).put("type", node.type().json())
                    .put("remaining", node.remaining()).put("initialStock", node.initialStock());
            putCell(row, "position", node.position());
        }
        if (snap.outcome() == null) o.putNull("outcome");
        else o.set("outcome", outcomeData(snap.outcome()));
        return o;
    }

    private static void putCell(ObjectNode o, String name, GridCell c) {
        if (c == null) o.putNull(name);
        else o.putObject(name).put("x", c.x()).put("y", c.y());
    }

    private List<Long> actors(ObjectNode p, boolean grouped) {
        if (!grouped) return List.of(id(p, "unitId"));
        JsonNode list = p.path("unitIds");
        if (!list.isArray() || list.size() < 1 || list.size() > MAX_GROUP) throw invalid("Expected 1..200 unit IDs");
        List<Long> result = new ArrayList<>();
        Set<Long> unique = new HashSet<>();
        for (JsonNode n : list) {
            long id = parseEntityId(n);
            if (!unique.add(id)) throw invalid("Duplicate unit ID");
            result.add(id);
        }
        return result;
    }

    private GridCell cell(ObjectNode p, String xField, String yField) {
        int x = coord(p.get(xField), metadata.width(), xField);
        int y = coord(p.get(yField), metadata.height(), yField);
        return new GridCell(x, y);
    }

    private static int coord(JsonNode v, int bound, String name) {
        if (v == null || !v.isIntegralNumber() || !v.canConvertToInt() || v.intValue() < 0 || v.intValue() >= bound) {
            throw invalid("Invalid " + name);
        }
        return v.intValue();
    }

    private static long id(ObjectNode p, String field) { return parseEntityId(p.get(field)); }

    /** 过渡期接受原候选的 enum.name() 与 Shared 的精确 json() 别名；输出仅用 json()。 */
    private static UnitType unitType(ObjectNode p, String field) {
        String value = text(p, field);
        for (UnitType t : UnitType.values()) if (value.equals(t.json()) || value.equals(t.name())) return t;
        throw invalid("Unknown unitType");
    }
    private static BuildingType buildingType(ObjectNode p, String field) {
        String value = text(p, field);
        for (BuildingType t : BuildingType.values()) if (value.equals(t.json()) || value.equals(t.name())) return t;
        throw invalid("Unknown buildingType");
    }
    private static String text(ObjectNode p, String field) {
        JsonNode n = p.get(field);
        if (n == null || !n.isTextual() || n.textValue().isBlank() || n.textValue().length() > 128) throw invalid("Invalid " + field);
        return n.textValue();
    }
    private static void fields(ObjectNode p, String... names) {
        if (p.size() != names.length) throw invalid("Unexpected or missing command fields");
        for (String name : names) if (!p.hasNonNull(name)) throw invalid("Missing " + name);
    }
    private static IllegalArgumentException invalid(String reason) { return new IllegalArgumentException(reason); }
}
