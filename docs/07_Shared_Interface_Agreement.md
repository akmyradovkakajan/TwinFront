# Shared 公共接口约定（供 Student 2、Student 3 评审的草案）

> Student 4 原文的中文译版。本文件保留当时的草案内容和待确认事项，并非最终统一协议；后续实际实现以最新团队共同确认的接口为准。本包保留 Student 2 第3项已验证基线，见 09 号文档；未合并第4项新代码。

目标：每个公共模型在 shared 中仅有一份定义，避免游戏逻辑（Student 2）、网络（Student 3）、界面（Student 1）及数据层（Student 4）各自建立不兼容的副本。

## 1. 原草案编写时 Shared 已有模型（负责人 Student 4）
| 模型 | 当时状态 | 说明 |
|---|---|---|
| GameConfig／BalanceConfig | 已有 GameConfig | BalanceConfig 为 SRS 名称；建议保留类名 GameConfig，在 Javadoc 中注明 BalanceConfig V1.4，或统一一次更名 |
| MapConfig／MapData | 已有 MapConfig | 同上，建议保留 MapConfig；V1.4 新增 initialCommanders |
| UnitConfig、BuildingConfig | 已有 | 新增 UnitConfig.trainable（Sultan/Emperor 为 false） |
| Position | 已有 | 当时尚无 GridCell；建议采用 Position 表示网格（见下文） |
| FactionType、UnitType、BuildingType、ResourceType | 已有 | JSON 名称固定（见下文） |
| GameCommand、GameSnapshot、GameEvent、Outcome | 当时尚未定义 | 编写前需要统一 |

## 2. 待统一约定（草案）
| 主题 | 建议 | 来源 |
|---|---|---|
| 玩家 ID | 小写 UUID 字符串，仅用于标识 | SRS FR-003 |
| 玩家槽位 | int 1 或2（ownerSlot），敌我按玩家／槽位判定，不按阵营 | FR-045、FR-094 |
| 实体 ID（单位、建筑、资源节点） | long，单局唯一，服务端分配，不重复使用 | 待 Student 2 确认 |
| 房间 ID | 6位数字字符串，首位1—9 | FR-006 |
| requestId | 字符串，最多64字符，会话内唯一 | IR-02 |
| 坐标 | 整数网格 (x,y)，0—159，左上角为原点；建筑坐标为左上角锚点及占地 [x,x+w-1] × [y,y+h-1]；服务端仅用世界坐标 | DR-05 |
| 镜像 | 点 (159-x,159-y)；建筑锚点 (160-x-w,160-y-h) | DR-05 |
| 时间 | 逻辑以 Tick 为单位（long serverTick，每秒20 Tick）；配置时长使用秒（*Seconds）或毫秒（*Ms），统一转换 | NFR-002 |
| 协议版本 | 2 | IR-01 |
| JSON 枚举名 | 单位、建筑、资源使用 camelCase（horseArcher、siegeWorkshop、wood）；阵营为 OTTOMAN、BYZANTINE | 现有 @JsonValue |
| JSON 字段 | camelCase，与 Java 字段同名 | 现有配置类 |
| 未知 JSON 属性 | 默认严格拒绝 | ConfigLoader |

## 3. 待定义模型（原草案字段建议）
- **GameCommand**：type（MOVE_UNIT、GATHER、BUILD、RESUME_BUILD、TRAIN、ATTACK、ENTER_KEEP、EXIT_KEEP、SURRENDER；P1 STOP；P2 SET_GATE）、requestId、playerId、roomId、payload。
- **RESUME_BUILD 请求负载（已确认规则）**：workerId、buildingId。继续本方未完工建筑，保留原进度，不重复扣费。
- **GameSnapshot**：serverTick、remainingTicks；各玩家 resources、population；实体列表（id、type、owner slot、position、hp、state、驻守标志）及建筑进度；每2 Tick 生成完整逻辑快照，可分片。
- **GameEvent**：eventId、serverTick、type、payload（例如 UNIT_DIED、BUILDING_COMPLETED、COMMANDER_GARRISONED、COMMANDER_AUTO_EXIT）。
- **Outcome 结果原因**：KEEP_DESTROYED、SURRENDER、DISCONNECT_TIMEOUT、DRAW_BOTH_KEEP、DRAW_BOTH_SURRENDER、DRAW_BOTH_TIMEOUT、DRAW_TIME_LIMIT，以及新增 DRAW_MIXED_FORFEIT（一方认输且另一方同 Tick 达到30秒断线超时，判平局）。
- **错误码（SRS）**：BAD_FRAME、BAD_REQUEST、VERSION_MISMATCH、ROOM_NOT_FOUND、ROOM_FULL、NOT_HOST、NOT_OWNER、INVALID_FACTION、INVALID_STATE、INVALID_POSITION、INVALID_GARRISON、INSUFFICIENT_RESOURCE、POPULATION_LIMIT、QUEUE_FULL、COMMANDER_NOT_TRAINABLE、NO_PATH、RATE_LIMIT、TOKEN_INVALID。

## 4. 原草案中的待确认问题（由团队讨论）
| 序号 | 问题 | 对象 |
|---|---|---|
| 1 | 实体 ID 是否统一为服务端分配 long？ | Student 2 |
| 2 | 保留 GameConfig／MapConfig，还是统一更名为 BalanceConfig／MapData？ | Student 2、3 |
| 3 | Position 能否满足网格坐标要求，或需要单独 GridCell？ | Student 2 |
| 4 | 统帅出生格：槽位1 (19,19)、槽位2 (140,140)，为 Keep 附近镜像空格，是否同意？另一方案是 initialUnits 按阵营推导类型 | Student 2 |
| 5 | GameCommand、GameSnapshot、GameEvent、Outcome 由哪个模块负责？建议在 shared 中由 Student 3 按 SRS 编写，Student 2 评审 | Student 2、3 |
| 6 | 认输及超时发生于不同 Tick 时的结果顺序（见测试报告 DF-2/DF-3） | Student 2 |
| 7 | 本地设置窗口模式 windowed、fullscreen、borderless 是否同意？ | Student 1 |
