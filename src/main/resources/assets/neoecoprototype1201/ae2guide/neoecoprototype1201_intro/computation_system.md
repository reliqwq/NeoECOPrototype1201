---
navigation:
  title: L1 Computation System
  icon: neoecoprototype1201:simplify_computation_system
  position: 50
  parent: neoecoprototype1201_intro/index.md
item_ids:
  - neoecoprototype1201:simplify_computation_system
  - neoecoprototype1201:simplify_computation_casing
  - neoecoprototype1201:simplify_computation_parallel_core
  - neoecoprototype1201:simplify_computation_threading_core
  - neoecoprototype1201:simplify_computation_cooling_controller
  - neoecoprototype1201:simplify_computation_drive
  - neoecoprototype1201:simplify_computation_interface
  - neoecoprototype1201:simplify_computation_network_interface
  - neoecoprototype1201:energized_computation_core
  - neoecoprototype1201:energized_computation_threading_core
  - neoecoprototype1201:energized_computation_cell_4m
  - neoecoprototype1201:simplify_computation_transmitter
  - neoecoprototype1201:simplify_computation_cell_1m
  - neoecoprototype1201:simplify_crafting_unit
  - neoecoprototype1201:simplify_crafting_storage_4m
---

# L1 Computation System

The **L1 Computation System** is the L1 version of eco's <ItemLink id="neoecoae:computation_system_l4" />: it stores nothing, it only supplies the network's autocrafting with **crafting threads and parallelism** - more threads and more parallelism means more crafts running at once. The image above is the smallest working shape.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="../scenes/l1_compute_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
</GameScene>

The same frame also forms with the **plain computation interface** in the slot the picture above fills
with the network version; both members are described under "What each member contributes".

## What each member contributes

| Member | Provides |
|--------|----------|
| Computation host | `cpu_threads` crafting threads (default **2**) |
| Parallel core | **24** parallelism each |
| Threading core | **2** crafting threads each |
| Energized computation core | **+1,024** parallelism each, and **only in the one slot directly behind the controller** (a casing sits there otherwise) |
| Energized threading core | **+16** crafting threads each, and **only in the slot nearest the controller** |

## Parts

Apart from the two fixed slots, the host and the computation interface, every member draws **2 AE/t** idle.

## Building it

1. Place the host facing out, then frame the rest with casings.
2. Put the computation network interface **behind and to the left of the host**.
3. Starting one block right of the casing on the host's right side, lay the superconducting crystal transmitters horizontally.
4. Put a threading core directly behind each transmitter, with a row of computation drives above and below it.
5. Put a row of parallel cores above and below that threading core.
6. Cap the transmitter row with the cooling controller: stand on the structure's right side and place it facing the host.
7. Fill the remaining positions with casings.

Lengthening means adding transmitters, drives, threading cores and parallel cores together. The **auto-build panel** in the host's GUI can preview and fill it in - what it plans is the authoritative shape.

<ItemGrid>
  <ItemIcon id="neoecoprototype1201:simplify_computation_system" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_casing" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_parallel_core" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_threading_core" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_cooling_controller" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_drive" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_interface" />
  <ItemIcon id="neoecoprototype1201:simplify_computation_network_interface" />
</ItemGrid>

## The two energized members

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="../scenes/l1_compute_energized.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
</GameScene>

| Item | Crafted at | Ingredients |
|------|------------|-------------|
| Energized computation core | eco's Integrated Working Station | 3 × ECO - C4 Extensible Computation Subsystem Host, 8 × Green Crystal Matrix, 4 × Not So Mysterious Cube, for 66,600 FE |

The other two - the **Energized Reinforced Threading Core** and the **ECO - CE1R Flash Crystal Array** - carry their ingredients on the [L1 Processor Assembler](processor_assembler.md) and are not repeated here.

## ECOP crafting CPU blocks

A separate group of [AE2 crafting CPU](ae2:items-blocks-machines/crafting_cpu_multiblock.md) blocks - independent of the computation multiblock above. **ECOP Parallel Crafting Unit** is also an ingredient of the CT1 Parallel Core.

<Row>
  <BlockImage id="neoecoprototype1201:simplify_crafting_unit" scale="4"></BlockImage>
  <BlockImage id="neoecoprototype1201:simplify_crafting_storage_4m" scale="4"></BlockImage>
</Row>

- **ECOP Parallel Crafting Unit**: **16** co-processor threads per block, no crafting storage of its own.
- **4M ECOP Crafting Storage** (<ItemLink id="neoecoprototype1201:simplify_crafting_storage_4m" />): **4M bytes** of crafting storage plus **16** co-processor threads per block; right-click an already placed unit with a <ItemLink id="neoecoprototype1201:simplify_storage_component_4m" /> to upgrade it in place, and shift-right-click with an empty hand to take the component back.

The ECOP Parallel Crafting Unit's recipe:

<RecipeFor id="neoecoprototype1201:simplify_crafting_unit" />

It is also an ingredient of <ItemLink id="neoecoprototype1201:simplify_computation_parallel_core" /> (CT1 Parallel Core).

The 4M ECOP Crafting Storage's recipe:

<RecipeFor id="neoecoprototype1201:simplify_crafting_storage_4m" />

