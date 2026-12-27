# Integration candidate - Student 1 Stage 01

See [README-STUDENT1-STAGE01.md](README-STUDENT1-STAGE01.md) for current frontend progress and limitations. The remaining baseline documentation below is preserved from Student 3.

# Lords Of Kings（TwinFront）— Student 3 网络开发基线

本项目是使用 Java 21、Maven、JavaFX 和 TCP 客户端/服务器架构的双人在线2D等距RTS课程项目。技术基线为 SRS V1.4，协议 V2。2026-12-27 仅在昨日 Student 3 已验证提交上推进 Task 5–7 的网络部分，继续使用原 Student 2 Task03 集成引擎与 Student 4 edit_7。未修改其他学生的实现、资源或公共数据模型。正式UI、驻守接口及最新成员代码仍待集成。

## 模块与职责
| 模块 | 内容 |
|---|---|
| `shared` | 公共枚举、数据模型、ConfigLoader、地图、平衡配置、协议适配 |
| `server` | 权威游戏逻辑、房间与网络服务 |
| `client` | JavaFX界面、渲染、本地设置和玩家ID（正式界面待合并） |

## Windows / IntelliJ IDEA 运行
在项目根目录（含父级 pom.xml）打开终端，确保 JDK 21 和 Maven 3.9+：
```powershell
java -version
mvn -v
mvn -pl server -am clean test
mvn -pl server -am clean package
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
```
监听默认 `127.0.0.1:7777`，服务端启动必须成功校验地图2.1、配置1.4、160×160和正式SHA-256。
另外打开两个终端，分别执行：
```powershell
java -cp server/target/twinfront-server-1.0.0-SNAPSHOT.jar com.twinfront.server.tools.TestClient 127.0.0.1 7777
```
看到 WELCOME 后，在两个测试端按顺序输入：

| Host | Guest |
|---|---|
| `create` | `join 实际六位房间码` |
| `faction OTTOMAN` | `faction OTTOMAN` |
| `ready` | `ready` |
| `start` | 等待 GAME_LOADING |
| `load-test` | `load-test` |
| 观察 GAME_STARTED、初始单位/建筑ID和周期快照 | 观察相同房间的权威状态 |
| `train 自己Keep的ID WORKER` | `stop 自己的单位ID` |
| `surrender`（一方即可） | 观察 GAME_OVER |
| `leave` | `quit` |

`load-test`只验证本地正式地图和配置，明确使用TEST_ONLY资产版本，不声称验证JavaFX核心素材。默认服务端也采用TEST_ONLY；正式版本需团队提供真实素材清单，设置 `SERVER_ASSET_MANIFEST_VERSION` 并由实际客户端检查。测试端不打印重连令牌。

## 2026-12-27 网络功能
- Task 5：仅Host且双方Ready允许START_GAME；保持READY并锁定加载；GAME_LOADING协商版本，LOAD_READY绑定loadingId，两方成功才初始化原GameEngine；失败、30秒到期或加载断线重置/清理大厅。
- Task 6：已有九种指令通过GameWireAdapter转换，按房间Tick队列调用真实权威引擎。支持群体逐单位结果、30请求/秒、拒绝跨房间/未开始命令、请求去重、每50ms逻辑推进及每2Tick快照。快照按实体集合分片，测试端原子组装并拒绝旧快照；统一GAME_OVER。
- Task 7：保留昨日5秒心跳与15秒检测，接入每人独立256位令牌、SHA-256摘要、30秒重连窗口、轮换与完整快照恢复。正常玩法请求ID跨重连去重，超时通过原引擎结算。重连协议在实际TCP自动测试覆盖；控制台交互未实现自动重连按钮。
- ENTER_KEEP、EXIT_KEEP及真实驻守字段尚未进入这个旧引擎，不虚构状态/操作；需Student 2/4正式接口。所有房间仍共享服务同步锁，云端两房满载与攻击压力测试待Task 9。公开部署需团队确定安全传输和资产清单；课程测试建议保持回环+SSH隧道。
- 详见 `docs/Student3-Match-Network-2026-12-27.md` 和本日真实测试日志。

## 数据基线（保持不变）
地图：160×160，等距瓦片64×32，180°对称；人口200/玩家，单位人口1，训练队列5/建筑。30分钟（36000 Tick），逻辑20Hz，计划快照10Hz。允许同阵营，两名玩家均合法选择并Ready才满足开局大厅条件。每方开局免费创建一名统帅，不训练、不复活；Keep只训练Worker，驻守及6格警戒出城为SRS规则，实际游戏逻辑由Student 2负责。初始资源木300、石200、食物300、金200、铁200。

- `shared/src/main/resources/config/game-config.json`：平衡版本1.4。
- `shared/src/main/resources/maps/default.json`：地图2.1。
- `shared/src/main/resources/maps/default.sha256`：规范化JSON摘要。
- `ConfigLoader.mapContentSha256()`使用排序键与无空白的规范JSON；不可使用原始文件字节摘要替代。地图变更须由团队更新对应版本及摘要。
- 坐标范围0..159；建筑坐标表示占地左上角。保持正式地图和配置不变。
- 本地设置由Student 4负责；`SessionTokenHolder`仅在客户端会话内存保存重连令牌。
- 相关公共接口候选见 `docs/protocol-alignment-candidate.md`；未经团队确认不改动共有枚举、模型及SRS。

## 交付
`docs/`中的历史Student 4英文文档提供中文译版，保留原作者归属与历史验证边界。本次未修改其他成员源码。不得将本次独立检查当作全项目Maven、完整在线对战或云端验收。提交源码及实际测试记录，排除 .git、target、IDE缓存。



## 2026-12-27 Windows 实机复验（当日后续）

上述独立编译与测试记录为当天首次验证；随后提交人在 Windows 的实际 Maven 环境完成复验：Shared 154/154、Server 71/71，合计 225/225，零失败、错误、跳过，clean test 和 clean package 均 BUILD SUCCESS。运行新 JAR 后，两名真实本地控制台玩家同阵营进入比赛，Guest 工人训练成功（ID 29、单位总数 6→7），Host 越权指令被 NOT_OWNER 拒绝，Guest 认输后 Host 获胜（endTick=5571）。Host 控制台先前的认输输入出现 Unknown command，后改由 Guest 成功完成；原因未确认。正式 P0 资源和 JavaFX 最新客户端尚未验收，12月27日未部署新云实例。

完整补充报告：`docs/Student3-Windows-Test-Report-2026-12-27.md`；Windows 控制台实际摘录：`evidence/student3/windows-test-2026-12-27.txt`。本次仅增加测试记录，所有 Java 源码与构建配置保持不变。
