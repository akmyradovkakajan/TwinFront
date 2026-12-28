# Student 3 — 12月25日集成基线及当日开发记录

## 1. 本次重新基线
采用2026-12-25提供的 Student2 Task03 Shared Integrated 和 Student4 edit_7 为共同基线。先确认Student2的Shared模型、资源、测试与Student4对应文件完全一致；保留Student2游戏DTO与引擎。本次不重新设计规则，不把其他成员的代码算作Student3独立成果。

| 原独立Student3工程 | 新集成工程 |
|---|---|
| 地图V1.2，64×64 | 正式地图2.1，160×160，Student4提供 |
| 平衡V1.2、50人口、45分钟 | 平衡V1.4、200人口、30分钟、36000 Tick |
| 无正式canonical摘要 | Student4 canonical JSON SHA-256 + .sha256验证 |
| 仅大厅网络 | 同一源树中的大厅网络+Student2引擎；实际比赛尚未接入网络 |
| 线上/内部DTO缺乏统一边界 | GameWireAdapter 显式转换候选实现 |

## 2. Student 3实现范围
- 原8个网络/测试文件迁移：Frames、ClientSession、Room、RoomService、ServerMain、TestClient、NetworkChecks、Student3NetworkTest。
- 新增OfficialMatchMetadata：正式资源由Student4加载器验证；ServerMain启动前执行，避免旧配置与不匹配地图进入服务端。
- 新增GameWireAdapter：正long和十进制字符串双向映射，Shared枚举json()名称，坐标/字段/群体ID校验，公共游戏命令映射、现有快照字段投影及结果映射。未接入真实游戏网络路由。
- 新增ProtocolCompatibilityChecks及Student3ProtocolCompatibilityTest，7项检查。

## 3. 实际验证
| 测试组 | 结果 |
|---|---:|
| Student2 Task03WorldResourceChecks | 14/14 |
| Student2 GameLogicChecks | 25/25 |
| Student3 NetworkChecks，真实loopback TCP | 11/11 |
| Student3 ProtocolCompatibilityChecks | 7/7 |
| 总计 | 57/57 |

另外执行独立ServerMain与两个TestClient进程，验证WELCOME、CREATE/JOIN、同阵营READY、Guest退出，真实通过。Student4正式配置、地图、模型、测试和Student2原游戏代码逐文件校验不变。当前运行的是Java 21独立runner，不是Maven/Surefire输出；本次新的Windows Maven结果待执行。evidence/student3中含本次日志；previous-windows-network-excerpts.txt单独保留旧独立版本Windows11/11的真实结果，不混淆两次验证。

## 4. 接口决策边界
旧设计线上ID为String的候选保持；Shared枚举json()小驼峰输出与原大写候选输入兼容属于此次工程建议，待Student1/2/3/4共同确认，未修改Shared枚举或正式组文档。GameWireAdapter仅用于准备后续Task5/6、未在网络层启用游戏指令或快照。驻守字段及ENTER_KEEP/EXIT_KEEP依赖Student2后续实际实现，禁止虚构。
原设计已确认RESUME_BUILD与DRAW_MIXED_FORFEIT规则不变。正式开始比赛、素材清单、10Hz网络广播、双向心跳、安全重连、云端部署、正式四人集成与最终系统测试仍待完成。
