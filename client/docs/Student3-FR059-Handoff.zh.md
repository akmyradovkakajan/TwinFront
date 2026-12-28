# Student 3：FR-059 对手断线与恢复通知接口（待确认并实现）

目前已核对的 RoomService 在比赛中调用 reconnect.markDisconnected(...)，但没有向仍在线的对手广播连接状态；重连成功后只向恢复方发送 RECONNECT_RESULT 和 STATE_SNAPSHOT。因此客户端无法可靠判断对手究竟断线还是暂时没有操作。Student 1 已实现重连客户端，并准备好接收以下兼容扩展。请不要修改现有游戏规则、心跳周期、30秒重连窗口、令牌轮换或胜负判定。

## 建议统一接口（保留已有 ROOM_UPDATE）
1. 在 Room.putState 的 payload.players 每个玩家对象中新增布尔字段 connected。true 表示该玩家当前会话在线，false 表示服务端已经检测断线。不要使用客户端位置、操作频率等推测。
2. 开局 ROOM_UPDATE 带两方连接状态；比赛中首次检测断线（markDisconnected 返回 true）时立即广播新的 ROOM_UPDATE，state 保持 IN_GAME，保留原槽位、阵营和Ready信息；重复断线回调不重复广播或延长30秒期限。
3. 成功 RECONNECT 后先向恢复方发送 RECONNECT_RESULT（新令牌，仅单播）、完整 STATE_SNAPSHOT，然后广播新的 ROOM_UPDATE，connected 恢复 true；同时包含双方当前状态，使恢复方不会遗漏断线期间的通知。
4. 保持现有 protocolVersion、roomId、serverTick、唯一 eventId。不要在 ROOM_UPDATE 或公开日志中包含 reconnectToken。旧客户端可忽略新增字段。
5. 无效令牌、过期令牌、抢占在线槽位均拒绝；终局仍由服务端统一判定。不要因通知本身停止比赛Tick。

## 联合验收
- 两名玩家开始比赛；断开A的TCP，B仍能收到快照并操作，收到A connected=false且只通知一次。
- A在服务端30秒窗口内重连成功：身份、槽位、阵营不变，B收到A connected=true，A也获取B当前状态。
- A连续两次断线恢复：新令牌可用，旧令牌拒绝；不重复执行命令。
- 断线超过30秒：服务器按原规则判负/同Tick双超时判平局；终局只广播一次 GAME_OVER。
- 补充 JUnit/真实TCP检查，同步协议说明及设计说明书（如需）；修改完成后提供最新 networking 分支或ZIP以进行联调。

以上字段是本次拟议的兼容补充，需要Student 3确认。现有后端不发该字段时，客户端显示“Opponent: connection status unavailable”，不伪造对手在线/断线。
