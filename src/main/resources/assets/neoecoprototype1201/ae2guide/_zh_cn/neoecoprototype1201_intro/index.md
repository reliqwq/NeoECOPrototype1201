---
navigation:
  title: Neo ECO Prototype
  position: 200
item_ids:
  - neoecoprototype1201:simplify_storage_casing
  - neoecoprototype1201:simplify_storage_vent
  - neoecoprototype1201:simplify_storage_interface
  - neoecoprototype1201:simplify_storage_network_interface
  - neoecoprototype1201:simplify_green_crystal_matrix
  - neoecoprototype1201:l1_energy_cell
  - neoecoprototype1201:simplify_green_aluminum_casing
  - neoecoprototype1201:chipped_budding_grette
  - neoecoprototype1201:cryotheum_ice_cream_bucket
  - neoecoprototype1201:damaged_budding_grette
  - neoecoprototype1201:dissolution_bucket
  - neoecoprototype1201:flawed_budding_grette
  - neoecoprototype1201:flawless_budding_grette
  - neoecoprototype1201:fumo_doll_kouooki
  - neoecoprototype1201:fumo_doll_reliqwq
  - neoecoprototype1201:fumo_doll_tedxenon
  - neoecoprototype1201:fumo_doll_yang120
  - neoecoprototype1201:fumo_doll_yang120_cpu
  - neoecoprototype1201:fumo_doll_yang120_giant
  - neoecoprototype1201:grette_cluster
  - neoecoprototype1201:grette_crystal
  - neoecoprototype1201:grette_crystal_block
  - neoecoprototype1201:grette_chiseled_crystal_block
  - neoecoprototype1201:grette_chiseled_crystal_slab
  - neoecoprototype1201:grette_chiseled_crystal_stairs
  - neoecoprototype1201:grette_chiseled_crystal_wall
  - neoecoprototype1201:grette_crystal_brick_slab
  - neoecoprototype1201:grette_crystal_brick_stairs
  - neoecoprototype1201:grette_crystal_brick_wall
  - neoecoprototype1201:grette_crystal_bricks
  - neoecoprototype1201:grette_crystal_slab
  - neoecoprototype1201:grette_crystal_stairs
  - neoecoprototype1201:grette_crystal_wall
  - neoecoprototype1201:grette_cut_crystal_block
  - neoecoprototype1201:grette_cut_crystal_slab
  - neoecoprototype1201:grette_cut_crystal_stairs
  - neoecoprototype1201:grette_cut_crystal_wall
  - neoecoprototype1201:grette_pillar
  - neoecoprototype1201:grette_pillar_slab
  - neoecoprototype1201:grette_pillar_stairs
  - neoecoprototype1201:grette_pillar_wall
  - neoecoprototype1201:grette_smooth_crystal_block
  - neoecoprototype1201:grette_smooth_crystal_slab
  - neoecoprototype1201:grette_smooth_crystal_stairs
  - neoecoprototype1201:grette_smooth_crystal_wall
  - neoecoprototype1201:grette_crystal_dust
  - neoecoprototype1201:large_grette_bud
  - neoecoprototype1201:medium_grette_bud
  - neoecoprototype1201:small_grette_bud
  - neoecoprototype1201:cryotheum_ice_cream
  - neoecoprototype1201:cryotheum_ice_cream_block
  - neoecoprototype1201:cryotheum_ore
  - neoecoprototype1201:end_cryotheum_ore
  - neoecoprototype1201:nether_cryotheum_ore
---

# Neo ECO Prototype

Neo ECO Prototype 把 Neo ECO AE Extension 的后期内容带到 **L1 前期**。三大系统（存储 / 计算 / 合成）的耗电是 eco L4 同级的 **1/8**。

没玩过 eco 也可以读：这三套东西就是**更加强大、自带能量缓存的 AE2 版本**——存储对应 <ItemLink id="ae2:drive" />，计算对应合成 CPU 与线程，合成对应分子装配室。

一台成型的 L1 存储子系统长这样：一头是控制器，同排挂着驱动器、能量单元、散热口与一只接口，其余位置都是外壳。

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="../scenes/l1_storage_main.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
</GameScene>

| 想做什么 | 看哪一页 |
|----------|----------|
| 用样板自动化处理器 | [L1 处理器装配室](processor_assembler.md)（前期没有压印器也能做出处理器） |
| 哪种矩阵存什么 | [支持的存储矩阵](matrix_types.md) |
| 整台存储多方块 | [L1 存储系统](storage_system.md)（部件、耗电、搭建顺序） |
| 不用 IO 攒奇点 | [L1 奇点元件](singularity_cell.md)（自己长库存） |
| 很少几种、每种近乎无限 | [小宗存储矩阵](small_bulk_matrices.md)（要装 MEGA Cells，3 种或 10 种） |
| 把 AE2 方块原地升成 L1 | [AE2 转 L1 升级卡](ae2_upgrade_cards.md) - 样板原样带过去 |
| 大量 AE 电量存储 | [盈能能源元件](energized_energy_cells.md) |
| 既分区又供电的接口 | [L1 接口](interfaces.md)（供能与超导两台写在同一页） |
| 提升计算并行与线程数 | [L1 计算系统](computation_system.md) 与 [L1 合成系统](crafting_system.md) |
| 把 L1 成型主机升级为 eco 版本 | [升格迁移驱动](migration_drives.md) |
| 测试物品 | [创造模式助手](creative_helpers.md)（无限元件与样板生成器） |

两台接口都自带被动发电，但 AE2 每个网格只保留输出功率最高的那台——细节见 [L1 接口](interfaces.md) 那一页。

三合一联合体仍在早期开发，未收进本指南。
