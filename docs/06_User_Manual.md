# Lords Of Kings（TwinFront）用户手册 — V1.4

> Student 4 历史用户手册中文译版，仅作设计参考；完整JavaFX、在线比赛及重连尚未在本包交付。实际运行请参阅根目录 README。

> Student 4 原文的中文译版，描述 V1.4 目标功能。未完成的界面、联网及驻守等功能须在团队集成后验证；游戏界面和按钮文字仍使用英文。

## 1. 简介
Lords Of Kings 是一款以1453年奥斯曼与拜占庭冲突为灵感的双人在线即时战略游戏。玩家通过6位数字房间号加入同一房间，各自选择 OTTOMAN 或 BYZANTINE，允许相同或不同阵营，在固定160×160等距地图中对战。一局最多30分钟。

## 2. 系统要求
- 客户端：Windows 10/11；服务端：Windows 或 Linux。
- Java 21；构建需 Maven；客户端能通过 TCP 连接游戏服务器（在线部署使用华为云 ECS）。

## 3. 构建与运行
```powershell
mvn clean install
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
mvn -pl client javafx:run
```

第一条构建工程，第二条启动服务端，第三条在 JavaFX 界面合并后启动客户端。服务端地址及端口在客户端设置中配置（见第13节）。

## 4. 主菜单
Create Room（创建房间）、Join Room（加入房间）、Settings（设置）、Exit（退出）。连接状态始终可见。

## 5. 创建与加入房间
1. 房主点击 Create Room，服务端返回唯一6位数字房间号，首位不得为0。
2. 房主共享房间号，访客输入并点击 Join。
3. 每房间恰好容纳两名玩家；第三名玩家收到 ROOM_FULL；错误、不全为数字或首位为0的房间号被拒绝。

## 6. 阵营选择与准备
- 玩家独立选择 OTTOMAN 或 BYZANTINE，允许选择同一阵营。
- 选择合法阵营后点击 Ready。
- 两名玩家均选定合法阵营且均已准备，房间进入 READY。
- 改变阵营或取消准备使房间返回 WAITING。
- 仅房主在 READY 状态下可开始比赛，开局后阵营锁定。
- 同阵营时通过玩家标识（彩色选中圈／旗标）区分敌我，而非阵营。

## 7. 操作方式
- 左键选择己方单位或建筑；拖动框选己方单位；点击空地取消选择。
- 右键空地移动；右键敌人攻击；选中 Worker 后右键资源节点采集。
- 建造：选择建筑按钮，左键点击合法网格（绿为合法、红为非法）。
- 训练：Keep 仅训练 Worker；Barracks 训练 Swordsman 及拜占庭 Archer；Stable 训练奥斯曼 HorseArcher；SiegeWorkshop 训练 Artillery。
- 统帅：选中统帅后右键己方 Keep 进行驻守；选中 Keep 并使用出城按钮手动退出。
- 镜头：方向键／WASD 平移，Q/E 旋转90度，滚轮缩放0.75—1.50倍。
- ESC 打开本地菜单，不暂停比赛；认输须二次确认；X 停止选中单位的任务。

## 8. 资源与人口
- 资源：Wood 木材、Stone 石材、Food 食物、Gold 黄金、Iron 铁矿。初始数量分别为300、200、300、200、200。
- Worker 在节点相邻格每5秒最多采集10点；节点库存有限。
- 每玩家人口上限200，每单位含统帅占1人口，每座训练建筑队列最多5项。
- HUD 显示人口、预约与剩余时间（30:00—00:00）。

## 9. 单位（SRS V1.4 第7.3节）
| 单位 | 费用 | HP | 攻击 | 射程 | 冷却 | 移速 | 训练时间 | 训练来源 |
|---|---|---:|---:|---:|---|---:|---|---|
| Worker | Food 50 | 60 | — | — | — | 2 | 6秒 | Keep |
| Swordsman | Food 50 | 150 | 20 | 1 | 1秒 | 2 | 8秒 | Barracks |
| Archer（拜占庭） | Wood 30、Food 60 | 90 | 15 | 5 | 1.5秒 | 2 | 10秒 | Barracks |
| HorseArcher（奥斯曼） | Wood 30、Food 65、Gold 20 | 120 | 15 | 5 | 1.5秒 | 3 | 10秒 | Stable |
| Artillery | Wood 100、Iron 60、Gold 40 | 180 | 60 | 8 | 4秒 | 1 | 18秒 | SiegeWorkshop |
| Sultan／Emperor | 免费，不可训练 | 300 | 30 | 1 | 1秒 | 2 | — | 开局生成 |

每玩家唯一统帅，开局免费生成（同阵营亦然），禁止训练或复活；死亡不单独判负。可在己方 Keep 驻守，驻守时不可见且不作战。敌人进入距 Keep 6格警戒范围时出城迎敌。

## 10. 建筑
| 建筑 | 费用 | HP | 占地 | 建造时间 | 备注 |
|---|---|---:|---|---|---|
| Keep | 免费 | 2000 | 3×3 | — | 每方1座、不可重建；毁灭触发胜负；仅训练 Worker |
| Barracks | Wood 150、Stone 100 | 800 | 2×2 | 10秒 | 最多2座 |
| Wall | Wood 20、Stone 10 | 500 | 1×1 | 3秒 | |
| Tower | Wood 100、Stone 100 | 700 | 1×1 | 8秒 | 最多4座；攻击25，射程6，冷却1.5秒 |
| Stable | Wood 100、Stone 60 | 700 | 2×2 | 8秒 | 最多2座；奥斯曼 HorseArcher |
| SiegeWorkshop | Wood 140、Stone 80、Iron 40 | 900 | 2×2 | 12秒 | 最多2座；Artillery |
| Mosque／Church | Wood 80、Stone 80 | 700 | 2×2 | 8秒 | P1；主题建筑，无额外加成 |
| Blacksmith | Wood 60、Stone 40、Iron 20 | 600 | 2×2 | 8秒 | P1；本版本无升级 |
| Marketplace | Wood 80、Stone 40 | 600 | 2×2 | 8秒 | P1；本版本无交易 |
| ResidentialHouse | Wood 40、Stone 20 | 400 | 1×1 | 5秒 | P1；人口上限仍为200 |
| Gate | Wood 40、Stone 20 | 600 | 1×1 | 6秒 | P2 |

## 11. 胜负
- 摧毁对方 Keep 获胜；己方 Keep 被摧毁、认输或断线超时30秒判负。
- 统帅死亡不单独导致失败。
- 平局：同 Tick 双主城毁灭、双认输、双超时、一方认输与另一方30秒断线超时同时发生（DRAW_MIXED_FORFEIT），或达到30分钟／36000 Tick 上限。

## 12. 断线与重连
- 意外断线后保留槽位30秒，比赛继续。使用会话令牌重连；令牌仅存在运行中的客户端内存，不写入磁盘。
- 主动认输按服务端 Tick 的胜负判定规则处理（原文所述立即判负须与同 Tick 平局规则一并理解）。

## 13. 本地设置
首次启动客户端生成 `%USERPROFILE%\.twinfront\settings.json`。

| 字段 | 含义 |
|---|---|
| playerId | 首次生成的 UUID，用于标识玩家，不是密码 |
| displayName | 向对方显示的名称（1—20字符） |
| serverHost、serverPort | 游戏服务器地址及 TCP 端口 |
| masterVolume | 0—100 |
| soundEnabled | true／false |
| windowMode | windowed、fullscreen 或 borderless |

删除文件后会生成含新玩家 ID 的设置文件。损坏文件保留为 settings.json.corrupt 并重建；非法值恢复默认值。

## 14. 配置文件
`shared/src/main/resources/config/game-config.json`（版本1.4）、`maps/default.json`（版本2.1）及 `maps/default.sha256`。

## 15. 常见问题
- 连接失败：检查设置中的 serverHost／serverPort、 防火墙与安全组。
- 找不到房间：核对6位数字房间号，首位不能为0。
- ROOM_FULL：房间已有两名玩家。
- 无法准备：先选择阵营。
- 版本不一致：客户端与服务端必须使用相同配置版本1.4及地图版本2.1。
