# Student 3 线上对接候选（2026-12-27）
在原协议V2外层上继续使用6位roomId、requestId、playerId、payload；事件serverTick/eventId。以下JSON只示范payload，实际版本/摘要/令牌应从服务端消息读取，不使用假的素材清单或硬编码令牌。

| 消息 | 方向 | payload / 结果 |
|---|---|---|
| START_GAME | C→S | {}；只有Host且READY、未加载 |
| GAME_LOADING | S→C | loadingId、mapId、mapVersion、mapHash、balanceVersion、assetManifestVersion |
| LOAD_READY | C→S | 原样回显这6个字段，加success布尔值；失败时success=false |
| GAME_STARTED | S→C | 加载元数据、slot、reconnectToken（各玩家单播） |
| MOVE_UNIT / STOP / TRAIN等 | C→S | 沿用GameWireAdapter；正十进制字符串实体ID |
| COMMAND_RESULT | S→C | accepted/code/message/可选entityId；群体附results数组，各unitId及独立结果 |
| STATE_SNAPSHOT | S→C | 完整逻辑快照；超限时payload附snapshotId、partIndex、partCount |
| GAME_EVENT | S→C | eventType、playerId、detail、可选entityId |
| RECONNECT | C→S | reconnectToken；先以原UUID完成HELLO，roomId位于外层 |
| RECONNECT_RESULT | S→C | accepted/code；成功附slot及新reconnectToken，然后完整STATE_SNAPSHOT |
| GAME_OVER | S→C | winnerPlayerId、resultReason、endTick |

状态：WAITING → READY（loading=true期间仍READY）→ IN_GAME → FINISHED → CLOSED。失败将READY回到WAITING，并清空双方准备状态；旧loadingId无效。离开进行中比赛使用SURRENDER或断线，不能用LEAVE_ROOM绕开判定。当前serverTick为房间内逻辑Tick，和matchTick一致。

未确定项：真实assetManifestVersion及P0资产清单；Student 1/2/4对loadingId、success、快照片元信息及群体results的确认；实际驻守字段与ENTER_KEEP/EXIT_KEEP的接入；正式UI会话凭据处理及安全传输。不要将TEST_ONLY标记用于教师最终整合演示中的正式资产验收。
