# Student 4 评审修改记录（SRS V1.4 基线）

> Student 4 原文的中文译版。本记录仅说明 Student 4 当时提交的内容，不计为 Student 3 本次工作。

| 评审项目 | 已完成修改（按原记录） | 对应文件 |
|---|---|---|
| 1. V1.4 数据配置 | version 为1.4；victory.maxMatchMinutes 为30（36000 Tick）；HorseArcher 费用 Wood 30／Food 65／Gold 20、10秒；Artillery 费用 Wood 100／Iron 60／Gold 40、18秒；调整 Stable、SiegeWorkshop、Mosque/Church、Blacksmith、Marketplace、ResidentialHouse 费用；其他单位及建筑数值与 SRS 7.3 核对无变化；清除 provisional 候选标记 | game-config.json、BalanceBaselineV14Test |
| 2. 统帅 | Sultan/Emperor 开局免费生成，trainable=false，无训练建筑、时间及费用；Keep 仅训练 Worker，任何建筑均不得训练统帅；移除旧 Keep 训练统帅逻辑及测试；保留驻守与6格自动出城配置 | game-config.json、UnitConfig.trainable、ConfigLoader、测试 |
| 3. 公共接口 | 编写接口草案：约定、待定义模型、RESUME_BUILD、DRAW_MIXED_FORFEIT，以及交给 Student 2、3 的问题 | docs/07_Shared_Interface_Agreement.md |
| 4. 本地设置及玩家 ID | JSON 设置7个字段；首次生成 UUID、重启保留、删除后重建；安全处理缺失、损坏及非法内容；重连令牌仅保存在内存；为 Student 1 提供 SettingsRepository 接口 | client/.../settings、LocalSettingsStoreTest（26项） |
| 5. 配置与地图校验 | 实现评审列出的各项检查；去掉「至少20个资源节点」限制；地图2.1及规范化 SHA-256 摘要 | ConfigLoader、ConfigNegativeTest（68项）、MapValidationTest（57项）、MapDigestTest（9项） |
| 6. 文档 | README、项目计划、测试报告及用户手册按 V1.4 重写；不再采用64×64、45分钟、强制不同阵营、Keep 训练统帅、旧费用或坐标 | README.md、docs/04—06 |
| 7. 交付 | 源码包不含 .git、target 或 IDE 文件；原记录要求附上真实 mvn clean install 结果 | 测试报告2.1节 |

## 当时尚未确定的事项（Student 4 未单独决定）
- Student 2：统帅出生格（建议槽位1 (19,19)、槽位2 (140,140)）、实体 ID 类型、认输与断线超时的顺序。
- Student 2 与 Student 3：GameCommand、GameSnapshot、GameEvent、Outcome 的负责人。
- Student 1：JavaFX 代码迁移及运行配置、窗口模式名称。

## 其他成员需了解的公共模型变更
- UnitConfig.trainable：新增，默认 true。
- MapConfig.initialCommanders：新增且必填，每槽位一名；地图 version 为2.1。
- ConfigLoader 更严格：配置版本必须为1.4；旧数值（例如人口50、45分钟、V1.2费用）将被判为非法。

以上待确认事项为历史状态；本包的 Student 2 第3项基线及验证见 09 号文档；后续版本另行联调。
