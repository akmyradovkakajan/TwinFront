# Student 3（Begench）— 2026年12月26日网络开发与验证记录

## 一、开发范围
保持12月25日团队集成基线（SRS V1.4、Protocol V2、地图2.1、平衡1.4、160×160）。本次提前推进第7项的独立网络基础，不依赖其他成员尚未完成的任务。Arslan的GameEngine、Shelton的Shared与地图/配置、Kakajan的界面均未修改；未合并Student 2第4项新代码。所有README和Markdown说明采用中文；历史Student 4资料为中文译版，并保留原归属。英文类名、协议字段和游戏交互不变。

## 二、SRS 要求追踪
| 需求 | 本次实现 | 状态 |
|---|---|---|
| FR-059、NFR连接时序、AC-20 | 双向5秒PING/PONG、15秒无有效心跳断开，TCP异常立即清理，独立监测不依赖读超时 | 已实现，真实本地TCP验证；对局内通知待接入 |
| FR-060、NFR令牌安全、AC-12 | 256位随机令牌、服务端仅保存SHA-256、玩家/房间/槽位绑定、30秒窗口、轮换、终局失效 | 独立组件已测试；网络RECONNECT与完整快照恢复待接入 |
| FR-061、组长补充规则 | 同房间一次提取已到期的玩家，留给统一Tick结算 | 到期提取已测试；权威比赛判负/平局仍由GameEngine处理 |
| 正常指令限流、请求去重 | 保留30条/秒；心跳不计入；独立16条/秒心跳防洪（实现防护，不改变游戏规则或正常指令上限） | 已验证 |
| 日志安全 | 超时事件含roomId、类型、tick；正常PONG不刷屏，令牌组件不记录明文、不落盘 | 本实现已检查；未来线上令牌传输及日志验收待执行 |

## 三、处理流程
### 双向心跳
HELLO→WELCOME→两端每5秒发送携带自身/目标玩家UUID和独立requestId的PING（空payload）→对端使用相同requestId回PONG（空payload）。未匹配、重复、过期PONG不得刷新计时；新合法PING可刷新，重复PING只重放且不续期。普通命令及错误消息不刷新。服务端使用System.nanoTime()，100ms轮询检查，达到15秒关闭连接。测试端同样独立检测。实际检测误差受调度影响；大厅按原Host关闭房间/Guest离开清理规则处理，不保留大厅重连槽位。

### 独立重连凭据（非已上线RECONNECT）
`ReconnectRegistry`从比赛开始的集成入口取得唯一(roomId,playerId)及slot。
1. `issue`生成32字节安全随机值，编码为43字符Base64URL，服务端仅保存其SHA-256；明文Grant仅用于本人将来的专用GAME_STARTED单播，禁止缓存含明文的响应、公开广播或日志。
2. `markDisconnected`记录首次断线单调时间；重复回调不重新计时。
3. `redeem`检查绑定键、格式、恒定时间摘要比较、已断线状态和截止时间（不足30秒）。有效时原子轮换并撤销旧令牌；返回原slot及新令牌。在线会话不能被抢占。
4. `collectExpired`以roomId提取到期玩家一次，清除凭据；不直接提交结果，后续由GameEngine在同一Tick统一处理包括DRAW_MIXED_FORFEIT的已确认规则。
5. `invalidateRoom`终局删除该房间全部凭据。
当前组件尚未通过RoomService路由，客户端未接入自动重连与完整快照，禁止宣称AC-12线上验收成功。协议既定RECONNECT/RECONNECT_RESULT字段保持不变，未来联调时实现MATCH_ENDED、slot、结果以及全量快照并处理轮换后响应丢失；不向大厅发放令牌。

## 四、实现路径
- `server/src/main/java/com/twinfront/server/net/HeartbeatState.java`：双向心跳计时与去重。
- `server/src/main/java/com/twinfront/server/RoomService.java`、`ClientSession.java`、`ServerMain.java`：连接监测、校验、防洪、清理。
- `server/src/main/java/com/twinfront/server/tools/TestClient.java`：控制台自动发送、响应心跳及断线检测。
- `server/src/main/java/com/twinfront/server/net/ReconnectRegistry.java`：独立重连凭据生命周期。
- `server/src/test/java/com/twinfront/server/Student3RecoveryChecks.java`、`Student3RecoveryTest.java`：共享断言的独立检查和JUnit入口。

## 五、验证结果（实际执行）
本环境Java 21.0.13.1，使用JDK编译器及之前验证的依赖JAR编译全部生产源码和独立检查类；没有Maven、JUnit运行时，初次独立验证时没有Maven与JUnit运行时；随后开发者在Windows完成Maven验证，见第六节。以下为初次独立Java runner结果，与Windows Maven结果分开记录。

| 检查组 | 通过/总数 | 说明 |
|---|---:|---|
| Student 2 地图和资源回归 | 14/14 | 历史基线回归 |
| Student 2 游戏逻辑回归 | 25/25 | 历史基线回归 |
| Student 3 协议适配 | 7/7 | 原有适配检查 |
| Student 3 TCP及大厅 | 11/11 | 原有真实回环TCP |
| Student 3 心跳、凭据及防洪新增检查 | 7/7 | 真实TCP及组件测试 |
| 合计 | **64/64** | 0失败 |

新增7项包含：5/15秒边界、心跳重播、令牌绑定和轮换、30秒到期及房间隔离、并发令牌兑换、真实双向心跳及超时、心跳防洪。真实TCP结果：静默15.05秒、无效PONG15.05秒、重复PING15.14秒断开；合法连接保持18秒且正确接收Guest离开更新。另独立运行ServerMain与两个TestClient，双方同阵营READY后空闲20秒，仍能完成取消Ready、重新Ready及离开操作。此控制台冒烟测试另列，不计入64项。

本次运行原始记录位于 `evidence/student3/` 的日期为2026-12-26的日志。其他成员历史日志及12月25日旧记录保持独立，不计为本次结果。

## 六、Windows复核（已执行）
从本包项目根目录运行：
```powershell
mvn -pl server -am clean test
mvn -pl server -am clean package
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
```
开发者 Begench 在 Windows 本机实际完成下列复核（来自其12月26日终端摘录）：

| 操作 | 实际结果 |
|---|---|
| Maven clean test（11:56:38） | server 64/64通过，0失败、0错误、0跳过，Reactor BUILD SUCCESS，32.540秒 |
| Maven clean package（11:57:47） | Student3RecoveryTest 7/7，server 64/64，BUILD SUCCESS，29.742秒，成功生成JAR |
| JAR运行（11:58:56） | 地图2.1、配置1.4、160×160，监听127.0.0.1:7777 |
| 双端同阵营与心跳 | 房间190684，两端OTTOMAN且READY；12:02:27.867至12:03:06.076两次普通操作相隔38.209秒，仍正常响应 |
| Guest及Host正常退出 | Guest退出后Host单独保留、Ready清空，随后Host TCP正常退出 |

Maven Shade 存在重叠模块元数据等警告，未阻止构建与运行。证据为用户实际提供的摘录，不是完整原始Maven日志或网络抓包：`evidence/student3/windows-maven-2026-12-26.txt`、`evidence/student3/windows-live-tcp-2026-12-26.txt`。以上为同一代码版本的复核，独立检查与Maven不得相加为128项。

## 七、未完成与联调边界
START_GAME、GAME_LOADING/LOAD_READY、GameEngine真实网络接入、GameCommand路由、10Hz完整快照分片与恢复、比赛阶段RECONNECT、GAME_OVER及Huawei Cloud ECS均未完成。Student 1/2/4继续各自开发；本次变更只修改Student 3网络目录，不重复定义Shared游戏模型，也不提前修改队友代码。TCP目前是课程本地明文协议，公网开放前须完成安全及部署联调；勿把测试令牌/凭据写入文档、配置和日志。
