# Changelog

## 未发布

### 修复

1. 全物品创造元件此前只列出物品，现补上本模组与 eco 两个命名空间下的流体，可从创造矩阵无限取出；流体的 source/flowing 两个注册项归一到 source，避免同一种流体列两次。元件声明的 key 类型改为从实际清单推导。1.21.1 的音乐 key 依赖 data_energistics，本线没有该机制，不列入。
2. 常见材料配方输入改用标签：绿晶晶格、计算处理器与各外壳等 16 份配方不再写死 `ae2:certus_quartz_crystal` / `ae2:certus_quartz_dust` / `minecraft:glowstone_dust` / `minecraft:redstone` / `minecraft:iron_ingot` / `ae2:fluix_dust` / `ae2:ender_dust`，改走 `c:` 标签（`#forge:` 基底 + `required:false` 的 `gtceu:` 桥接，沿用 `c:ingots/aluminum.json` 的口径）。装了 GregTech CEu 时其自产赛特斯石英、荧石粉、红石粉、铁锭可直接用于这些配方；没装 GTCEu 时标签仍解析到 AE2 / 原版物品。
3. 从 1.21.1 线移植格力特水晶建筑族：六大族（原块 / 切制 / 竖棱柱 / 砖 / 凿刻 / 光滑）各配台阶、楼梯、墙，连同原有 `grette_crystal_block` 共 24 个方块全部进创造栏；49 条切石 / 合成 / 熔炼配方、9 张作者亲绘蓝色板贴图、掉落表、双语名称与镐/石镐标签一并到位。模型全部用原版模板、不依赖 AE2 石英贴图；墙类默认 `up=false`，避免放置时闪柱。
4. 跟随 1.21.1 的 L1 能源元件与配方口径：新增独立的 `l1_energy_cell`（100,000 AE，复用 AE2 的 `EnergyCellBlock`），子系统能量仓容量提到 200,000 AE 且配方改为 `DED/BRB/DED` 消耗一个独立能源元件；并行合成单元与计算并行核心配方互换，三种通讯接口配方补入 L1 供能接口。本线无 `charged_green_crystal_matrix`，供能接口装配室配方仍用超导处理器。
5. 从 1.21.1 线移植 ECOP 合成 CPU 方块：`simplify_crafting_unit`（ECOP并行合成单元，16 并行线程）与 `simplify_crafting_storage_4m`（4M ECOP合成存储器，4M 字节 + 16 并行线程），两者都以 AE2 的 `CraftingBlockEntity` 作为 CPU 成员；对着已放置的单元使用 `simplify_storage_component_4m` 就地升级，空手潜行右键拆回组件。CT1 并行核心配方的 A 格同步改用 ECOP 并行合成单元，中英指南补齐两方块与配方。
6. 补齐 1.21.1 的零碎数据：两条隐藏成就（`ec9_assembler` 获得 L1-EC9 处理器装配室、`eco_delight` 食用格力特冰淇淋）与中英文案；14 张 `c:` 标签别名（矿石 / 格力特宝石与粉 / 生长族，方块与物品双侧）；`end_cryotheum_ore.png` 与 `grette_crystal.png` 更新到 1.21.1 最终版。
7. 同步 1.21.1 12-29 的格力特建筑族定稿：补 `#minecraft:walls` / `#minecraft:stairs` / `#minecraft:slabs` 三个原版方块标签（此前缺 `walls` 导致相邻墙连接状态不联动）；当时六族新增 6 张相位对齐 `_tiled` 贴图与 48 个楼梯/墙模型连续纹理引用，12-30 已由第 21 条改回 AE2 直绑口径。
8. 修好 ECOP 合成单元成型后的黑色底板：AE2 15.4.10 把自家 crafting unit 注册进 `InitRenderTypes.CUTOUT_BLOCKS`，我们两个自定义单元默认落在 `solid` 层，`simplify_crafting_storage_4m_light.png` 的透明像素（424/512）被当成不透明黑色盖住底板；现显式给两个方块注册 `RenderType.cutout()`。
9. 同步格力特母岩/芽/粉 8 张贴图的 1.21.1 蓝色板定稿（此前母岩四档仍是旧青绿版），并跟进 1.21.1 的两批配方修改：小宗三族矩阵与外壳改无序、工人核心与 EC9 装配室配方口径、压印器母岩粉彩蛋配方，以及 10 条格力特兼容配方（Mek 粉碎、AE2 晶能粉碎与世界交互、两条 AAE 反应仓、ae2lt 催化器、ae2cs 谐振聚合，均带 `forge:conditional` 门控；本线 `transform` 改用清水冷浴、`resonating_aggregator_factory` 用末地凛冰矿替代本线缺失的天外矿）。两条 AAE 反应仓按 1.20.1 的 `output` CompoundTag（`"#c": "ae2:i"`）+ `fluid` / `input_items` IngredientStack codec 重写，不再照抄 1.21.1 的 `input_fluid`/`output`（那会 NPE 崩 RecipeManager）。
10. 处理器装配室九宫格改为真实输入槽：放入材料即反查配方自动开工，无需 AE2 样板；每格扣一留一、AE2 供应器推料路径保留，产物默认直接回 AE2 网络（网络收不下时才尝试相邻容器与输出槽，网络恢复后自动排空残留），九宫格数据随 AE2 内部库存 NBT 持久化，重载后自动续跑。删除只读预览槽 `DisplayOnlyGridSlot`，手动模式与 AE2 样板路径以 `getCurrentPattern()` 互斥。
11. 补齐 5 条缺失的装配室配方：三只玩偶（kouooki / reliqwq / yang120）、雪球转细雪流体、以及 ae2lt 门控的过载处理器；同步补 `c:silicon` 标签（`#forge:silicon`）。过载处理器红石输入改用本线 `c:dusts/redstone` 标签。
12. 处理器装配室改为独立方块实体，不再继承 AE2 分子装配室：AE2 15.4.10 的 `gridInv` 每格上限为 1，导致九宫格只能放一个；现自持 9 格满栈（每格 64）输入网格、1 格输出与 5/6 格升级，按 1.21.1 口径一次按最少堆叠批量消耗并产出对应份数，产物优先回 AE2 网络，并补产物预览与启动/阻塞日志。
13. 全量对照 1.21.1 补齐仍可落地的配方与修复：`ae2_cable_interface_to_l1_powered_card` / `_superconductive_card`、`grette_crystal_block` 与 `grette_crystal_from_block`；`l1_energy_cell.json` 的 blockstate 属性从 `level=` 改为 AE2 1.20.1 实际的 `fullness=`（此前五档分档面全部加载失败）；`simplify_source_storage_cell_1m` / `_4m` 的拆解产物改回 `simplify_storage_component_1m` / `_4m`（与合成配方一致，避免免费产出 AE2 组件）；删除 `fumo_doll_kouooki` / `fumo_doll_reliqwq` 两条与 `processor_assembler_*_doll` 完全重复的配方。1.21.1 的三张生长细胞拆解表按本线设计仍不导入，依赖未移植机器/配方的 5 条同样跳过。
14. 指南改为与 1.21.1 共用一份正文源：新增 `tools/sync_guide.py` 与 `tools/guide_local_ids.json`，从 1.21.1 的 `ae2guide/` 按本线注册内容选择性生成（命名空间与五只物品细胞别名改写；整页剔除无线通讯核心，剔除 ME 箱子、集成工作站升级卡、充能绿晶晶格三节及所有未注册 id 的行；场景经完整 NBT 编解码重写命名空间并校验 palette）。本线独有的 9 页删除，其 98 个注册 id 合入 `index.md` 的 `item_ids`，171/171 个注册 id 仍可在书里点开；现为双语各 8 页 + 4 颗场景，同步幂等。
15. 收尾 12 条纯数据配方口径与 1.21.1 对齐：猪咪细胞与拆解改 `cell_component_1k`、外壳补熟猪排中心格；装配室雪球产量 4→16；合成样板总线改用 `simplify_pattern_provider`；奇点/天外尘细胞改 16m 组件（天外尘另补湮灭平面）；充能计算核心改 1× L4 计算系统 + 1× 超导接口；三张迁移驱动补计算单元；杨120 玩偶 CPU 改为 IWS 配方；删除 `fumo_doll_yang120.json` 这张与 `processor_assembler_yang120_doll.json` 同产物的旧版重复配方。守卫新增正向校验，控制组精确红并还原。
16. 移植三族内容：① **工作站卡** `processor_assembly_workstation_card` 接入 eco 20.5.11 两扇工作站门（64 份一批量、1 AE/份），大型集成工作站可直接跑本线装配室配方；② **EC1 / 盈能 ME 箱**两只单元件存储方块（200k / 20M AE 缓冲，接受 AE2 磁盘与 eco 矩阵，顶面开终端、侧面开槽位）及模型贴图、配方与掉落表；③ **陨石/彗星生态**：末地漂浮凛冰陨石结构（含冰彗尾与核心室）、陨石核心与极寒场（玩家冻伤、附近水结冰、成就「寒星掠影」）、以及陨石核心解离器（FE + AE 双供能、双浴槽、12 产出槽，1.20.1 原生 AE2 面板替代 1.21.1 的 LDLib2 界面）。指南同步改为展示 ME 箱子章节，176/176 注册 id 可点开；守卫新增三族正向校验。
17. 补齐集成工作站升级卡的视觉与指南章节：迁入 1.21.1 的 L1 绿色 colormap（10×1，7 档）与 7 个成型主机模型（`controller_off/on` 等，发光面按本线口径全部 `shade:false` + `forge_data.ambient_occlusion:false`）；`assets/minecraft/atlases/blocks.json` 保留 eco 原有 7 条 palette 并追加 `neoecoprototype1201:l1`，直接复用 eco 20.5.11 已注册的 `neoecoae:workstation_palette` 图源，无需自定义 `SpriteSourceType` 或 mixin；模块注册补 `IDLE_MODEL` / `WORKING_MODEL`，新增指南专用 `workstation_preview` 方块，恢复指南的「L1装配室集成工作站升级卡」章节，176/176 注册 id 可点开；守卫补齐图集、模型、预览方块与模块接线校验。
18. 修好 ME 箱界面点不开与问号按钮缺失：`energized_me_chest.json` 与 `meteorite_dissociator.json` 补上 `AEBaseScreen` 强制要求的 `widgets.verticalToolbar`（此前 Forge 吞掉 `IllegalStateException`，表现为点击无反应）；`EnergizedMEChestBlockEntity` 实现 `IMEChest` 并缓存 `SupplierStorage`（`MEStorageMenu.tick()` 按引用比较 `getInventory()`，每次新建会在第一 tick 关窗），空箱点顶面回退打开单槽插卡菜单；ME 箱与解离器屏幕删掉 `getHelpTopic() = null` 覆写，恢复 GuideME 问号按钮；守卫新增 `check_screen_styles()` 钉住 `verticalToolbar`。
19. 修好处理器装配室的进度条、加速卡间隔与手动装料闪烁：`ProcessorAssemblerMenu.craftProgress` 改用 `@GuiSync(2)` 同步到客户端，进度条不再恒为 0；`commonSetup` 按 1.21.1 口径为 L1 装配室补注册 5 张加速卡 + 5 张能量卡、为 EC9 补 5 张能量卡（此前 L1 完全没有加速卡额度，插不进卡、加工间隔也不变）；补上 1.21.1 同款 `SimplifyAssemblerTESR` 并以流同步 `animationSpeed` / `animationDisplay` / `powered`，让加速卡曲线同时驱动世界内加工动画、粒子与供电指示灯；把装配室方块从继承 AE2 `MolecularAssemblerBlock` 改为独立 `AEBaseEntityBlock<SimplifyStonecuttingAssemblerBlockEntity>`（原父类 `updateBlockStateFromBlockEntity` 强转 BE，任何 `markForUpdate()` 都会崩服务端）；删除 BE 的 `getUpdateTag()` 覆写并给 `loadTag()` 加键守卫——AE2 `AEBaseBlockEntity.load()` 只在 `#upd` 独占整包时走流同步快路径，额外塞入 `manualDisplay` 会迫使客户端走完整 `loadTag()` 清空九宫格，造成手动放料时物品一闪即失再被槽位同步补回；守卫新增 `check_assembler_progress_and_speed()`。另修指南同步脚本：工作站章节的 3D 预览由双语各 12 行内联 `<Block id="...:workstation_preview">` 构成，此前因该方块无物品、不在 `OURS` 中而被过滤成空场景；现按 `BLOCK_ONLY_IDS` 放行 `<Block>` 标签（仍不进 `item_ids`），守卫钉住 12 行。
20. 跟随 1.21.1 的 `c2f35c4b2` 暂隐格力特建筑族的五个装饰变体：新增 `ModRegistration.GRETTE_FULL_BUILDING_FAMILY = false` 开关，切制/棱柱/砖/雕纹/光滑共 20 个方块退出注册、创造栏、工具与原版形状标签并移除 43 条配方，只保留水晶块族（4 方块 + 8 配方）；lang、模型、贴图、掉落表仍留盘上供恢复，并同步 1.21.1 换底后的 6 张加工面贴图。`check_grette()`、工具标签守卫与 `sync_guide.py` 同步按暂隐状态校验（156/156 注册 id 认领，控制组加回一条 `walls` 成员精确红 1 句）。
21. 跟进 1.21.1 `f27caaf10` 修好格力特楼梯「面贴上下顺序不对」：删掉 12-29 试做的 6 张相位平移 `_tiled` 贴图与 2 张闲置雕纹顶底图，53 个模型改回 AE2 逐面直绑主块贴图（雕纹楼梯/墙/台阶用静态回纹、柱楼梯顶底用 `grette_pillar_top`、雕纹整块端面绑脉动回纹），并同步 1.21.1 定稿的 `grette_crystal_block` / `grette_crystal_bricks` / `grette_pillar_side` 三张图；此前 `_tiled` 把「中心亮晶+四周暗框」的定心构图切开，楼梯踏面被切出假的白色 L 形角。守卫改钉 48 个直绑模型与雕纹回纹绑定，并禁 `_tiled` 残留（控制组改回 `_tiled` 精确红 5 句，还原全绿）。
22. 恢复 L1 处理器装配室与 eco 大集成工作站卡的 AE2 压印器推导配方：按 1.21.1 在标签绑定后把推导配方以稳定 id `neoecoprototype1201:derived/inscriber/...` 注入 `RecipeManager`（此前只临时供 EC9 查表与 JEI/EMI，L1 工作站卡看不到）；推导规则同步补齐单产出 1 与歧义来源排除、禁用产物过滤。1.20.1 的首次 `TagsUpdatedEvent` 发生在 `WorldLoader.load`（`ServerLifecycleHooks.getCurrentServer()` 为 null 且 server config 未加载），故用 `AddReloadListenerEvent.getServerResources()` 捕获 manager、`ServerAboutToStartEvent` 做首次注入，之后的 `/reload` 走 `TagsUpdatedEvent`；JEI/EMI 去掉重复的手动 `derived()` 追加。无头服务端实测注入 10 条推导配方、0 异常，守卫新增 `check_derived_processor_recipes()`（控制组去掉监听器注册精确红 1 句）。
23. 奇点矩阵 tooltip 与 1.21.1 对齐：此前只显示「自产库存」一行，现补齐效率（Rate）、尚未计数提示、累计产出、累计时长、按住 Shift 显示精确刻数（及未按住时的提示）共 8 行，双语文案逐字对齐；`formatTicks` 的 s/m/h/d 与 `batchesProduced` 的饱和算术同 1.21.1，Shift 侦测按 dist 守卫避免专用服解析 Screen。守卫新增 `check_singularity_tooltip()`（控制组删 1 条语言键精确红 1 句）。
24. 补齐 1.21.1 的 `SimplifyTooltipHandler`（此前本线只有 `.desc` 语言键、没有显示它们的处理器，升格驱动的紫色一行因此一直缺失）：新增 `ItemTooltipEvent` 处理器，按注册表路径为 17 件物品追加描述行——闪速升格迁移驱动用与物品名同色（`NAME_THEME_TIER_L9`）的紫色、杨120 CPU 与并行合成单元用蓝色、扩容卡按 `[Group]` 黄头灰体拆行、其余灰色，多行按 `TooltipLines.split` 一行一组件；双语补齐 13 条缺失描述与 `not_implemented` 文案，本线扩容卡沿用原有长版说明。守卫新增 `check_tooltip_handler()`（控制组去掉监听器注册精确红 1 句）。
25. 补齐 1.21.1 的 tooltip 排版样式：新增 `TooltipTypography`（按中英文键位与 `[G]` 形式切分提示文本）与 `TooltipFontStyle`（默认字体片段统一到 `minecraft:uniform`，键位段染黄，保留原有颜色/粗体与显式图标字体），在 `EventPriority.LOWEST` 的 `ItemTooltipEvent` 中归一所有提示行；1.20.1 原生具备 `minecraft:uniform` 字体与 `Component.visit` / `Style.withFont`，仅资源定位构造方式与 1.21 不同。守卫扩展 `check_tooltip_handler()` 钉住字体pass与键位切分。（**已被第 31 条撤除**：1.21.1 于 2026-12-31 按 issue #24 整体删掉该实验，本线跟随。）
26. 结构扩容卡的 tooltip 从旧的一整段长文改成 1.21.1 的分行短句 + `[Group]` 黄色分组标题（处理器里早已有按行形上色的分支，但旧文案用的是全角 `【】`，从未触发）；守卫钉住无 `§`、≥12 行与 `[Group]` 标题（控制组还原旧长文精确红 1 句）。
27. 升格驱动改为 1.21.1 同款 **40 tick 跨 tick 逐格替换迁移**：新增 `items/MigrationManager.java`，用 eco 20.5.11 已自带的 `ECOMultiblockReplacement.begin`/`Session.replace`/`close`  reservation 与 eco 自身的 `isMultiblockReplacementInProgress()` 守卫冻结主机状态、formed 与线缆外观，无需写迁移冻结 Mixin；session 存在 `SavedData` 之外以跨 reload 续跑，区块强制 ticket 保住 footprint，计算晶阵档位随波前逐格匹配，粒子按档位着色（1.20.1 用原版 `DustParticleOptions`）。同步移植 `Owed`/`BackupDriveItem.wearTier` 备份驱动经济：成功点击消耗卡并留下一只备份驱动，倒空后返还空迁移驱动 shell；扩容卡与升格驱动的提示文案、完成消息（`[eco研究系统] 升格协议执行完毕……`）与扩容卡 tooltip 全部对齐 1.21.1。`Prototype1201` 挂 `ServerTickEvent` / `LevelEvent.Unload` / `ServerStoppingEvent`；守卫新增 `check_cross_tick_migration()`（控制组去掉 `MigrationManager.start` 精确红 1 句）。
28. 补齐 1.21.1 的「主机有合成任务时禁止升级」保护：`SimplifyStructureExpansionCardItem.hasCraftingWork(Host)` 读合成集群的实时 `getRunningBatchCount()`（无集群时回退 `getLocalRunningThreadCount()`）与计算集群的 `getActiveCPUCount()`，在 `grow()` 动任何方块之前拒绝扩建与升档，双语文案逐字对齐「当前主机存在任务，无法升级」；扩容卡与升格驱动共用 `useOn` 入口，两者同时受保护。守卫 `check_cross_tick_migration()` 扩展钉住该方法与双语提示（控制组改掉提示 key 精确红 1 句）。
29. 修复陨石解离器菜单打开器漏调 `setLocator(locator)` / `setReturnedFromSubScreen(linked)`：AE2 的优先级子菜单等 `SwitchGuisPacket` 会读服务端菜单的 locator，缺了会静默失效；`tools/check_menu_openers.py` 全量扫描抓到并验证修复。
30. 补齐 `carriedContent` / `tryReturnContent` 相对 1.21.1 缺少的 `ECOFluidInputHatchBlockEntity` 升级槽救援分支；`MigrationManager` 与 `swapInPlace` 的内容搬运顺序保持与 1.21.1 逐行同构（点击同 tick 预读 `contents`，波次内逐格 `removeContents` / `restoreContents`）。守卫同步钉住这两处与流体舱分支。
31. 按 1.21.1 的 issue #24 定案**整体撤除 tooltip 字体统一**：删除 `TooltipFontStyle` / `TooltipTypography`（排版类，12-30 晚照 1.21.1 旧版移植），`onItemTooltipFont` 改为空壳并保留 LOWEST 注册位作守卫锚点；守卫改为防复活断言（tooltip 包内任何类不得出现 `withFont(` / `minecraft:uniform` / 排版类引用，钩子体不得 `tooltip.set(`），镜像上游 `TooltipFontRemovalTest`。
32. 同步 1.21.1 的 `891e04de4`：盈能 ME 箱 `energized_me_chest_base.json` 的 `body_east` 西面从带镂空的 `#details` 改绑实色 `#4`（`drive_inside`）——镂空内壁 + 被地板剔掉的 `cullface: down` 底面会透过前左竖槽底端看到脚下地板；守卫钉住该面不得回退。
33. 补移植**末地寒冰矿生成**（1.21.1 的 `f27caaf10` + `1f96f3d3d`，此前整块未移植）：`configured_feature`（1.20.1 用标准 `minecraft:ore`，非 1.21.1 自注册的 `configurable_ore` 类型）+ `placed_feature`（修正后的 count 10、梯形 10..70）+ Forge 版 `biome_modifier`（`forge:add_features`，末地五生物群系、`underground_ores` 层）；`forge:end_stones` tag 照 eco 20.5.11 自家铝矿同款引用。无头服务端加载无 worldgen 报错。
34. 指南同步 1.21.1 的母岩资源页与自产矩阵产出页（18 页/9 语言对）；`guide_local_ids.json` 移除已由上游新页认领的 7 个 id，守卫复绿。猪咪细胞描述补上 1.21.1 新加的「可以放入 ME 驱动器」首行。
35. 移植 1.21.1 的**铝制盔甲**（`d9f1c450d`）：`items/AluminumArmor.java` 两套数值与 1.21.1 逐字一致（铝 2/6/5/2、倍率 15；铝合金 3/7/6/3、倍率 30，附魔值 14、铁装备音、各自锭 tag 作修理材料）；1.20.1 无盔甲材质注册表，材质为匿名 `ArmorMaterial` 接口实现，`getName()` 带全 id 让 Forge 默认 `getArmorTexture` 精确解析到本线 `textures/models/armor/<prefix>_layer_<1|2>.png`，`BODY` 槽不存在、耐久由构造器按材质填。8 件物品 + 创造栏、8 配方（shaped 用 `c:ingots/aluminum`，升级走 eco 的 `aluminum_alloy_upgrade_smithing_template` 锻造）、4 个 `minecraft:tags/items/*_armor`、`c:ingots/aluminum_alloy` 桥接 tag、12 张贴图与 8 个模型、双语译名。新增守卫 `check_aluminum_armor()`（控制组改 tag 成员精确红 1 句）。issue #23 的频道核心修复属无线频道模块族，本线未移植该族、无对应物。
36. 移植 1.21.1 的**凛冰溶液矩阵**（`f27caaf10`）：`eco_infinite_cryotheum_solution_cell`（ECO 无限凛冰溶液矩阵）走本线已有的 `EcoSupplyCellItem`，锁定 `neoecoae:cryotheum_solution`、惰性查流体注册表；大集成配方 3×陨石核心 + 256×天外寒冰 + 无限盘 + 16×无限元件 + 1024×格力特水晶块 + 一整舱 1024000 mB（`itemOutput.id`→`item` 按本线解码器适配），能耗 16384000；驱动芯片模型照 1.21.1 的共面修复几何（`level` 面前移 0.01、无 `level` 贴图键），客户端 `ECOCellModels` 注册进烘焙清单；创造栏直供。
37. 接入 1.21.1 的**闪电天枢编码上传映射**（`668ebc3c6`）：`@Pseudo` mixin 拦 ae2lt 的 `isCraftingUploadGroupId`，放行本线的 `simplify_crafting_system` 与 `processor_assembly_workstation_card`、不放行模块 id；dev 无 ae2lt 时 mixin 静默跳过，零成本。
38. 移植 1.21.1 的**猪咪联动家族**（`68404c7c5`）：猪咪矩阵（`PigmeeStorageCellItem`）通过 `INativeMEStorageRestrictedItem` 豁免成为唯一可入 AE2 原生驱动器的 L1 细胞，拆卸时 `ECOStorageCellItem.disassembleDrive` mixin 播放猪叫；新增便携矩阵（AE2 1K 便携物品细胞同形，金胡萝卜副手充能 2.5k AE 不限次数，潜行右键开 GUI），靠 `IBasicECOCellItem` mixin + eco 细胞引擎三 accessor 桥接 mixin 可入 eco 驱动器；新增猪咪处理器装配室（`Family.PIGMEE`：单并行、固定 600 tick、无升级列、粉色 GUI），JEI/EMI 挂 L1 类目。`forge:conditional` 包住两条猪咪工艺配方（1.20.1 的 `forge:conditions` 顶层键会被忽略——无头服务端实测门控生效：`Skipping loading recipe … serializer returned null`）；物品始终注册（Forge 注册表拒 null），创造栏与 JEI/EMI 按 `pigmeeCompatLoaded()` 门控。守卫新增 `check_pigmee_crossover()`（控制组改坏 mixin 清单精确红 1 句）。参考模组已放入猪咪工艺 1.20.1（`pigmee-craft-1.2.3-alpha.1`）。

## 1.1.4 (2026-12-14)

本版重点：跟上 eco 20.5.11 的包调整、修好生产环境的图标与 mixin，并给 EMI 用户补上此前只有 JEI 才有的配方页。

### 升级前必读

1. 需要 Neo ECO AE Extension **20.5.11 或更新**。20.5.10 不再满足依赖下限：新版把几个公开类换了包，旧 jar 与本版不兼容。

### 新增

1. EMI 集成插件：`@EmiEntrypoint` + `implements EmiPlugin`，与现有 JEI 插件同形状，只在装了 EMI 的世界里被扫描发现；没有 EMI 时不影响启动，插件类不进 `mods.toml`、不进发布 jar。
2. EMI 里可查看 L1 与 L1-EC9 处理器装配室的配方（含按配置从 AE2 刻印机派生的那些）、两台机器作为工作台，以及编码提示。
3. 三只 L1 多方块（存储 / 计算 / 装配）挂进 eco 自己的 `MULTIBLOCK` EMI 类别，主机方块作为工作台——与 JEI 插件同样的 hand-over，不改 `NEMultiBlocks.DEFINITIONS`。

### 修复

1. eco 20.5.11 把 `ExactAmountSource` / `ExactAmount` 移到 `grid.crafting.*`、`MultiBlockInfoWrapper` 移到 `integration.common.xei.*`，本线同步改包。此前在 20.5.11 上无限混凝土矩阵渲染时抛 `NoClassDefFoundError`，图标画不出来。
2. `ECODriveBlockEntity.getCellState()` 改为 `getDriveIndicator()`，驱动器状态灯跟着换。
3. AdvancedAE / ExtendedAE 升级卡 mixin 在开发环境叫 `useOn`、生产 jar 里叫 `m_6225_`；本线现在两个名字都注册，此前生产环境两只 mixin 都注入失败。
4. 指南页图标不再指向需要可选模组的物品：MEGA Cells / AppliedFlux 缺席时也能正常显示。
5. 全物品创造矩阵不再显示自定义的灰色描述行；元件的内容列表（存了什么）保留。

### 验证

1. 数据守卫与 `compileJava` 通过；守卫新增基线、包路径、mixin 双方法名与 EMI 接线检查。
2. 无头服务端在 eco 20.5.11 上到达 `Done`，没有本模组命名空间的配方解析错误或注入失败。
3. 开发环境客户端确认 EMI 已发现并初始化 `neoecoprototype1201` 插件；升级卡实际效果与 EMI 配方页的显示仍需客户端眼验。
4. 玩家提供的 20.5.11 jar 与 Modrinth 发布件逐字节一致，sha1 `fe71cb9967a9868b97c1567ddf1164a120f26c4d`。

---

发布包 `neoecoprototype1201-1.1.4.jar`（1082519 B）的 SHA-256：
`80d5b183f1bfe7fc998d4ca7f93bd37855b4c4989ced4388bce71b510eacbc81`

## 1.1.3 (2026-12-04)

本版重点：修正成品矩阵的类型容量口径，并让 AdvancedAE / ExtendedAE 的升级卡认出 L1 样板供应器。

### 修复

1. 成品物品、流体、猪咪与魔源矩阵此前每类型按容量的 1/256 计费，256 类型填满时整只盘没有剩余空间；现改为 1/(5×256)，与 1.21.1 同口径，满类型只占 20% 容量。
2. 化学品矩阵维持 25 类型、约 10% 容量的口径，与 1.21.1 的化学品档一致；脚本注册的矩阵本来就是 20% 口径，未改动。
3. AdvancedAE 与 ExtendedAE 的样板供应器升级卡现在能作用于 L1 样板供应器方块与线缆部件；此前升级工具按具体类查表，认不出我们的子类。

### 验证

1. 数据守卫与 `compileJava` 通过；守卫新钉住类型成本与两只 mixin 的形状。
2. 无头服务端完成数据加载并到达 `Done (2.902s)`，没有本模组命名空间的配方解析错误；日志中的上游可选组合错误与本版无关。
3. 回读发布 jar，确认版本 1.1.3、eco 依赖下限 `[20.5.10,)` 与 `MixinConfigs` 均已打包。

---

发布包 `neoecoprototype1201-1.1.3.jar`（1076818 B）的 SHA-256：
`a87a0aa16c2f0e5d35cce3424a63b8c62fe076147a87da2e54e6f08fedf8abc9`

## 1.1.2 (2026-11-25)

本版重点：统一铝锭材料的通用标签兼容，并修正中英文 GuideME 中与实际实现不符的说明。

### 变更

1. 绿色铝制外壳、物品存储矩阵外壳和结构扩容卡改用 `c:ingots/aluminum`，不再直接要求 eco 的铝锭物品。
2. 新增通用铝锭标签桥接：包含 `forge:ingots/aluminum`，并以可选条目兼容 GregTech CEu 的 `gtceu:aluminium_ingot`；未安装 GregTech 不影响标签加载。
3. 同步修正 GuideME：奇点单元的批量产量、计时起点与插入限制；迁移驱动的配方获取方式；小宗矩阵扩容后 1M 元件的保留规则；简介中的计算子系统与接口用途说明。

### 验证

1. 完整数据守卫与生产构建通过；指南 145 个注册 id 均被恰好认领一次，数据引用与可选集成隔离检查通过。
2. 回读发布 jar，确认版本 1.1.2、eco 依赖下限 `[20.5.10,)`、MixinConfigs 以及本次标签和配方资源均已打包。
3. 无头服务端完成数据加载并到达 `Done`；没有本模组命名空间的配方解析错误或数据包处理异常。日志中的上游可选组合错误与本版改动无关。

---

发布包 `neoecoprototype1201-1.1.2.jar`（1068776 B）的 SHA-256：
`1babf1f49825ffcd87c4635539f4558707e5f53bf0156211fd2e717d549bc175`

## 1.1.1 (2026-11-25)

本版重点：修复未安装 AE2 OmniCells 时客户端在初始化阶段崩溃的问题。

### 修复

1. 客户端模型与染色接线、创造栏不再直接引用 OMNI / 魔源可选集成类，改由公共列表接收 eco 在对应模组存在时登记的物品。
2. 未安装 OmniCells 或 Ars Energistique 时，可选集成类保持未实例化，不再提前解析其物品父类链。
3. 数据守卫新增可选集成隔离检查；公共代码重新直接引用集成入口类时会立即失败。
4. 构建任务显式记录 `mod_version` 输入，避免升版后 `processResources` 误判最新、发布 jar 内仍留下旧版本号。

### 验证

1. 生产构建与完整数据守卫通过，隔离检查扫描 135 个 Java 文件。
2. 控制组分别插入 OMNI / 魔源直接 import，两条规则均按预期报红，随后按原始字节还原。
3. 开发客户端在 runtime classpath 完全移除 OmniCells 后冷启成功，进入世界并正常退出；`AEUniversalCellItem`、`NoClassDefFoundError`、`ModLoadingException` 均未出现。

---

发布包 `neoecoprototype1201-1.1.1.jar`（1069405 B）的 SHA-256：
`db53d2dffb87f80077e8793647daa3c7e5a4d9c3d3077b4adfad1cb6881d6939`

## 1.1.0 (2026-11-24)

本版重点：在 1.0.0 的三套 L1 子系统之上补齐 EC9 批量装配、结构扩容与升格工具、OMNI / 小宗 / 自产矩阵、盈能接口身份层、KubeJS 自定义矩阵和服务端配置。编译与运行基线同时抬到 eco 20.5.10。

### ⚠️ 升级前必读

1. 需要 Applied Energistics 2 **15.4.10 或更新**、Neo ECO AE Extension **20.5.10 或更新**、Forge **47.4.10 以上**、Java 17。eco 的版本下限就是本版的编译基线；不要沿用 1.0.0 的 20.5.3。
2. **跟 1.21.1 那条线不通用**。两边模组 id、方块与物品都是两套东西，jar 不要放进同一个包，存档也别跨版本搬。
3. 新增服务端配置：`<世界目录>/serverconfig/neoecoprototype1201-server.toml`。可调三种自产单元的间隔与每批产量、EC9 每周期最大份数，以及升格驱动是否返还换下的方块。所有改动均请在修改后重启服务端；`/reload` 不会重载 Forge SERVER 配置。
4. **升格驱动默认不再返还换下的方块**，与旧版提示不同。机器内的存储矩阵与样板无论开关都会保留，接口信息会清空；需要旧行为就把 `migration_drive.refund_replaced_blocks` 设为 `true`。
5. 可选内容按模组门控：小宗矩阵需要 **MEGA Cells**；OMNI 三族需要 **AE2 OmniCells 1.1.6 或更新**；魔源需要 **Ars Energistique + Ars Nouveau**；化学矩阵需要 **Applied Mekanistics + Mekanism 10.4**；FE 矩阵需要 **Applied Flux + Glodium**。缺哪一件只缺对应家族，不影响其余内容。
6. KubeJS 集成面向 **2001.6.x / Forge 1.20.1**。脚本创建的矩阵继续使用脚本里写死的产量与间隔，不读取本模组那三组自产单元配置。
7. 仍未移植：工作站卡、主机面板动作层、大宗标记与 eco 快速派发。未完成的格力特水晶仍注册但隐藏于创造栏；天外寒冰冰淇淋与三种寒冰矿已注册，矿石目前故意不生成。
8. **不要用 1.21.1 的资源包覆盖这里的模型**：存储主控成型底板的两只孪生模型里四个面带本条线专属的满光覆写，直接盖回去会让成型主机的顶面变黑。

### 新增

1. **L1-EC9 处理器装配室**：基础 L1 仍只执行一份普通 1x 样板；EC9 支持 1–192 份批量、六格加速卡槽、最快 1 tick 一周期的批量生产。可从 AE2 压印器配方推导处理器配方，每周期只向正面弹出一组产出，其余直接送入 AE 网络，并拒收超量翻倍样板。
2. **超导处理器装配**：水晶晶格、盈能超导锭与硅现在可在 L1 和 EC9 中合成计算处理器、逻辑处理器与硅晶片；供能接口与超导接口补齐对应升级路径。
3. **结构扩容卡家族**：结构扩容卡、备份驱动与十二张工单全部注册，可把已成型机器沿边加长或就地升档。备份驱动保存换下的零件，矩阵与样板在升格时保留。
4. **小宗存储矩阵**：物品与流体两族，基础 3 种类型、可用扩容卡升到 10 种；继续复用 eco 的标准存储引擎与 AE2 的标记配置，不再触碰会崩溃的大宗存储实现。
5. **OMNI 与魔源矩阵**：全能、量子、复合全能三族 OMNI 矩阵，以及奇点、陨石粉、魔源三种自产单元和五档魔源存储矩阵。三组自产单元现在都有独立的服务端间隔与产量配置。
6. **KubeJS 自定义矩阵**：支持有限矩阵、无限矩阵、自产矩阵与 eco 无限供给单元；物品、流体、化学品和自定义键类型均可注册，模型与驱动外观自动接线。文档与示例位于 `docs/guides/kubejs.md` 和 `docs/guides/kubejs-example.js`。
7. **盈能接口与升级卡**：供能 / 超导接口使用本模组身份与专属界面，新增两只缆线侧面接口部件，以及样板供应器、供能接口、超导接口三张 AE2→L1 升级卡。
8. **创意与玩偶内容**：全物品创造矩阵、样板生成器，以及作为完整 AE2 合成 CPU 使用的 `yang咪口算单元`。格力特水晶族按“暂不展示”隐藏创造栏入口，但注册与资源仍保留。
9. **冷内容与美术同步**：天外寒冰矿、寒冰冰淇淋、CE1 闪存晶阵配方接入；盈能能源元件改为分档动态面，发光面的环境光遮蔽与 shade 标记按 Forge 1.20.1 口径补齐。
10. **GuideME 与数据守卫**：中英指南、页面认领、场景方块注册检查、模型闭包、条件配方与标签检查继续扩展；当前 145 个注册 id 均由指南页恰好认领一次。

### 变更

1. eco 编译基线与运行下限从 20.5.3 抬到 **20.5.10**；整线重编通过，开发客户端已按新基线验证。
2. 新增 Forge 服务端配置：三种自产单元默认每 600 tick 产出 120 个，EC9 默认每周期最多 64 份，升格驱动默认不返还旧方块。
3. 迁移驱动与结构扩容卡成功提示按当前配置区分“已返还 / 未返还”，不再用过时文案误导玩家。
4. 所有可放置方块统一要求石镐等级；冷内容的世界生成开关仍默认关闭。

### 修复

1. 修复 EC9 输入槽标记物品后挖掉会刷物品的问题，并保持单份拒收与批量边界一致。
2. 修复可选模组配方使用无效条件键的问题，统一改为 Forge 1.20.1 的 `forge:conditions`，缺依赖时不再整条报解析错误。
3. 修复 GuideME 物品索引重复认领与场景命名空间问题，避免条目互相覆盖或整台机器被读成空气。
4. 修复小宗矩阵在驱动中不显示、状态灯不染色以及创造栏生成 tooltip 时崩溃的问题。
5. 修复首启模型前缀、烘焙清单、奇点外壳动画元数据与 arseng 开发依赖导致的缺模型 / 强加载问题。
6. 修复结构扩容关闭方块返还时可能连带丢失矩阵与样板的问题；返还开关现在只影响旧方块，不影响机器内容。

37. 补漏「寒星掠影」成就（`meteorite_sighting`，1.21.1 `a54e0a443`）：此前只移植了 `MeteoriteColdField` 的授予代码与双语 lang，成就 JSON 本体缺失，授予因 holder 为 null 静默空转；补 `advancements/meteorite_sighting.json`（1.20.1 用 `display.icon.item` 与复数目录），守卫旧检查误用 1.21.1 单数路径且 `if sighting` 让缺失静默通过，改为缺失必红。


38. 移植 1.21.1 的**无线链路卡 + WirelessLinks 核心**（`cedddbd05`~`73f08f4dd` 的无频道计价版）：链路卡连接/断开双模式（Shift+滚轮切换，1.20.1 用堆栈 tag 与 `CustomModelData` 替代 DataComponents）、标记-连线-拆链、控制器点击抬 AE2 通道档位、放置设备自动连线、40 tick 唤醒爆发与 100 tick 慢扫重建、按 AE/t 计费与饥饿/落点满载两道闸，全部与上游逐行对应；存储从 NeoForge level attachment 改为每维度 `SavedData`。**子系统频道模块与通讯核心未移植**（LDLib2 面板在 1.20.1 不存在），相应加成分支剥离，配方里的模块格用 `ae2:wireless_booster` 替代并注明；config 新增 `wireless_links` 五项。CI 的「自有资产不得引用 `neoecoae:`」规则按 AGENTS §4.5 的工作站卡决定加两处窄豁免（atlases palette 与 workstation 模型）——`5e09d8b` 起 CI 连续失败即此因。


39. 移植 1.21.1 的**充能绿晶晶格与闪电自供矩阵**（`4070c5a36`、`7f23efad6` 及 ae2lt 联动）：充能绿晶晶格 Shift 右键放电——按 config 十分比直接扣血或召唤雷电（雷电伤害置 0、一半带 ae2lt 的 `ae2lt.natural_weather_lightning` NBT 标记，闪电科技收集器可收，自然雷赠 1 过载水晶粉），首次被雷击授予隐藏的「盈能玩家」挑战成就；闪电自供矩阵继承 eco 无限资源单元，改为两条独立有限预算（高压 120 / 超高压 4，600 tick 补充，1.20.1 用堆栈 NBT 替代 DataComponents），配方走 ae2lt 天穹转化（`forge:conditional` 门控）。ae2lt 2.1.4-forge.1.20.1 以 compileOnly 接入编译类路径（flatDir 拷贝任务同 EMI），mods.toml 可选依赖 `[2.1.4,)`；Forge 无 null supplier，注册恒在、无 ae2lt 时构造惰性替身物品，创造栏与展示层按 `ae2ltLoaded()` 门控。config 新增 `lightning_matrix` 两项与 `charged_green_crystal_matrix` 一项。守卫新增 `check_lightning_family()`（控制组改 NBT 键精确红 1 句）。


### 依赖

硬依赖：AE2 `[15.4.10,)`、Neo ECO AE Extension `[20.5.10,)`、Minecraft 1.20.1；Forge 实际从 47.4.10 起。GuideME 与 LDLib v1 由 eco 带进来。可选：MEGA Cells、AE2 OmniCells、Ars Energistique（+ Ars Nouveau）、Applied Mekanistics（+ Mekanism）、Applied Flux（+ Glodium）、KubeJS、JEI、Jade。

---

Minecraft 1.20.1 / MinecraftForge 47.4.x / AE2 15.4.10+ / Neo ECO AE Extension 20.5.10+。

发布包 `neoecoprototype1201-1.1.0.jar`（1069358 B）的 SHA-256：
`7d0e9656176031a0443184fc467db3351afde0042f0fdd2db0df99ba99d06772`

## 1.0.0 (2026-11-02)

本版重点：这条线的第一版。1.21.1 那条线上的 L1 三子系统（存储、计算、合成）整套搬到 Minecraft 1.20.1 + MinecraftForge，另加 L1 样板供应器、闪速升格迁移驱动、五只玩偶和 F1 主机的"机魂"。

### ⚠️ 升级前必读

1. 需要 Applied Energistics 2 **15.4.10 或更新**、Neo ECO AE Extension **20.5.3 或更新**、Forge **47.4.10 以上**、Java 17。eco 自己硬拉 GuideME `[20.1.14,20.2.0)` 与 LDLib v1 `[1.0.33.b,1.1)`：这两件缺一样，加载界面会直接点名拦下，不是"少个功能"。
2. **跟 1.21.1 那条线不通用**。两边模组 id 不同（这条线是 `neoecoprototype1201`），同名方块与物品是两套东西，jar 不要放进同一个包，存档也别跨版本搬。
3. 化学矩阵要装 **Applied Mekanistics（+Mekanism 10.4）**，FE 矩阵要装 **Applied Flux（+Glodium）**。没装就是这两族物品不出现，其余照常；后来补装，之前的东西不受影响。
4. **OMNI 通用/量子矩阵这一版没有，也装不上**：1.20.1 的 AE2 OmniCells 最新是 1.0.7，而 eco 20.5.3 要求它 `[1.1.6,)`，装了 FML 直接拒。
5. **闪速升格迁移驱动四只没有配方**：物品注册着、进创造栏，但生存拿不到，只能 `/give @s neoecoprototype1201:migration_drive_1_4`（另有 `_4_6`、`_6_9`、`_creative`，用完退回的 `_empty`）。价格没拍之前不上架，指南页里也这么写着。
6. 这条线**没接**这三件：主机面板上的动作层（含批量标记那颗按钮）、大宗标记、eco 的快速规划与快速派发——不是坏了，是这两代之间没接线。多方块的重建走的是 eco 自己的规划器，但本版只注册了"换档"那一半（第 5 条那四只驱动）：**把机器沿边加长**用的那只结构扩展卡没有上架，所以手里没有任何东西能把已成型的主机改长。
7. **不要用 1.21.1 的资源包覆盖这里的模型**：存储主控成型底板的两只孪生模型里四个面带本条线专属的满光覆写，直接盖回去会让成型主机的顶面变黑。
8. 这条线**没有配置系统**：L1 计算与合成的数值、机魂那点省电都是写死的常量。1.21.1 那边同样几台机器读的是这个世界 `config` 里的开关，所以两边的数字对不上是预期内的，不是 bug。

### 新增

1. **L1 存储子系统**：控制器、接口与网络接口、外壳、通风单元、驱动器、高密度能量单元。
2. **L1 计算子系统**：系统主机、外壳、线程核心与并行核心、散热主控、发送器、驱动器、接口与网络接口、两只盈能强化成员。
3. **L1 合成子系统**：系统主机、外壳、通风、工人、并行核心、样板总线、流体输入仓与输出仓、供能接口、超导接口（每刻 4000 AE）、处理器装配室——没有压印器的存档也能直接按样板做出三种处理器。
4. **六族存储矩阵**：物品、流体、化学、FE、无限混凝土、猪咪。回收走工作台里的拆解表；表上的权重是份额，不是"这一格必出"。
5. **L1 样板供应器**：方块版和能挂在缆线一侧的部件版，27 个样板槽按三行九格排；两种形态在工作台一对一互转。方块版配方是 1 台 AE2 样板供应器 + 4 石英玻璃 + 4 绿色晶阵，一次出 2。
6. **闪速升格迁移驱动**：对**已经成型并且已经铺满边长**的主机 Shift+右键，机器就地换到上一档，换下的方块与用完的空盘都退回你手里。档位不对、还没满配都当场拒绝，驱动不消耗。
7. **五只玩偶**：reliqwq、Yang120、巨大的 Yang120、kouooki、TedXenon。戴在头上给夜视（30 秒），TedXenon 那只另给再生与幸运，还会给身上栏位里的物品充电；摆在地上会驱赶苦力怕。四只走工作台配方，巨大那只可以再拆回普通那只。
8. **F1 合成主机的机魂**：每台主机 1/16 概率长出一张脸，第一次成型就定下、之后不会反复重掷；表情随这台机器这一秒的忙闲换三档。机魂满意时这台组件的空闲消耗从 4.0 AE/t 降到 3.6。
9. **三台主机的读数口**：空手潜行右键 S1 存储主控 / C1 计算主机 / F1 合成主机，会把这台机器的账（成没成型、集群收了哪几台驱动器、每只细胞报的字节与类型、CPU 列表与它的三个答案、样板索引扫到第几格）写进服务端日志，屏幕下方只留一句"读数已写入日志"。这个口**只对创造模式或 OP 响应**——生存里空手潜右键是普通玩家在放方块，不该被我们占用。
10. **GuideME 手册**：中英各九页，另有四张多方块结构图（存储、计算、合成、盈能成员各一张）。
11. **查看器与提示**：JEI 里有处理器装配室的配方页；装了 Jade 的话，F1 主机的提示现在会报机魂状态与它当前的空闲消耗。
12. 计算驱动器里的细胞挂上发光那对线缆（在 eco 自己的驱动器里也一样），我们自己的驱动器仍穿朴素那对，观感跟 1.21.1 一致。

### 变更

1. 版本号只写在 `gradle.properties` 一处：jar 的名字与模组自己的元数据都从它展开，不会再出现"jar 叫 1.0.0、加载界面写着 0.1.0"。

### 修复

1. 潜行右键三台主机问状态时不再把连接弄崩：读不到的那一步写进日志，聊天栏只留一句人话。
2. 我们那批处理器装配配方不再在游戏日志里报 `Unknown recipe category`（AE2 自己那几条充电器的属于上游，本版没动）。
3. 供能接口与超导接口现在真的能吃卡：AE2 的升级面板里会出现合成卡与模糊卡两格，分组跟着 AE2 自己的"接口"那一栏；装了 Applied Flux 时，感应卡也一起注册进去。

### 依赖

硬依赖：AE2 `[15.4.10,)`、Neo ECO AE Extension `[20.5.3,)`（编译基线就是运行地板）、Minecraft 1.20.1；Forge 这边我们自报 `[47.4.0,)`，而 eco 要 `[47.4.10,48)`，两个都要满足 ⇒ 实际从 47.4.10 起。GuideME 与 LDLib v1 由 eco 带进来，缺件拦在加载期。可选：Applied Mekanistics 管化学那一族、Applied Flux（+Glodium）管 FE 那一族、JEI 管查看器页、Jade 管主机提示——这四件不装，模组照样启动、照样进服。
