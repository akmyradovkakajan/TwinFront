# Lords Of Kings — Student 3 Windows 实机验证补充报告

**日期：** 2026年12月27日  
**验证范围：** Student 3 网络与服务器；使用当天提交的集成基线（SRS V1.4，网络协议 V2）。  
**测试环境：** Windows PowerShell、Maven、Java 21 项目；服务器与两个控制台测试客户端运行于同一台 Windows 计算机，服务器地址 127.0.0.1:7777。  
**记录来源：** 当日提交人提供的真实 PowerShell 输出（包括 Maven 结果、服务器启动及两客户端消息），不是重新生成的模拟日志。

## 一、Maven 构建与自动化测试

在项目根目录执行：

```powershell
mvn -pl server -am clean test
mvn -pl server -am clean package
```

| 模块 | 通过数 / 总数 | 失败 | 错误 | 跳过 |
|---|---:|---:|---:|---:|
| twinfront-shared | 154 / 154 | 0 | 0 | 0 |
| twinfront-server | 71 / 71 | 0 | 0 | 0 |
| 合计 | 225 / 225 | 0 | 0 | 0 |

- clean test：BUILD SUCCESS，耗时 1 分 5 秒，完成于 10:24:38（UTC+8）。
- clean package：BUILD SUCCESS，耗时 1 分 6 秒，完成于 10:36:02（UTC+8）。
- Maven Shade 已生成可执行 JAR：`server/target/twinfront-server-1.0.0-SNAPSHOT.jar`。
- 225 为一次完整 Maven reactor 测试的总数，不把测试和打包重复执行的结果累加。71 个服务器检查包含网络、协议、恢复测试与原有游戏逻辑回归，不全部归为 Student 3 新增测试。

## 二、服务器启动与配置验证

执行实际构建的 JAR：

```powershell
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
```

10:37:56 服务器成功启动并验证地图与平衡配置：

| 参数 | 实际结果 |
|---|---|
| mapVersion | 2.1 |
| balanceVersion | 1.4 |
| 地图大小 | 160 × 160 |
| mapHash（规范 SHA-256） | 26077b2888f20b83c783493ac1caf675b6011ed556c0d61de1b9675112f6f22d |
| 监听地址 | 127.0.0.1:7777 |
| assetManifestVersion | TEST_ONLY |

TEST_ONLY 表示此次是控制台网络集成验证，不是正式 JavaFX 素材（P0）验收。

## 三、真实双客户端联调

另开两个 PowerShell 窗口运行：

```powershell
java -cp server/target/twinfront-server-1.0.0-SNAPSHOT.jar com.twinfront.server.tools.TestClient 127.0.0.1 7777
```

实际测试房间：870645。Host 位于 slot 1，Guest 位于 slot 2。

| 序号 | 操作 | 实际观察 | 结果 |
|---|---|---|---|
| 1 | 两个测试端分别发起连接 | 两端收到 WELCOME；获得不同 playerId | 通过 |
| 2 | Host create；Guest join 870645 | ROOM_CREATED、JOIN_RESULT accepted=true；房间内两个槽位 | 通过 |
| 3 | 两人均选择 OTTOMAN 并 ready | 两名玩家均 ready=true；ROOM_UPDATE.state=READY | 通过 |
| 4 | Host start | START_GAME accepted=true；GAME_LOADING 提供地图、平衡及加载轮次信息 | 通过 |
| 5 | 两人分别 load-test | LOAD_READY accepted=true；GAME_STARTED；状态切换 IN_GAME；初始快照 tick=0，players=2，units=6 | 通过 |
| 6 | Guest train 22 WORKER | COMMAND_RESULT accepted=true，code=OK；tick 865 出现 UNIT_TRAINED，实体 ID 29；tick 880 的快照 units=7 | 通过 |
| 7 | Host stop 29 | 该实体属于 Guest，返回 accepted=false、NOT_OWNER；拒绝越权控制 | 通过 |
| 8 | 查看两端输出 | Guest 与 Host 均分别观察到 units=7，权威状态持续同步 | 通过 |
| 9 | Guest surrender | COMMAND_RESULT accepted=true；GAME_OVER.resultReason=SURRENDER；Host 获胜，endTick=5571，房间 FINISHED | 通过 |
| 10 | 结束测试端 | quit 后连接关闭，回到 PowerShell | 通过（已提供的终端输出） |

操作过程中 Host 的手动 surrender 输入出现 Unknown command（控制台未发送有效终局请求，仍可见快照）。随后从 Guest 成功完成认输，实际验证终局广播。未确认 Host 输入问题的具体成因，不将其记录为已修复缺陷。自动化测试另外覆盖终局、断线检测、令牌轮换、重连和分片等流程，本次人工联调未重新手动执行所有异常场景。

## 四、阶段结论和后续工作

- Task 5：通过同阵营选择、Host 开局、地图/平衡加载确认及真实比赛初始化的本地验证。
- Task 6：通过真实游戏指令到既有权威引擎、工人训练、权限拒绝、快照递增、比赛结束的联动检查；此前独立测试覆盖群体命令、快照分片及组装等传输行为。
- Task 7：自动化检查通过，包括心跳、断开、重连与凭据轮换。本次手工操作没有重新完整走一遍重连及30秒断线终局。
- Student 1/2/4 的正式客户端、最新游戏逻辑与 Shared 分支仍需后续合并；实际素材验收、统帅进出 Keep 的新引擎接口、正式云端性能与安全测试仍未完成。
- 12月26日华为云 ECS 验证属于上一日的大厅/网络测试。12月27日未创建新的云实例，本报告不宣称此次新版本已经部署至云端。
- 本补充报告仅整理实际测试记录，不修改任何 Java 源码、其他学生的资料、地图、平衡配置或 Maven 文件。

证据摘录见 `evidence/student3/windows-test-2026-12-27.txt`。学生提供的前段 Maven 控制台记录亦保留在同目录，完整终端输出并非全部提供，摘录未补写未见的日志。
