# Lords Of Kings — 统帅驻守公共接口交接
日期：2026-12-29  
范围：Student 4 Shared 公共模型与序列化契约，供 Student 2/3/1 立即联调。此交接先于 SRS/设计说明书正式修订；不修改两个课程文档。本次提供代码及契约测试，不表示驻守玩法已实现。团队核对后作为唯一接口。

## 1. 不变的协议与类型
- protocolVersion=2，客户端版本1.0；四字节大端长度+现有JSON帧；requestId、roomId、playerId、serverTick、eventId使用原协议。实体ID内部long正数，网络严格十进制字符串；禁止JSON数字、0、前导零及越界。客户端不发送所有权/生命值/出城坐标；服务端权威。
- 仍使用原四值 Facing；八方向A*与八方向贴图不变。类型枚举输出仍使用既有 json()（sultan、emperor、keep 等），不为本功能改成大写。
- 地图2.2、160×160、200人口/人、30分钟、平衡1.4、统帅警戒6格均不修改。

## 2. ENTER_KEEP / EXIT_KEEP
两种消息均为单统帅命令，不接受unitIds或客户端目标格；payload必须恰有 commanderId 和 keepId，均为字符串。
|消息|公共工厂|actorId|targetId|
|---|---|---|---|
|ENTER_KEEP|GameCommand.enterKeep(long commanderId,long keepId)|commanderId|keepId|
|EXIT_KEEP|GameCommand.exitKeep(long commanderId,long keepId)|commanderId|keepId|

例：
```json
{"protocolVersion":2,"type":"ENTER_KEEP","requestId":"enter-1","playerId":"00000000-0000-4000-8000-000000000001","roomId":"123456","payload":{"commanderId":"1003","keepId":"101"}}
{"protocolVersion":2,"type":"EXIT_KEEP","requestId":"exit-1","playerId":"00000000-0000-4000-8000-000000000001","roomId":"123456","payload":{"commanderId":"1003","keepId":"101"}}
```
回执为原 COMMAND_RESULT，requestId与请求一致。成功accepted=true, code=OK；非法格式BAD_REQUEST、非己方NOT_OWNER、无合法路径/出口NO_PATH、非统帅/不合法驻守关系INVALID_GARRISON、未开始INVALID_STATE、终局MATCH_ENDED。具体玩法校验由Student 2实现，本次仅完成格式校验。ENTER_KEEP成功回执代表命令接受，不代表已入堡；最终状态只看权威快照。

## 3. GameSnapshot 字段
GameSnapshot.UnitState 新增 GARRISONED，原枚举不改。
|模型|新增字段|Java类型|线上类型|
|---|---|---|---|
|Unit|garrisonedInBuildingId|Long|字符串或JSON null|
|Building|garrisonedCommanderId|Long|字符串或JSON null|

- 两字段在所有完整快照中始终存在，非驻守/空堡显式null，不用0、空字符串或新布尔字段。
- 驻守者仍在units集合中，state=GARRISONED，position/targetId/destination为null，garrisonedInBuildingId为主堡ID。仅存活Sultan/Emperor可驻守。
- Keep中最多一个本方统帅；只能在存活、完工、正确归属的Keep内驻守。Unit/Building必须双向关联且同归属，两个关系在同一快照中原子更新；Shared构造验证结构一致性。驻守统帅仍占人口且存活，不重新训练；不绘制、不占地图格、不攻击、不允许被外部选中/直接攻击。
- 出城后恢复有效 position，清空驻守双向字段；进入普通状态，自动迎敌时由引擎给普通追击/攻击目标。客户端不擅自改变权威数据。
- 原有 Unit/Building 构造函数仍可调用（默认新增字段null）；实现驻守时Student 2必须使用带新字段的完整构造函数。不可将隐藏统帅从整个快照删除，否则丢失人口/驻守关联。

示例（仅展示关键字段，用于说明；完整快照保持原字段不变）：
```json
{"unitId":"1003","type":"sultan","state":"GARRISONED","position":null,"targetId":null,"destination":null,"garrisonedInBuildingId":"101"}
{"buildingId":"101","type":"keep","garrisonedCommanderId":"1003"}
```

## 4. 自动迎敌事件（GAME_EVENT）
统一 eventType=COMMANDER_EXITED；data字段严格使用小驼峰，原 eventId/serverTick/roomId外层及旧eventType/playerId/entityId/detail保持。
```json
{
  "protocolVersion":2,
  "type":"GAME_EVENT",
  "roomId":"123456",
  "serverTick":240,
  "eventId":"event-37",
  "payload":{
    "eventType":"COMMANDER_EXITED",
    "playerId":"00000000-0000-4000-8000-000000000001",
    "entityId":"1003",
    "detail":"AUTO_DEFEND",
    "data":{"commanderId":"1003","keepId":"101","targetId":"2001","reason":"AUTO_DEFEND"}
  }
}
```
GameEvent.commanderExited(eventId,tick,playerId,commanderId,keepId,targetId,GameEvent.ExitReason.AUTO_DEFEND)
由Student 2在实际成功出城时产生一次；blocked出口/仅检测到敌人不发送此事件。事件只作动画/通知，最终权威快照优先。Student 3使用GameWireAdapter.eventData()序列化；统一eventId去重。withTick(newTick)用于盖上权威Tick且保留data。
本包建议统一手动出城也复用COMMANDER_EXITED，reason=MANUAL、targetId=null，需Student 2/3确认；不添加未经确认的COMMANDER_ENTERED事件。进堡由快照确认。

## 5. Student 2 / Student 3 / Student 1联调
Student 2：实现进入己方完工Keep、手动退出、最靠近Keep占地的曼哈顿距离≤6自动迎敌；阻塞时不强行出城，每Tick重试；同距稳定ID排序，合法相邻出口；Keep毁坏仍驻守的统帅死亡，所有普通任务/战斗/目标选择正确过滤驻守单位。具体游戏规则保持团队已确认版本。构建新快照与双向关系，使用上面的事件工厂。
Student 3：RoomService已识别两命令、回执和requestId，适配器完成新格式；本包提供最小事件投影接线，确认GAME_EVENT外层与客户端一致，测试所有权限、去重、完整快照分片、重连后驻守状态等。不需要重复发送整个网络模块。
Student 1：读取Keep的garrisonedCommanderId；选中己方统帅/Keep分别显示进入/退出控制；隐藏且不选中驻守单位，手动出城无需客户端指定坐标；动画以快照为准。现有渲染已过滤GARRISONED，但控制、状态展示仍待实现。
Student 4：维护Shared字段、序列化测试、回归；验证未来Student 2/3接口一致。GameEngine只做新增枚举编译兼容与事件数据保留，RoomService只接通统一事件投影。真正进堡、出堡、迎敌的玩法未在此包实现，集成前现有引擎会拒绝ENTER/EXIT；禁止把格式通过当成玩法通过。

## 6. Review checklist
- [ ] Student 2确认字段、工厂、快照与事件
- [ ] Student 3确认消息外层、回执、分片与data
- [ ] Student 1确认渲染/按钮
- [ ] Student 4联调与记录实际回归
- [ ] 组长之后统一修订需求说明书、设计说明书
