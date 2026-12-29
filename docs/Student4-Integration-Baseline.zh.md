# Lords Of Kings — Student 4 数据与集成基线
日期：2026-12-29（中国标准时间）；状态：待团队复核。

## 1. 版本与不变约束
- 团队集成基线：develop 与 feature/frontend 最近确认相同，提交 eee05d808d16d7e4e14ffbcf7152ee7757dc5fec。Student 1 Stage11A（菜单/大厅/加载/结算）组长报告本地构建成功；需独立提交、集成。三模块 client/server/shared，Java 21、Maven。
- SRS V1.4：balanceVersion=1.4；每人200人口（活动+预留），最多30分钟/36000 Tick；20 Hz逻辑、10 Hz快照；初始木材300、石料200、食物300、黄金200、铁200；每人主堡一座、工人两名、统帅一名。
- 统帅不得训练；驻守时不可见、不能攻击，敌人进入6格自动迎敌及受阻重试由 Student 2 后续完成/验收，不标记已实现。
- 当前地图 default，2.2，160×160，120预设资源节点，每种24个；180°对称、3座桥；原出生点及初始对象不变。120是本地图设计值，不是所有地图固定数量。ConfigLoader 规范化 JSON SHA-256：
  7f5c68c9a17132b06f0a1038352c394136483d6e55fdb5ee9f4dfddbc917fc11
- Stage10C 开发素材清单具有128/128强制方向图：LOK-DEV-934f9286a3a2de1af2b0a13152ae3a72413e4f9dab8349797371f2865896832c。素材权属、授权、方向及 Stage11A 新UI图均待团队审核，不得改写为 OFFICIAL。
- 八邻接 A*：直行代价1，斜行代价√2，禁止穿障碍角；群体命令按单位返回。Shared 保持四值 Facing（NORTH/EAST/SOUTH/WEST）；客户端根据位移及攻击目标选择八方向贴图，摄像机/建筑为四方向。若修改协议枚举须先统一版本。房号6位，首位1–9，进程内不复用；可选同一/不同文明，所有权依 Player ID。
- 服务默认127.0.0.1:7777；部署端口由 Student 3 配置；已保存的合法自定义端口保留。

## 2. 公共接口
|用途|唯一实际类型|约定|
|---|---|---|
|阵营、兵种、建筑、资源|shared/model 下 FactionType、UnitType、BuildingType、ResourceType|不重复定义|
|权威坐标|shared/game/GridCell|整数 x/y，左上角世界网格|
|命令/结果|GameCommand、CommandResult|RESUME_BUILD 使用工人及建筑 ID，原进度保留，不重复收费|
|快照|GameSnapshot|不可变集合，内部实体 ID long；网络 JSON 为十进制字符串|
|状态/朝向|GameSnapshot.UnitState、Facing|保留四值 Facing；客户端负责八向外观|
|结算|GameSnapshot.Outcome、EndReason|混合认输/同Tick断线到期 DRAW_MIXED_FORFEIT，服务端权威|
|校验|ConfigLoader、OfficialMatchMetadata|读取实际配置/地图/摘要，不写死替代验证|
|协议|Frames、GameWireAdapter|遵循已有 requestId/eventId 及分片规则|
|设置|SettingsRepository、LocalSettingsStore|Student 1 通过接口接线，不重复创建持久身份|

## 3. 数据生命周期（FR-003、FR-004、FR-066）
%USERPROFILE%\.twinfront\settings.json 仅持久化 playerId、displayName、serverHost、serverPort、masterVolume、soundEnabled、windowMode 七字段。重连 token 仅存内存。首次启动生成合法 UUID；合法文件复用；删除文件或显式 reset() 生成新 UUID。普通偏好重置调 resetPreferences()，保留 UUID。非法值归一化，临时文件替换、损坏文件尽力备份 .corrupt；磁盘故障期间同 Store 对象保留临时身份，不保证跨进程。UI音量和窗口模式实际生效由 Student 1 接线。

大厅房主退出立即释放。终局以单调时钟注册60秒期限；双方明确 LEAVE_ROOM 后立即释放；断线不等于确认离开。单方离开不影响另一人结算，旧房间不得重置已加入新房间的会话。到期释放房间、引擎、待处理命令及重连授权；重复请求不延长期限。终局前30秒重连规则不变。不引入数据库、永久比赛存档。

## 4. 合并边界
本包仅修改设置、测试、文档，并提供本地TCP验证的 RoomService 生命周期接线。RoomService 属 Student 3，须复核后合并；不替换 GameEngine、A*、Shared配置、地图、UI、素材等。Student 1 在 Stage11B 接 resetPreferences()；Student 2 验证战斗/驻守；Student 3/4 联测结算返回大厅、CLOSED与ECS。更新SRS/设计变更记录（八方向、地图2.2），不修改平衡及其他未授权规则。
