---
navigation:
  title: L1 Crafting System
  icon: neoecoprototype1201:simplify_crafting_system
  position: 30
  parent: neoecoprototype1201_intro/index.md
item_ids:
  - neoecoprototype1201:simplify_crafting_system
  - neoecoprototype1201:simplify_crafting_casing
  - neoecoprototype1201:simplify_crafting_parallel_core
  - neoecoprototype1201:simplify_crafting_pattern_bus
  - neoecoprototype1201:simplify_crafting_worker
  - neoecoprototype1201:simplify_crafting_vent
  - neoecoprototype1201:simplify_crafting_interface
  - neoecoprototype1201:simplify_crafting_network_interface
  - neoecoprototype1201:simplify_fluid_input_hatch
  - neoecoprototype1201:simplify_fluid_output_hatch
---

# L1 Crafting System

## What it is

The L1 version of eco's <ItemLink id="neoecoae:crafting_system_l4" />: a multiblock <ItemLink id="ae2:pattern_provider" /> and assembler that holds patterns in smart pattern buses and executes jobs on worker cores. Length is variable; the scene below is the smallest working shape.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="../scenes/l1_crafting_min.nbt" />
  <IsometricCamera yaw="45" pitch="30" />
</GameScene>

## Parts

<ItemGrid>
  <ItemIcon id="neoecoprototype1201:simplify_crafting_system" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_casing" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_parallel_core" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_pattern_bus" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_worker" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_vent" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_interface" />
  <ItemIcon id="neoecoprototype1201:simplify_crafting_network_interface" />
  <ItemIcon id="neoecoprototype1201:simplify_fluid_input_hatch" />
  <ItemIcon id="neoecoprototype1201:simplify_fluid_output_hatch" />
</ItemGrid>

- **Parallel core**: **16** parallelism per core normally, **48** per core with the network overclock switch on (16 + 32).
- **Full machine**: **11 worker cores + 22 parallel cores**, giving a parallel pool of **352** normally and **1,056** overclocked.

## Building it

Build and extend with the host GUI's **auto-build panel**; layout rules are the same as eco's crafting system. Connect to the ME network through the crafting interface; the fluid input and output hatches handle coolant.

## Overclocking and cooling

Overclocking, active cooling, coolant tiers and the network pull card all follow eco's rules - see eco's crafting system page. At full length a batch is 11 × 64 = **704 crafts**: 4 ticks per batch on water (**176 crafts/t**) and 2 ticks uncooled (352 crafts/t).
