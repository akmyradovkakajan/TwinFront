# Stage09C — FR-080 联调通知（Student 3 / Student 4）
客户端已实现基于实际 PNG 字节的 SHA-256 素材清单校验，不再接受 TEST_ONLY。
当前仅为 DEVELOPMENT 清单：P0 四向基础图 40/88，尚缺 12 种核心建筑的 48 张四向图；素材来源及授权仍需团队人工确认。不能据此宣布 AC-29 正式验收通过。

Student 3：保持既定 HELLO/WELCOME、GAME_LOADING、LOAD_READY、GAME_STARTED 六个元数据字段及 success 语义。客户端只会在地图、平衡版本与清单全部通过后发送 success=true；失败时发送 false，保持现有取消加载、WAITING、双方 Ready 清零逻辑及 30 秒加载窗口。当前本地服务器通过 SERVER_ASSET_MANIFEST_VERSION 读取 client/src/main/resources/assets/asset-manifest.version 的实际值。正式部署必须明确配置一致的 LOK-ASSET-... 版本，不使用 TEST_ONLY、不把 DEVELOPMENT 作为正式通过。客户端未授权/未验证不得开局。最终双房间验收时记录实际结果。
Student 4：继续维护现有 maps/default.json、default.sha256、config/game-config.json 与共享摘要规则；Stage09C 不改变共享数据模型、地图或平衡值。更新时通知全体成员重新构建并同步版本。
Student 1：补齐真正的四向建筑素材、人工核验来源/作者/许可/脚点，再生成 --official 清单并实际验收。美术与运动方向是不同概念；保持四向摄影视角，八向寻路由 Student 2 处理。不伪造版权确认或测试结果。
