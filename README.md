# TwinFront / Lords Of Kings

双人在线二维等距视角即时战略游戏，采用 Java 21、Maven、JavaFX 和 TCP 客户端／服务器架构。

本次提交：Student 2 — 第4项「单位属性与训练系统开发」（2026年12月26日）。需求基线为 SRS V1.4，平衡配置版本为 1.4，正式地图版本为 2.1。

## 一、项目结构

| 模块 | 主要内容 |
|---|---|
| `shared` | 公共枚举、游戏配置、地图模型、配置加载与校验、游戏命令和状态数据 |
| `server` | 服务端权威游戏逻辑、世界地图、资源与训练系统；网络模块由 Student 3 负责 |
| `client` | 客户端界面、渲染及本地设置；界面模块由 Student 1 负责 |
| `docs` | 设计、开发与测试说明 |
| `evidence` | 实际检查结果与测试日志 |

## 二、本次完成内容

在第3项世界地图与资源系统的基础上，完成以下单位与训练逻辑：

- 从统一配置读取奥斯曼和拜占庭阵营的单位属性、训练时间、费用及训练来源。
- 每玩家人口上限200，每个单位占1人口，每座训练建筑最多5项预约。
- 训练前原子检查归属、阵营、建筑状态、队列、人口和资源；合法时一次扣费并预约。
- 训练采用先进先出队列；完成后从建筑周围合法空闲格出生。出口堵塞时保持预约，不重复扣费。
- 单位死亡释放人口及占位；训练建筑损毁清除未完成预约且不退款。
- 双方各自开局免费生成唯一统帅，禁止训练或复活统帅。

| 单位 | 所属阵营 | 训练建筑 | 训练时间 |
|---|---|---|---|
| Worker | 双方 | Keep | 6秒 |
| Swordsman | 双方 | Barracks | 8秒 |
| HorseArcher | 奥斯曼 | Stable | 10秒 |
| Archer | 拜占庭 | Barracks | 10秒 |
| Artillery | 双方 | SiegeWorkshop | 18秒 |
| Sultan／Emperor | 对应阵营 | 仅开局生成 | 不可训练 |

统帅驻守和自动迎敌、完整网络游戏命令接入及客户端界面属于后续开发或其他成员职责，不作为本次验收完成项。

## 三、构建与测试

需要 Java 21 和 Maven 3.9 或兼容版本。在包含 pom.xml 的项目根目录执行：

```powershell
mvn -pl server -am clean test
```

单独验证第4项：

```powershell
mvn -pl server -am "-Dtest=Task04UnitTrainingTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

构建全部模块时执行：

```powershell
mvn clean install
```

### 本次实际验证

| 检查内容 | 通过数 |
|---|---:|
| 第4项专项检查 | 16/16 |
| 第3项地图与资源检查 | 14/14 |
| 游戏逻辑回归检查 | 25/25 |
| Student 3 网络交接包兼容性检查（独立临时环境） | 11/11 |

上述结果来自 Java 21 编译及独立检查程序，网络检查使用本地 TCP；所有检查均通过。当前验证环境未安装 Maven，因此 Maven/JUnit 的实际构建结果以本地运行日志为准。Student 3 网络源码未加入本次独立提交包，网络检查并不表示完整游戏联机功能已实现。

专项测试类：`Task04UnitTrainingTest`；独立检查及共享断言：`Task04UnitTrainingChecks`。

详细说明见 `docs/10_Student2_Task04_Unit_Training.md`，实际日志见 `evidence/student2/task04/`。

## 四、配置与地图

- `shared/src/main/resources/config/game-config.json`：SRS V1.4 平衡参数。
- `shared/src/main/resources/maps/default.json`：正式160×160固定地图（版本2.1）。
- `shared/src/main/resources/maps/default.sha256`：规范化 JSON 的 SHA-256 摘要。
- `ConfigLoader`：检查版本、数值、阵营、单位及建筑训练映射、地图对称性、资源节点、初始实体与可达性。

正式地图采用180度对称布局，资源节点预设且库存有限。每方初始资源为 Wood 300、Stone 200、Food 300、Gold 200、Iron 200。每方初始1座 Keep、2名 Worker 与1名对应阵营统帅。

网格坐标范围为0至159；建筑坐标表示占地左上角，单位坐标表示所在网格。点的180度镜像为 (159-x,159-y)，建筑左上角的镜像为 (160-x-w,160-y-h)。

地图摘要由 `ConfigLoader.mapContentSha256()` 计算，不受 JSON 缩进及换行符差异影响。地图修改须由团队协调，同时更新版本与摘要；本次未修改 Student 4 的正式配置和地图。

## 五、公共接口及本地设置

继续沿用 Student 4 的公共枚举、UnitConfig、BuildingConfig、GameConfig、MapConfig、Position 与 ConfigLoader。游戏逻辑通过 GameEngine、GameCommand、CommandResult、GameSnapshot、GameEvent 与 TickUpdate 接口提供服务。线上 DTO 转换仍需与 Student 3 统一。

客户端本地设置保留 Student 4 的实现：SettingsRepository 提供加载、保存及重置；LocalSettingsStore 保存玩家标识、服务器地址、音量及窗口模式；SessionTokenHolder 仅在内存保存重连令牌，不写入设置文件。

## 六、提交与合并

本包为第3项集成基线上的 Student 2 独立开发快照，不是团队 GitHub 主分支完整合并版。合并至 `feature/game-logic` 时保留其他成员更新，使用 `student2-task04.patch` 前先执行：

```powershell
git apply --check student2-task04.patch
```

如有冲突，逐文件对照合并，不覆盖其他成员代码。提交时排除 .git、target、IDE 缓存等生成文件。游戏界面及游戏内提示使用英文；本人新增代码注释与开发说明使用中文。
