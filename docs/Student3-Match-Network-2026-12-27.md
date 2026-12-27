# 2026年12月27日 Student 3 开发记录
项目：Lords Of Kings / TwinFront；依据 SRS V1.4，协议 V2。
范围：Student 3 网络/服务器代码。以上一日已验证的 Submission 为基线，不使用其他同学尚未提交的最新实现。12月26日华为云大厅测试是历史记录，今天未购买新云实例。

## 当日完成
| 任务 | 今日实现 | 尚需协调/确认 |
|---|---|---|
| 5 阵营选择与比赛启动 | 双方同阵营可选；Host权限、READY锁定、版本协商、按轮次确认、30秒加载窗口；调用现有权威引擎初始化 | 正式JavaFX客户端核心素材校验、真实资产清单 |
| 6 游戏指令与状态同步 | 9种现有命令、队列及去重、按Tick执行、10Hz完整快照发送、超限分片、测试端原子重组、关键事件、GAME_OVER | ENTER_KEEP/EXIT_KEEP及实际驻守字段、完整GUI联调、满载带宽与容量 |
| 7 断线检测与重连 | 心跳、30秒窗口、每方单独令牌、哈希存储、轮换、恢复槽位/指令去重/完整快照、超时交给原引擎 | UI自动重连、最终网络安全与真实云环境验证 |
| 8 云部署 | 保留12月26日成功的ECS/SSH隧道部署方法 | 当日新版本尚未向云部署，不产生本日费用 |
| 9/10 并发及集成 | 本地双房间四连接隔离检查 | 正式云端压力、安全测试、4人最终集成 |

## 接口与实现细节
1. 服务启动读取已经校验的正式地图2.1、平衡1.4及规范SHA-256。START_GAME无payload，仅Host、两玩家已选择阵营并Ready时接收。发出 `GAME_LOADING`，房间状态仍为READY，loading=true，锁定重复开局、改阵营及准备改动。LOAD_READY通过 `loadingId` 关联本轮，`success` 表示客户端加载结果。两个独立玩家确认成功并精确匹配元数据后进入IN_GAME，单播GAME_STARTED和各自令牌，随后初始tick=0完整快照。失败、版本不符、超时或大厅脱离时取消加载，清空Ready；Host脱离关闭房间。
2. 现有引擎GameEngine.createDefault、execute、moveGroup、advanceTick、snapshot、disconnectTimeout由Student 2/4已有代码提供，未被修改。玩家归属使用会话绑定UUID而非阵营；两个玩家可选择同阵营。普通命令先校验协议、成员、状态、结构，再由原引擎验证所有权、路径、资源。每房队列上限256；每逻辑帧前顺序处理合法入队请求及断线到期；同Tick结果由原引擎确定。已支持MOVE_UNIT/GATHER/BUILD/RESUME_BUILD/TRAIN/ATTACK/STOP/SURRENDER/SET_GATE。群体MOVE_UNIT依原引擎moveGroup；群体ATTACK/STOP逐单位给出结果。ENTER_KEEP/EXIT_KEEP暂返回BAD_REQUEST（旧引擎无相应类型）。
3. 20Hz调度目标（50ms），原引擎每2Tick生成快照。STATE_SNAPSHOT中mapVersion、matchTick、实体和资源来自真实引擎。分片使用payload中的snapshotId、partIndex、partCount，重复快照元信息，实体只出现一次，最大65536 UTF-8字节。测试端只应用同房间、同Tick、元信息一致且完整的集合，拒绝旧Tick。正式UI的渲染/插值由Student 1负责。
4. RECONNECT需先HELLO（同UUID，已断线原槽位），顶层roomId和payload.reconnectToken；不能只凭UUID取回槽位。256位安全随机令牌在GAME_STARTED分别单播；摘要保存在服务端内存；收到重连成功单播新令牌和完整快照。旧凭据立即失效。重连凭据不进入普通请求缓存或日志，缓存仅延续游戏命令；请求ID同一场跨连接须唯一（推荐UUID）。结束令牌失效，统一GAME_OVER，超时由旧引擎判定。若新令牌响应丢失，旧令牌不能恢复；无持久化、无跨服务器恢复。测试用TCP明文应通过SSH隧道，不建议直接暴露公网。
5. 加载确认字段及群体结果字段是基于既有SRS的网络候选，需正式团队对接。SRS要求实际P0素材检查；TEST_ONLY明确只供本地命令行测试。服务器不提供虚构正式素材版本。正式部署时设置SERVER_ASSET_MANIFEST_VERSION，并由真实客户端检查后再发送success=true。当前无驻守字段，不填造假空值。
6. 当前原型以共享锁串行保证状态一致性，独立写线程防止阻塞发送，过载时限制追赶；未声称压力下恒定20Hz/10Hz。请求缓存65,536条为30分钟正常限流预留空间；长时恶意负载内存边界仍需正式压力测试。请求重放仅同会话或重连后的同局玩法缓存；终局清除玩法缓存。服务端临时存储会话，无账号级认证，UUID不是认证凭据。

## 测试端操作（Windows）
打开项目根目录运行：
```powershell
mvn -pl server -am clean test
mvn -pl server -am clean package
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
```
另外两窗口运行：
```powershell
java -cp server/target/twinfront-server-1.0.0-SNAPSHOT.jar com.twinfront.server.tools.TestClient 127.0.0.1 7777
```
Host create；Guest join实际六位码；两方 faction OTTOMAN、ready；Host start；双方收到GAME_LOADING后分别 load-test。应看到GAME_STARTED、自己单位及Keep ID、STATE_SNAPSHOT。可用 train KEEP_ID WORKER、stop UNIT_ID、move UNIT_ID X Y、surrender；一方认输后两端看到GAME_OVER。测试端的load-fail可测试加载失败。重连及切片测试由自动化覆盖，交互测试端并非正式游戏客户端。

## 验证范围
见 evidence/student3 中日期为2026-12-27的独立执行记录。环境使用Java 21模块编译器及此前用户提供的依赖JAR，该独立环境未安装Maven；此段为Windows复验前的记录、无logback绑定（独立执行时SLF4J输出NOP提示）。独立检查与JUnit包装共用同一套断言。不得把本日结果表述为新版本华为云、正式素材、实时UI或完整网络安全验收。

### 当日最终实际结果
| 独立测试组 | 通过 |
|---|---:|
| Student 2 游戏逻辑回归 | 25/25 |
| 地图与资源回归 | 14/14 |
| TCP大厅/帧编解码/权限/限流 | 11/11 |
| 协议适配 | 7/7 |
| 心跳与凭据组件 | 7/7 |
| 新比赛网络/加载/重连/分片/隔离 | 7/7 |
| 合计 | 71/71 |

实际新检查包含Host/Guest限制、禁止提前游戏指令、错误地图版本/旧加载轮次、350ms缩短的加载超时单测（生产30秒）、双方真实开局6单位2Keep、指令所有权、TRAIN重试只占一份人口预约、群体逐单位结果、快照Tick间隔、token轮换及拒绝旧token、恢复历史指令回执、双房间、真实断线后30,037ms终局、120,891字节合成快照拆成2片并无损原子重组。另启动真正的ServerMain及两个TestClient进程，实际完成同阵营开局、训练请求以及认输GAME_OVER（双方一致）。以上为本机Java测试，不是云端性能验收。
源文件校验：shared 33、client 7、server/game 4、游戏测试5、测试资源1及父级/server pom均逐字节与昨日基线相同。Student 3 Java源/测试共10个变更路径。原SRS未修改。


## 2026-12-27 Windows 实机复验（当日后续）

上述独立编译与测试记录为当天首次验证；随后提交人在 Windows 的实际 Maven 环境完成复验：Shared 154/154、Server 71/71，合计 225/225，零失败、错误、跳过，clean test 和 clean package 均 BUILD SUCCESS。运行新 JAR 后，两名真实本地控制台玩家同阵营进入比赛，Guest 工人训练成功（ID 29、单位总数 6→7），Host 越权指令被 NOT_OWNER 拒绝，Guest 认输后 Host 获胜（endTick=5571）。Host 控制台先前的认输输入出现 Unknown command，后改由 Guest 成功完成；原因未确认。正式 P0 资源和 JavaFX 最新客户端尚未验收，12月27日未部署新云实例。

完整补充报告：`docs/Student3-Windows-Test-Report-2026-12-27.md`；Windows 控制台实际摘录：`evidence/student3/windows-test-2026-12-27.txt`。本次仅增加测试记录，所有 Java 源码与构建配置保持不变。
