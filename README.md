<div align="center">

<img src="docs/images/readme-logo.png" alt="Neo ECO Prototype logo" width="720" style="max-width: 100%;">

# Neo ECO Prototype — 1.20.1

**L1 storage, crafting and computation for Neo ECO AE Extension on Forge.**

<a href="https://github.com/reliqwq/NeoECOPrototype1201/releases"><img src="https://img.shields.io/github/v/release/reliqwq/NeoECOPrototype1201?style=for-the-badge&amp;logo=github&amp;label=Release" alt="Latest release"></a>
<img src="https://img.shields.io/badge/Minecraft-1.20.1-1bd96a?style=for-the-badge" alt="Minecraft 1.20.1">
<img src="https://img.shields.io/badge/Forge-47.4.20-f16436?style=for-the-badge" alt="Forge 47.4.20">
<img src="https://img.shields.io/badge/Java-17-e76f00?style=for-the-badge" alt="Java 17">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-a31f34?style=for-the-badge" alt="GPL-3.0-only"></a>

[English](README.md) · [简体中文](README_ZH_CN.md)

</div>

---

An unofficial, trimmed port of the [1.21.1 addon](https://github.com/reliqwq/NeoECOPrototype)
for Minecraft **1.20.1 / MinecraftForge 47.4.20**.
It is not a second copy: the two lines evolve independently.

**[Releases](https://github.com/reliqwq/NeoECOPrototype1201/releases)** · **[Documentation](docs/README.md)** · **[KubeJS guide](docs/guides/kubejs.md)** · **[Report an issue](https://github.com/reliqwq/NeoECOPrototype1201/issues)** · **[Contributing](CONTRIBUTING.md)**

## Highlights

| Storage | Crafting | Computation |
| --- | --- | --- |
| L1 storage host, interface, drive and energy cell | F1 crafting host, pattern provider, processor assembler | C1 computation host, cores, drives and interfaces |

The structure expansion card, pattern provider, dolls and KubeJS-defined matrices ship alongside them.
Some upstream-adjacent content is intentionally not ported; details are below.

## Requirements

| Required | Version |
| --- | --- |
| Minecraft | 1.20.1 |
| MinecraftForge | 47.4.20 |
| Applied Energistics 2 | 15.4.10 or newer |
| Neo ECO AE Extension | 20.5.10 or newer |
| LDLib v1 | required at runtime by eco |
| Java | 17 |

The addon is required on **both client and server**. Release jars do not bundle dependencies.

## Install

1. Install Minecraft 1.20.1 and MinecraftForge 47.4.20.
2. Install AE2, LDLib v1 and Neo ECO AE Extension at the versions above. GuideME is recommended for
   the in-game guide.
3. Add optional integrations only for the content you want: **MEGA Cells** (small-bulk matrices),
   **AE2 OmniCells** (universal / quantum), **Mekanism + Applied Mekanistics** (chemical),
   **Applied Flux + Glodium** (FE), **Ars Nouveau + Ars Énergistique** (source), **KubeJS** (scripts).
4. Put the release jar in `mods` and launch the game.

## Engineering details

<details>
<summary>Scope, toolchain, API differences, art policy and build</summary>

### Scope

All three L1 subsystems are ported, each with its own cluster, calculator and `MultiBlockDefinition`.
Storage-matrix coverage includes item, fluid, chemical, FE, infinite, Pigmee, small-bulk, OMNI,
source and self-growing families. KubeJS can additionally register finite, infinite and self-growing
matrices plus eco's infinite-supply cell.

Not ported, with zero references in our own bytecode: the host panel's action layer
(`StorageHostActionUI`, `ClientUIBridge`, `ServerTaskUtil`), bulk marking (`IECOBulkMarkableCellItem`)
and eco's fast path (`ECOFastPathFacade`). The workstation card stays out because eco 20.5.10 still
hard-codes its workstation-module and recipe-adapter gates. Unfinished Grette items and cryotheum
ores are registered but hidden or non-generating.

### Toolchain

| | this line | the 1.21.1 line |
|---|---|---|
| Loader | MinecraftForge 47.4.20 | NeoForge 21.1.251 |
| Minecraft / Java | 1.20.1 / 17 | 1.21.1 / 21 |
| AE2 | 15.4.10 | 19.2.17 |
| eco | 20.5.10 (published 1.20.1 build) | 21.3.0 |
| LDLib | v1, runtime-only | LDLib2 2.2.40 |
| GuideME | 20.1.14 | 21.1.1 |

Gradle 8.12.1 + ForgeGradle 6.0.54, `mappings channel: 'official'`. JDK 17 is outside the checkout
(`gradle.properties` points at it). eco is resolved from Maven and passed through `fg.deobf`;
`mods.toml` floors it at `[20.5.10,)` — the compile baseline is also the player floor. LDLib v1 is
mandatory in eco's own metadata; Registrate must **not** be added because the published eco jar
already embeds it. A green `compileJava` is the API evidence.

### Confirmed API differences (measured on 20.5.10)

- `ECOCellType` is `record(Component desc, int typeCount, boolean visible)` with a matching builder.
- `ECOStorageCellItem` takes `(Properties, IECOTier, AEKeyType, Supplier<ECOCellType>, long bytes,
  int bytesPerType, double idleDrain)`; `totalTypes` lives in the cell type, not the constructor.
- `ECOStorageCellItem.Handler.INSTANCE` handles every subclass; adding our own handler would shadow
  repository release.
- `NEBlockEntity` has no `writeUiSyncTag` / `readUiSyncTag`; client state rides on update tags.
- `NEClusterCalculator` requires `casing()`; `validateBlockLine` returns `Optional<BlockPos>`.
- `NEItemColors.getCellColor(ItemStack, int)` registers on `RegisterColorHandlersEvent.Item`.
- `IFixedBlockEntityRenderer` lives in `client.rendering`; `tessellateModel` takes no block entity.

### Art asset policy

Textures, models, blockstates, lang and GuideME pages are copied **one way, from the 1.21.1 project
to this one**. One exception must survive every sync: the two formed storage-controller base models
carry four `forge_data{block_light:15, sky_light:15}` overrides that 1.21 does not have, otherwise
Forge 1.20.1 renders the machine top black.

### Build

```
./gradlew build
```

The only local jars are compile-only KubeJS and Rhino in `libs/` (see `build.gradle`); other
dependencies resolve from Maven. The output is `build/libs/neoecoprototype1201-1.1.2.jar`. There is
one version number, `gradle.properties`' `mod_version`, which `mods.toml` reads through
`processResources`; after a build, read `META-INF/mods.toml` back out of the jar to prove it expanded.

</details>

## License & credits

Code is **GPL-3.0-only** (`LICENSE`). Artwork comes from the 1.21.1 line and remains All Rights
Reserved unless stated in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md); the 213 asset PNGs here
are byte-identical to their 1.21.1 twins. Maintained by **reliqwq**. Not affiliated with Mojang,
Microsoft, Applied Energistics 2 or Neo ECO AE Extension.
