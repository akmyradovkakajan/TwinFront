# Stage12A 正式资源清单联调说明（2026-12-29）

- 组长已明确确认团队完成当前资源的来源、使用许可及方向外观审核，并确认菜单插图、原创背景音乐及8项音效的使用许可。记录范围仅为本课程项目及团队同意的提交/分发范围，不代表第三方独立版权鉴定。
- 正式清单 schemaVersion=3，profile=OFFICIAL，128/128张P0核心方向基础图，344/344张游戏PNG、10/10项菜单/音频资源，合计354项。SRS V1.4原88张四方向基线，实际项目已按组长确认的八方向扩展至128张，后续统一更新需求/设计文档。原资源文件、平衡数据、地图、服务器规则不变。
- **Student 3**：协议字段仍为 assetManifestVersion，类型保持字符串，不需要修改协议结构。部署/联调时把 client/src/main/resources/assets/asset-manifest.version 的完整内容作为 SERVER_ASSET_MANIFEST_VERSION。不要再使用 TEST_ONLY、旧 LOK-DEV 或开发模式绕过。旧版本/哈希不一致必须 LOAD_READY success=false；等待取消加载并清空双方 Ready。
- **Student 2**：本次不修改 GameEngine、寻路及战斗规则，继续基于团队最新统一基线开发及测试。
- **Student 4**：Shared、mapVersion、mapHash、balanceVersion 的校验规则保持一致；与Student 3同步最终资源版本，不要重新定义公共协议。
- 发布前执行 python client/tools/generate_asset_manifest.py --official --check、mvn clean install、python client/tools/check_official_package.py；真实客户端严格模式联调，通过后再合并 develop。任何资源内容改变都需要重新审核并重新生成清单版本。
- 当前已有本地无GUI的双客户端真实TCP严格加载成功证据、旧版本拒绝证据；Windows客户端UI实测、最终服务器部署、并发及性能验收另行记录。
