# Lords Of Kings — Student 3 集成基线（2026-12-25）

本包重新以 Student 2 的 Task03-Shared-Integrated（基于 Student 4 edit_7）的最新共享模块为起点，而不是覆盖旧的 Student 3 V1.2 独立工程。Student 2 游戏引擎与 Student 4 生效的源码、地图、配置、测试完全保留；仅合入 Student 3 的网络代码及新的协议适配候选实现。Student 1 最新JavaFX代码未提供，不能宣称四人最终合并已经完成。

## 使用方法
打开此 ZIP 中 TwinFront 目录（包含根 pom.xml），JDK 21，等待 Maven 同步。
```powershell
java -version
mvn -v
mvn -pl server -am clean test
mvn -pl server -am clean package
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
```
服务端启动须出现经过验证的 mapVersion=2.1、balanceVersion=1.4、size=160x160，以及监听 127.0.0.1:7777 的信息。服务端如果发现配置或地图摘要不一致，会拒绝启动。默认使用本地回环，受控课程调试，不是公网服务器。

另外打开两个终端：
```powershell
java -cp server/target/twinfront-server-1.0.0-SNAPSHOT.jar com.twinfront.server.tools.TestClient 127.0.0.1 7777
```
Host输入 create；Guest输入 join 加六位实际房间码；两端均 faction OTTOMAN，再分别 ready。两端应收到 READY。可使用 unready、leave、quit。Lobby阶段不运行真实比赛Tick；正式开始加载及在线游戏尚未接入。

## 代码边界
- 原 Student 4 生效配置：shared/src/main/resources/maps/default.json (2.1)、maps/default.sha256；config/game-config.json (1.4)。禁止把旧Shared模块覆盖回来。
- 原 Student 2：shared/game 与 server/game，未重新实现或改写。
- 本次 Student 3：8个已验证的网络源/测试文件，加2个网络协议适配类和2个适配测试文件，共12个Java路径。仅替换原工程的空壳 ServerMain；其他均为新增文件。
- OfficialMatchMetadata：调用Student 4的 ConfigLoader.mapContentSha256()、validateAll 读取并校验正式资源。
- GameWireAdapter：独立的候选DTO适配边界，已测试输入转换及输出字段；没有接入RoomService的真实比赛路由或快照发送。
- docs/Student3-Integrated-Baseline-2026-12-25.md：日报及验证结果。
- docs/protocol-alignment-candidate.md：待四人确认的接口取舍。
- docs/protocol-alignment-probe-examples.json：实际适配输出及候选元数据，不是运行中的游戏网络抓包。
- docs/student3-integrated-merge.patch：针对提供的Student2集成基线的Student3代码补丁，合并前用 git apply --check 检查。在最新团队分支存在冲突时人工协调。

## 真实测试状态
本次实际使用Java 21编译全部生产代码；14地图/资源、25游戏回归、11真实TCP、7适配独立检查通过，共57项。另独立启动ServerMain并用两个TestClient实际完成同阵营Ready及Guest退出。独立检查与JUnit包装共享断言，但本环境没有Maven，新的57项Windows/Maven运行待开发者验证。此前学生Windows 11/11是旧独立网络模块的真实记录，不能当成新提交包的Windows结果。

## 尚未完成
START_GAME与LOAD_READY、地图/素材协商、GameEngine网络接入、10Hz网络快照分片广播、命令路由、双向心跳、重连、华为云等仍属后续任务；接口适配候选需四人确认。旧docs/07及SRS/设计说明书中的候选差异请通过团队评审统一，不能擅自修改已确认的游戏规则。

## 2026-12-26 后续开发
本文件上文为12月25日历史记录；当前网络运行指南以根目录 README 为准。已实现双向心跳及独立断线检测，新增重连凭据组件（尚不接入真实比赛）。12月26日测试及提交范围见 `docs/Student3-Heartbeat-Recovery-2026-12-26.md`。本包仅使用前一天已验证共同基线，其他成员新任务待完成后再合并。

12月26日Windows实测已补充：Maven test及package均BUILD SUCCESS，server 64/64通过；实际JAR启动、同阵营READY、30秒以上空闲保持、正常退出验证成功。详见当日开发记录及两个Windows终端摘录。


## 2026-12-27 网络开发
此前“尚未接入”属于12月25/26日记录。当前已接入真实加载、原GameEngine的命令与状态、分片及重连。请以根 README 和 `docs/Student3-Match-Network-2026-12-27.md` 为本日指南。其他学生的代码和资源逐文件验证保持原样；正式资产、驻守命令、最新四人集成仍待补齐。



## 2026-12-27 Windows 实机复验（当日后续）

上述独立编译与测试记录为当天首次验证；随后提交人在 Windows 的实际 Maven 环境完成复验：Shared 154/154、Server 71/71，合计 225/225，零失败、错误、跳过，clean test 和 clean package 均 BUILD SUCCESS。运行新 JAR 后，两名真实本地控制台玩家同阵营进入比赛，Guest 工人训练成功（ID 29、单位总数 6→7），Host 越权指令被 NOT_OWNER 拒绝，Guest 认输后 Host 获胜（endTick=5571）。Host 控制台先前的认输输入出现 Unknown command，后改由 Guest 成功完成；原因未确认。正式 P0 资源和 JavaFX 最新客户端尚未验收，12月27日未部署新云实例。

完整补充报告：`docs/Student3-Windows-Test-Report-2026-12-27.md`；Windows 控制台实际摘录：`evidence/student3/windows-test-2026-12-27.txt`。本次仅增加测试记录，所有 Java 源码与构建配置保持不变。
