# Student 1 / Student 2 八方向移动与动画联调说明（2026-12-29）

## 组长确认的接口与需求口径
- 采用 Student 2 提交 61c20fd 对应的修订包：八邻接 A*、正交成本 1、斜向成本 √2、Octile 启发函数、禁止穿角、保持真实速度；继续沿用 SRS V1.4 已确认的平衡数值、曼哈顿攻击射程、地图、20Hz Tick 及 10Hz 快照。
- Shared / 网络的 Facing 保持 NORTH/EAST/SOUTH/WEST 四枚举，平局（|dx|=|dy|）优先 X 轴；不新增协议枚举、不要求 Student 2 传送新的坐标格式。客户端仅在渲染层根据相邻权威网格位移、实际攻击目标（建筑最近占地格）推导八方位，切换摄像机时按 90° 转换。首次快照、重连或非相邻位置修正无法可靠恢复未观测到的走向，遵循服务器 Facing。
- 多单位 MOVE_UNIT 每个单位独立返回 results；客户端显示成功、NO_PATH 和其他失败数量，不将部分成功显示为全部成功，也不改变服务器结果。
- 摄像机仍为四个方向。单位资产文件命名扩展为 type_0/45/90/135/180/225/270/315.png，动画 atlas 为 type_anim_<angle>.png；每张 1024×1024，16 个 256×256 格（前 8 个走路，后 8 个攻击/工作）。建筑仍使用四方向文件名。交互语义及实体 ID 不变。
- 采用新视觉需求：10 种单位各 8 个视角，12 个 P0 建筑各 4 个视角，总计 128 个独立 P0 方向基础图（原 SRS 88 + 新增 40）。Manifest schemaVersion 2 存储 unitDirections 与 directions 两个数组。请 Student 3 在设计说明书中记录，并由组长组织更新 SRS FR-089/DR-04/AC-29 的方向资产数量；不是新增 Shared Facing 枚举。
- 现阶段无需改变其他游戏规则。Student 2 按既定规则继续战斗与防御、统帅驻守、6 格自动迎敌；只有完成实际接口实现并通过联调后才关闭相关需求。Student 3 的网络与 Student 4 的 Shared/地图配置不被本次覆盖。

## 集成边界
仅移植 Student 2 修订包的 GameEngine.java、Pathfinder.java、7 个 Task05/06 游戏逻辑测试与原始需求变更资料；保留较新的 Student 3 TCP 服务端、客户端可靠性/重连模块以及 Student 4 的公共数据。原始修订包中较旧的客户端、服务端入口及网络文件不覆盖本项目。该集成包不是将整份旧工程复制到 develop。
客户端的当前安装基线为 Stage09C + 本 Stage10A；Windows JavaFX 实测后推送 feature/frontend，并向 Student 2 提供最新 commit 编号。未经实测的 GUI 效果、正式素材授权及 Huawei Cloud 验收不标记完成。
