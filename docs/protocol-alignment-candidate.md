# Protocol V2 — Student 3 公共接口对齐建议（2026-12-25，待四人确认）

本文件是设计说明书V1.2的集成增补候选，而非擅自修改SRS或宣称团队终审。正式地图数据、平衡数据及内部Java接口来自最新Student2/4代码，所有网络消息使用Protocol V2。Student4原07文档及设计中的其他示例是历史/候选参考，后续团队评审需同步Word/Markdown/JSON。

## 1. 地图与版本
- 使用OfficialMatchMetadata.loadDefault()，读取Student4的正式资源，并调用ConfigLoader.mapContentSha256()、ConfigLoader.validateAll()。不使用原始字节SHA-256；不写死旧地图值。
- 当前loader实测：mapId default，mapVersion 2.1，balanceVersion 1.4，160×160。
- 规范化摘要：26077b2888f20b83c783493ac1caf675b6011ed556c0d61de1b9675112f6f22d。
- GameEngine.createDefault使用同一份正式地图、摘要、平衡资源。START_GAME、GAME_LOADING、LOAD_READY后续使用该元数据，素材清单版本仍由Student1/4确认，不能伪造。
- 正式地图Keep坐标(16,16)/(141,141)，统帅(19,19)/(140,140)；旧规则示例不是正式开局数据。

## 2. 统一编码（候选）
| 字段 | 内部Java | 线上适配输出 |
|---|---|---|
| entity ID | long/Long | 精确十进制字符串，例如"23"，1至Long.MAX_VALUE，无前导0；空引用null |
| Player ID | String UUID | UUID String |
| Room ID | String | 六位数字首位非0 |
| 坐标 | Student2 GridCell(int,int) | x/y整数；按正式地图边界验证 |
| FactionType | Shared enum | OTTOMAN / BYZANTINE |
| UnitType/BuildingType/ResourceType | Shared enum | json() 原值：worker、horseArcher、siegeWorkshop、wood 等 |
| 状态、命令、结果码 | enum | enum.name()，大写 |
| 资源 | EnumMap<ResourceType,Integer> | wood/stone/food/gold/iron五个整数 |
| 时间 | long tick | matchTick:long，网络事件另加serverTick/eventId |

过渡适配：BUILD/TRAIN输入接受Shared精确json()及旧候选精确enum.name()；规范输出只用json()。数字ID不作为线上有效输入，禁止浮点、溢出或重复ID。上述输出选择待四人确认；目前没有发布实际游戏命令/快照线上实现。若选择全大写输出，仅在适配器统一改动，不修改Student4的@JsonValue和配置。

## 3. 命令映射（已通过纯适配测试，未接入网络）
| Protocol payload | Student2 GameCommand |
|---|---|
| MOVE_UNIT: unitId或unitIds、targetX/targetY | move; 群体后续用GameEngine.moveGroup |
| GATHER: unitId,resourceNodeId | gather |
| BUILD: unitId,buildingType,x,y | build |
| RESUME_BUILD: workerId,buildingId | resume(workerId,buildingId)，规则已确认 |
| TRAIN: buildingId,unitType | train |
| ATTACK: unitId或unitIds,targetId | attack |
| STOP: unitId或unitIds | stop |
| SURRENDER: 空payload | surrender |
| SET_GATE: buildingId,open | gate |
| ENTER_KEEP/EXIT_KEEP | 现有GameCommand尚无定义，等待Student2实际实现，不伪造 |

坐标/ID等结构合法并不代表命令在比赛中合法；网络层未来先校验会话、房间及阶段，再由引擎验证拥有权、资源、路径与状态。真实命令执行、请求去重、按Tick提交及回复均待后续联调。

## 4. 快照、回执及结果
GameWireAdapter.snapshotData是现有GameSnapshot的显式数据投影，而非完整STATE_SNAPSHOT帧。映射tick→matchTick、configVersion→balanceVersion，保留mapId、mapVersion、mapHash；实体ID转字符串，资源/类型用Shared json()，建筑占地使用footprintTopLeft。保留真实activeCommanders/reservedCommanders作为候选扩展，绝不伪造尚不存在的garrisonedInBuildingId或garrisonedCommanderId。快照ID/分片序号、外层事件、10Hz广播、客户端原子重组、事件映射由Task6实现；驻守状态由Student2提供后补充。
CommandResult.payload适配accepted/code/message/entityId（若有则字符串），公共外层requestId等在路由实现时补充。Outcome适配winnerPlayerId/resultReason/endTick，混合认输结果为DRAW_MIXED_FORFEIT、winnerPlayerId=null，规则已确认且探针通过。

## 5. 组员确认事项
- Student1确认界面消费DTO、字段大小写、素材版本及加载接口。
- Student2确认内部游戏DTO及Group/驻守能力；Student3不修改引擎。
- Student4确认Shared的唯一版本、摘要、枚举数据和资源文件；不定义第二套GameConfig/MapConfig。
- 组长确认候选线上协议后，统一Word、Markdown和JSON示例，再接入正式网络路由。
