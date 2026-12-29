# 格力特版 AE2 建筑族（1.20.1 线）

从 1.21.1 线单向移植的 24 个装饰方块 + 49 条配方，按 AE2 赛特斯石英建筑链造型、配格力特蓝色板，全部留在
`neoecoprototype1201:` 命名空间下，不转成 `ae2:quartz_block`。模型只用原版 `cube_all` / `cube_column` /
`cube_bottom_top` / `slab` / `stairs` / `template_wall_*` 模板，不依赖 Athena CTM 或 AE2 石英贴图。

| 族 | 主块 | 台阶 / 楼梯 / 墙 | AE2 对应 |
|---|---|---|---|
| 原块 | `grette_crystal_block` | `grette_crystal_slab` / `_stairs` / `_wall` | `quartz_block` 族 |
| 切制 | `grette_cut_crystal_block` | `grette_cut_crystal_slab` / `_stairs` / `_wall` | `cut_quartz_block` 族 |
| 竖棱柱 | `grette_pillar` | `grette_pillar_slab` / `_stairs` / `_wall` | `quartz_pillar` 族 |
| 砖 | `grette_crystal_bricks` | `grette_crystal_brick_slab` / `_stairs` / `_wall` | `quartz_bricks` 族 |
| 凿刻 | `grette_chiseled_crystal_block` | `grette_chiseled_crystal_slab` / `_stairs` / `_wall` | `chiseled_quartz_block` 族 |
| 光滑 | `grette_smooth_crystal_block` | `grette_smooth_crystal_slab` / `_stairs` / `_wall` | `smooth_quartz_block` 族 |

配方 49 条走 AE2 原链：水晶块切出切制块，切制块切出柱 / 砖 / 凿刻块，熔炼出光滑块；每族主块出 6 台阶 /
4 楼梯 / 6 墙并各有切石台等价直切（光滑块只走熔炉，与 AE2 一致）；砖 / 凿刻 / 光滑块都能拆回 4 颗格力特水晶。

## 1.20.1 落地差异

- 资源目录：`data/neoecoprototype1201/recipes/`（非 1.21.1 的 `recipe/`）、`loot_tables/blocks/`（非 `loot_table/blocks/`）、
  `data/minecraft/tags/blocks/`（复数，非 1.21.1 的 `tags/block/`）。
- 一般配方结果用 `result.item`，不是 1.21.1 的 `result.id`；**22 条 `minecraft:stonecutting` 配方在 1.20.1 更特殊**：
  `SingleItemRecipe$Serializer` 要求 `result` 是平铺字符串、`count` 在顶层，照搬 1.21.1 的 `result` 对象会让 22 条全部
  `Parsing error loading recipe`；掉落表去掉 `random_sequence`。
- `registerBlock(...)` 同时注册 BlockItem 并加入 `TAB_BLOCK_ITEMS`，本线不需要 24 份独立的 `ITEMS.register`。
- `GretteWallBlock` 覆写 `registerDefaultState` 为 `up=false, waterlogged=false`（Forge 1.20.1 的 `Block#registerDefaultState`
  是 `protected final`，可在子类构造里调），消除放置时闪柱。
- 24 个 id 在两种语言的 `ae2guide/neoecoprototype1201_intro/index.md` 的 `item_ids` 各认领一次，否则指南索引点不开。
- `grette_cluster.json` 保留本线的 `cutout_mipped`（1.21.1 写 `cutout`，本线 1.20.1 用带 mipmap 的层避免掠射摩尔纹）。

## 12-29 定稿同步（`a0ab64100`）

本线 12-28 移植的是修复前版本；2026-12-29 同步了 1.21.1 的建筑族定稿：

- **补齐 `#minecraft:walls` / `#minecraft:stairs` / `#minecraft:slabs` 三个原版方块标签**，六族各 6 项。此前本线没有
  `walls` 标签，相邻墙的连接状态不会按原版规则联动。
- 六族新增相位对齐的 `_tiled` 贴图（`grette_crystal_block_tiled`、`grette_cut_crystal_block_tiled`、
  `grette_pillar_side_tiled`、`grette_crystal_bricks_tiled`、`grette_chiseled_crystal_block_side_tiled`、
  `grette_smooth_crystal_block_tiled`），**48 个楼梯/墙模型**（36 个 block 子模型 + 12 个 item 模型）改指连续纹理，
  相邻墙与楼梯的纹路相位不再断开；主块模型不动。
- 同步 8 张明度/署名定稿贴图与凿刻块动画 `grette_chiseled_crystal_block_side_pulse.png`（含 `.mcmeta`）。
- `check_grette()` 扩到校验三个原版标签、6 张 `_tiled` 贴图与 48 个楼梯/墙模型的连续纹理引用；控制组删掉一条
  `walls` 成员并把一个墙子模型改回非 `_tiled` ⇒ 精确红 3 条，按原始字节还原后全绿。

## 撞过的坑（1.21.1 原记录，本线守卫已接住）

1. blockstate 仍指 `ae2:block/quartz_pillar*` 时注册、配方、测试全绿，进游戏却是白色赛特斯石英；本线 `check_grette()`
   直接校验建材 blockstate 的 `model` 必须指向本线 `block/grette*`。
2. 凿刻块早期顶底用独立花纹贴图，模型父级是 `minecraft:block/cube_bottom_top`；12-29 定稿改为 `cube_column`，
   `end` 指 `grette_cut_crystal_block`、`side` 指带 `.mcmeta` 动画的 `grette_chiseled_crystal_block_side_pulse`，
   因此 `top` / `bottom` 键不再存在，别把旧版模型或旧贴图单独回退。
3. 语言键按注册名（`main` / `slab` / `stairs` / `wall`）生成，别按 `主块名 + _slab` 拼，否则 `grette_crystal_slab`
   这类名字会错位。
4. 贴图九张共用八档色板，生成脚本与逐像素试稿在 1.21.1 线 `贴图工作区/格力特建筑族_2026-12-28/`，本线只收成品 PNG。

`quartz_glass` / `quartz_vibrant_glass` 未纳入：AE2 玻璃靠 16 帧连接纹理和自己的渲染器，配方还要 `ae2:all_quartz_dust`，
与这批纯原版模型的建筑块不是一个做法。

## 生长族色板与兼容配方（2026-12-29 补齐）

此前按 `grette_` 前缀同步建筑族贴图时漏掉了母岩四档（`{chipped,flawed,flawless,damaged}_budding_grette.png`）、
三档芽（`{small,medium,large}_grette_bud.png`）、`grette_cluster.png` 与 `grette_crystal_dust.png`，
母岩一直停在旧青绿版；现已逐字节同步 1.21.1 蓝色板定稿，`check_recipe_parity()` 用 sha256 锁住这 9 张图。

两批配方口径同步：7 条既有配方（小宗矩阵/外壳无序、工人核心、EC9 装配室、压印器母岩粉彩蛋）与
8 条格力特兼容配方（Mek 粉碎、AE2 晶能粉碎、`ae2:transform` 清水冷浴、3 条 ae2lt 催化器、
ae2cs 谐振聚合）。本线缺 `neoecoae:workstation_recovery_coolants` 与 `sky_stone_cryotheum_ore`，
分别改用 `minecraft:water` 与 `end_cryotheum_ore`；AAE 1.20.1 的反应仓配方序列化器与 1.21.1 不兼容，
两条 `advanced_ae:reaction` 暂缓并由守卫反向禁止。
