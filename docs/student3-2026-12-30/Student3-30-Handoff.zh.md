# Student 3 — 12 月 30 日接口联调交接说明

## 对接结论
Student 2 的 7–9 项增量与 29 日网络公共接口兼容。不修改 Shared 合同、平衡和地图，也不在 RoomService 重复实现攻击、驻守、自动迎敌和胜负判定。GameWireAdapter 保持现有类型化投影；真实游戏结果通过 TCP 同步。新注入点限定于包内测试，正式构造路径仍指向官方默认引擎。

| 消息 | 网络字段与行为 |
|---|---|
| ATTACK | payload.unitId 或 payload.unitIds（字符串 ID），targetId 字符串；组指令返回 results，每个 unitId 对应 accepted/code/message；同 requestId 重放结果，不重复执行 |
| ENTER_KEEP / EXIT_KEEP | payload.commanderId、keepId（正十进制字符串）；网络保留 Student 2 合法性结果 |
| STATE_SNAPSHOT | units[].state=GARRISONED，position/destination/targetId=null，garrisonedInBuildingId=建筑 ID；buildings[].garrisonedCommanderId=统帅 ID；出堡双向清空（JSON null） |
| COMMANDER_EXITED | GAME_EVENT，payload.data={commanderId,keepId,targetId,reason}；手动 MANUAL 的 targetId=null；自动 AUTO_DEFEND 的 targetId 为敌方单位 ID。两端 eventId/serverTick/payload 一致 |
| UNIT_DIED / BUILDING_DESTROYED | GAME_EVENT + entityId；正式结束只发送统一 GAME_OVER (winnerPlayerId/resultReason/endTick)，终局快照与结果 tick 一致 |
| PLAYER_DISCONNECTED / PLAYER_RECONNECTED | 仅本房间通知；恢复连接发送权威快照，驻守仍有效，重新发送已接受过的 requestId 不重复入堡，令牌轮换 |
| 定时快照/生命周期 | 20Hz tick，10Hz 快照，结束后 60 秒关闭；两房间彼此隔离 |

## 新增实际 TCP 验收
1. officialMapReconnectPreservesGarrisonAndRequestReplay：正式地图双向驻守字段、隐藏状态攻击/STOP 拒绝、非法跨所有权、断线通知、token 轮换、重连快照、入堡与出堡 requestId 幂等、MANUAL 事件唯一。
2. realAutoDefenceAtSixCellsIsBroadcastOnlyInsideItsRoom：测试地图敌方 7 格时保持驻守，进入 6 格后自动出堡，双方收到完全一致的事件与权威状态，第二房间无串包；仅测试地图。
3. mixedAttackResultsAndKeepDestructionReachBothPeers：格式错误/直接攻击隐藏统帅拒绝，组攻击逐单位结果、重复请求；测试场景使用强攻击配置验证实际主堡摧毁、隐藏统帅死亡、双方终局快照及 KEEP_DESTROYED 的 GAME_OVER；测试配置不进入正式资源。

前次 400 单位分片、生命周期、30 秒重连、官方地图/地图摘要、资源、建造、训练与前端回归测试全部保留。所有新增检查经 Java21/JUnit Platform 实际运行。Maven 在执行环境中远程仓库下载失败，Windows 端必须重新打包；当前回环实验不证明真实外网延迟或 GUI 对战。完整团队合并后，请重新验证学生 1 正式资源版本、学生 4 Shared 版本、Huawei Cloud 公网四客户端测试、Git 集成与合并请求。
