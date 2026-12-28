# Student 2 第3项：世界地图与资源系统集成说明

日期：2026-12-25

## 1. 本次范围

根据组长的进度评审，本次仅将第3项游戏核心逻辑与 Student 4 最新 Shared（edit_7）进行集成。不更改 SRS V1.4 游戏规则，不修改 Student 3 的网络模块，不替换 Student 4 的配置、地图、摘要、测试或客户端代码。已有其他游戏逻辑作为回归测试保留，不视为后续任务验收。

## 2. 已完成的集成

| 原独立项目 | 正式 Shared / 集成处理 |
|---|---|
| MapData | 使用 MapConfig，正式地图 160×160、版本 2.1 |
| initialUnits 混合工人与统帅 | initialUnits 仅含 4 名 Worker；initialCommanders 独立保存双方各一名统帅的坐标，按玩家阵营实例化 |
| GameConfig 内嵌单位/建筑类 | 使用 Student 4 的 UnitConfig、BuildingConfig |
| gatherIntervalSeconds / gatherAmount | workerGatherIntervalSeconds / workerGatherAmount，仍为每 5 秒 10 单位 |
| 原始 JSON 文件字节摘要 | 使用 ConfigLoader.mapContentSha256；正式开局校验 maps/default.sha256 与同一份 JSON 数据，不接受任意 64 位字符串 |
| 出生格镜像 | spawnPoints 为 Keep 左上角，建筑按占地范围做 180° 镜像 |
| 资源节点占位 | 与 Shared 的可达性检查一致，资源节点不可通行、不可建造；库存为每局独立权威状态 |
| 原独立测试地图 | 迁移到 server/src/test/resources/maps/task03-scenario.json，仅用于回归与可控场景，不替换正式地图 |

GameEngine 正式入口先进行摘要检查和 ConfigLoader.validateAll，再进行地图公平性及可达性检查；可变配置在实例内部复制。非正式测试构造入口限制在 game 包内。

正式地图 SHA-256（规范化 JSON）：
`26077b2888f20b83c783493ac1caf675b6011ed556c0d61de1b9675112f6f22d`

## 3. 测试方法

在项目根目录执行：

```powershell
mvn -pl server -am clean test
mvn -pl server -am "-Dtest=Task03WorldResourceTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

新增两个 JUnit 检查：规范化摘要、CRLF 与内容篡改；正式地图、初始统帅、资源节点占位和非法 slot。原 12 项保持覆盖，回归 25 项保留。实际独立检查日志见 evidence/student2；独立检查执行相同的断言方法，并非 Maven/Surefire 输出。此环境无 Maven，最终 Maven 结果需在开发者电脑运行以上命令获取。Student 4 的原始 evidence 日志不是本次构建结果。

## 4. 提交边界

ZIP 以 Student 4 edit_7 的源码为基础。对于团队 Git 现有仓库，请先确认 Shared 已更新到相同版本，只添加本次 Student 2 的目录及文档，不直接覆盖团队仓库：

- server/src/main/java/com/twinfront/server/game/
- server/src/test/java/com/twinfront/server/game/
- server/src/test/resources/maps/task03-scenario.json
- shared/src/main/java/com/twinfront/shared/game/ （既有 Student 2 游戏 DTO，待与 Student 3 协商；GridCell 不可变，Shared Position 为可变坐标；正式协议仍以团队共同确认的接口为准）
- docs/09_Student2_Task03_Integration.md
- evidence/student2/

分支：feature/game-logic。最终集成与全项目网络/UI 测试不属于第3项独立验收。
