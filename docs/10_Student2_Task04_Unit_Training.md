# Student 2 第4项：单位属性与训练系统开发

日期：2026-12-26；开发分支：feature/game-logic；依据：SRS V1.4、成员4 Shared edit_7 及第3项集成基线。

## 1. 今日完成内容

沿用第3项已验证的 GameEngine 与正式 Shared，不重新创建公共配置、地图或网络模型。完善服务端训练流程及人口预约的计算、防御性验证和自动化测试。游戏内提示保持英文，代码新增注释及本说明使用中文。

## 2. 单位属性与训练来源

数值均由 Shared 的 config/game-config.json 读取，以下表格仅用于说明和对照 SRS 7.3，不是新增硬编码。

| 单位 | 阵营 | 训练建筑 | HP | 移速（格/秒） | 伤害 | 射程（格） | 冷却（秒） | 训练（秒） | 费用 |
|---|---|---|---:|---:|---:|---:|---:|---:|---|
| Worker | 双方 | Keep | 60 | 2 | 0 | 0 | 0 | 6 | Food 50 |
| Swordsman | 双方 | Barracks | 150 | 2 | 20 | 1 | 1 | 8 | Food 50 |
| HorseArcher | 奥斯曼 | Stable | 120 | 3 | 15 | 5 | 1.5 | 10 | Wood 30、Food 65、Gold 20 |
| Archer | 拜占庭 | Barracks | 90 | 2 | 15 | 5 | 1.5 | 10 | Wood 30、Food 60 |
| Artillery | 双方 | SiegeWorkshop | 180 | 1 | 60 | 8 | 4 | 18 | Wood 100、Iron 60、Gold 40 |
| Sultan | 奥斯曼 | 不可训练 | 300 | 2 | 30 | 1 | 1 | — | 开局免费 |
| Emperor | 拜占庭 | 不可训练 | 300 | 2 | 30 | 1 | 1 | — | 开局免费 |

每阵营五类单位（四类可训练单位和一类统帅），每个单位占1人口。开局每侧2名 Worker、1名对应阵营统帅及1座 Keep；同阵营玩家按 playerId/slot 区分。

## 3. 实现细节

- GameEngine.execute 对训练操作检查比赛状态、玩家、建筑 ID 与所属权；只有已完工的合法训练建筑可以接收命令。
- 根据 UnitConfig.trainable、阵营及双方的训练来源配置检查合法性；统帅训练一律拒绝。
- 每座建筑独立 FIFO 队列，最多5项。每玩家的活动人口与所有建筑预约人口之和不得超过200。校验资源后一次扣费并入队，拒绝时权威快照保持不变。
- TrainingReservation 保存单位类型、剩余 Tick 与预约人口；只有队首推进倒计时。单位按20Hz训练，6/8/10/18秒对应120/160/200/360 Tick。
- 队首归零，从合法空闲的建筑四邻接周边格出生；按 y、x 升序确定位置（普通出生的稳定实现选择，SRS 未规定顺序）。不可占用单位、资源、建筑或不可通行地形格；无合法格保持0 Tick及原预约，待后续 Tick 重试，不重复扣费。开放城门可通行但仍为建筑占地，不作为出生格。
- 成功出生原子地将预约转换为活动人口并发布 UNIT_TRAINED，通过快照同步队列及实际人口。
- 单位死亡释放人口及地图占位；建筑毁灭清除其全部预约且不退款；比赛结束清除预约并冻结状态。
- 统帅死亡不单独判负且不能重新训练。驻守、自动迎敌、网络命令路由属于后续任务，本次不宣称完成。

## 4. SRS 对照与验证

| 需求 | 验证项 |
|---|---|
| FR-024、FR-026（原子资源消耗与防作弊） | exactCostAndOneShort、concurrentQueueRequests |
| FR-034/035、FR-039/040、7.3（阵营、初始单位、属性/人口） | baselineAttributes、initialFactionAndCommander、allLegalTrainingAndExactTicks、capAcrossTrainingBuildings |
| FR-038、FR-042、FR-074、FR-075（训练及队列、所有权、Worker、人口数据） | fifoAndQueueSnapshot、fivePerBuildingAndParallelQueues、ownershipAndUnfinished、blockedSpawnKeepsFifoAndCost、openGateIsNotFreeSpawnCell |
| FR-090/091、AC-27（阵营专属单位与炮兵） | allLegalTrainingAndExactTicks、invalidFactionAndTrainingSource |
| FR-041、FR-092 中统帅唯一性及不可重训、AC-28 的相应子项 | commanderNeverTrainable、deathReleasesPopulationAndDestroyedQueue |
| 配置隔离、结束状态 | configIsolationAndInvalidTrainingDuration、matchEndReleasesReservations |

16项专项检查、14项第3项检查、25项游戏逻辑回归全部通过。测试场景通过包内构造器复制配置/地图，局部改动只用于测试边界；正式 Shared 配置与地图文件未改动。JUnit 包装与独立检查共享同一断言代码。当前环境使用 Java 21 编译器和独立检查程序，未运行 Maven/Surefire；不能将其标为 Maven BUILD SUCCESS。真实输出见 evidence/student2/task04。

## 5. 本地 Maven 验收

在项目根目录执行：

```powershell
mvn -pl server -am clean test
mvn -pl server -am "-Dtest=Task04UnitTrainingTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

专项预期16项；全量包含55项 Student 2 测试及现有 Student 4 Shared 测试，实际数量以 Maven 日志为准。若团队分支已有 Student 3 网络代码，保留其文件并重新执行全量测试。

## 6. 仅提交 Student 2 增量

- server/src/main/java/com/twinfront/server/game/GameEngine.java
- server/src/test/java/com/twinfront/server/game/Task04UnitTrainingChecks.java
- server/src/test/java/com/twinfront/server/game/Task04UnitTrainingTest.java
- docs/10_Student2_Task04_Unit_Training.md
- evidence/student2/task04/

ZIP为独立验证用项目源码快照，沿用第3项已集成 Shared 的基线，不是当前 GitHub 团队分支的完整合并版。团队合并时只合入以上增量，不覆盖其他学生文件。根目录的 student2-task04.patch 为相对第3项集成基线的三个 Java 源码的增量补丁；先在团队项目根目录运行 git apply --check，再决定是否应用；存在冲突时人工合并。

补充兼容性验证：在独立临时编译目录加入12月25日收到的 Student 3 Network Handoff（不修改本ZIP源码），网络代码编译成功并完成11/11本地 TCP 独立检查；该验证仅覆盖已实现大厅/通信功能，不代表游戏命令已接入网络。日志为 student3-handoff-compatibility.txt。
