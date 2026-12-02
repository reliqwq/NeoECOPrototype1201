<div align="center">

<img src="docs/images/readme-logo.png" alt="Neo ECO Prototype 标志" width="720" style="max-width: 100%;">

# Neo ECO Prototype — 1.20.1

**面向 Neo ECO AE Extension 的 Forge 版 L1 存储、合成与计算扩展。**

<a href="https://github.com/reliqwq/NeoECOPrototype1201/releases"><img src="https://img.shields.io/github/v/release/reliqwq/NeoECOPrototype1201?style=for-the-badge&amp;logo=github&amp;label=Release" alt="最新版本"></a>
<img src="https://img.shields.io/badge/Minecraft-1.20.1-1bd96a?style=for-the-badge" alt="Minecraft 1.20.1">
<img src="https://img.shields.io/badge/Forge-47.4.20-f16436?style=for-the-badge" alt="Forge 47.4.20">
<img src="https://img.shields.io/badge/Java-17-e76f00?style=for-the-badge" alt="Java 17">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-a31f34?style=for-the-badge" alt="GPL-3.0-only"></a>

[English](README.md) · 简体中文

</div>

---

本仓库是 [1.21.1 那条线](https://github.com/reliqwq/NeoECOPrototype)的非官方精简移植，面向
Minecraft **1.20.1 / MinecraftForge 47.4.20**。两条线独立演化，不是同一份代码的两个副本。

**[版本发布](https://github.com/reliqwq/NeoECOPrototype1201/releases)** · **[文档索引](docs/README.md)** · **[KubeJS 指南](docs/guides/kubejs.md)** · **[问题反馈](https://github.com/reliqwq/NeoECOPrototype1201/issues)** · **[参与开发](CONTRIBUTING.md)**

## 核心内容

| 存储 | 合成 | 计算 |
| --- | --- | --- |
| L1 存储主机、接口、驱动器与能源元件 | F1 合成主机、样板供应器、处理器装配室 | C1 计算主机、计算核心、驱动器与接口 |

此外还有结构扩展卡、样板供应器、玩偶和 KubeJS 自定义矩阵。部分上游邻近内容故意没有移植，详见下方进阶说明。

## 环境要求

| 必需依赖 | 版本 |
| --- | --- |
| Minecraft | 1.20.1 |
| MinecraftForge | 47.4.20 |
| Applied Energistics 2 | 15.4.10 或更高 |
| Neo ECO AE Extension | 20.5.10 或更高 |
| LDLib v1 | eco 运行时必需 |
| Java | 17 |

本模组在**客户端与服务端都必须安装**。发布 JAR 不打包任何依赖。

## 安装

1. 安装 Minecraft 1.20.1 与 MinecraftForge 47.4.20。
2. 按上表安装 AE2、LDLib v1 和 Neo ECO AE Extension；游戏内指南建议安装 GuideME。
3. 按需要添加可选集成：**MEGA Cells**（小宗矩阵）、**AE2 OmniCells**（全能 / 量子）、
   **Mekanism + Applied Mekanistics**（化学品）、**Applied Flux + Glodium**（FE）、
   **Ars Nouveau + Ars Énergistique**（魔源）、**KubeJS**（脚本）。
4. 将发布 JAR 放入 `mods`，启动游戏。

## 进阶说明

<details>
<summary>范围、工具链、API 差异、美术策略与构建</summary>

### 内容范围

三个 L1 子系统全部移植，每个子系统都有自己的 cluster、calculator 和 `MultiBlockDefinition`。
存储矩阵覆盖物品、流体、化学品、FE、无限、猪咪、小宗、OMNI、魔源和自产各家族。KubeJS 还可
注册有限、无限与自产矩阵，以及 eco 的无限供给矩阵。

我们自己的字节码里 0 处引用的内容：主机动作层（`StorageHostActionUI`、`ClientUIBridge`、
`ServerTaskUtil`）、大宗标记（`IECOBulkMarkableCellItem`）和 eco 快速路径（`ECOFastPathFacade`）。
工作站卡仍未移植：eco 20.5.10 的工作站模块与配方适配器两扇门仍是硬编码。未完成的 Grette 物品
与冷却液矿石虽然注册了，但处于隐藏或不生成状态。

### 工具链

| | 本线 | 1.21.1 线 |
|---|---|---|
| 加载器 | MinecraftForge 47.4.20 | NeoForge 21.1.251 |
| Minecraft / Java | 1.20.1 / 17 | 1.21.1 / 21 |
| AE2 | 15.4.10 | 19.2.17 |
| eco | 20.5.10（已发布的 1.20.1 构建） | 21.3.0 |
| LDLib | v1，仅运行时 | LDLib2 2.2.40 |
| GuideME | 20.1.14 | 21.1.1 |

Gradle 8.12.1 + ForgeGradle 6.0.54，`mappings channel: 'official'`。JDK 17 不在仓库里
（`gradle.properties` 用绝对路径指向它）。eco 从 Maven 解析并过 `fg.deobf`，`mods.toml`
把它钉在 `[20.5.10,)` —— 编译基线同时也是玩家运行下限。eco 自己的元数据强制要求 LDLib v1；
**不要**再加 Registrate，已发布的 eco jar 里已经带了一份。绿色 `compileJava` 就是 API 证据。

### 已确认的 API 差异（在 20.5.10 上量过）

- `ECOCellType` 是 `record(Component desc, int typeCount, boolean visible)`，构造与 builder 同形。
- `ECOStorageCellItem` 的构造子是 `(Properties, IECOTier, AEKeyType, Supplier<ECOCellType>,
  long bytes, int bytesPerType, double idleDrain)`；`totalTypes` 在 cell type 里，不在构造参数里。
- `ECOStorageCellItem.Handler.INSTANCE` 处理所有子类；再注册我们自己的 handler 会盖掉仓库释放。
- `NEBlockEntity` 没有 `writeUiSyncTag` / `readUiSyncTag`；客户端状态走更新 tag。
- `NEClusterCalculator` 要求 `casing()`；`validateBlockLine` 返回 `Optional<BlockPos>`。
- `NEItemColors.getCellColor(ItemStack, int)` 注册在 `RegisterColorHandlersEvent.Item`。
- `IFixedBlockEntityRenderer` 在 `client.rendering`；`tessellateModel` 不再收 block entity。

### 美术资源策略

贴图、模型、blockstate、语言文件和 GuideME 页面**只从 1.21.1 那条线单向拷过来**。
每次同步都必须保住一个例外：两只成型的存储主机底板模型带 4 处 `forge_data{block_light:15,
sky_light:15}` 覆盖，1.21 那份没有；不保留的话 Forge 1.20.1 会把机器顶面渲染成黑色。

### 构建

```
./gradlew build
```

本地只需要 `libs/` 里用于编译可选集成的 KubeJS 与 Rhino（见 `build.gradle`），其余依赖从 Maven
解析。产物是 `build/libs/neoecoprototype1201-1.1.2.jar`。版本号只有一处：`gradle.properties`
的 `mod_version`，`mods.toml` 通过 `processResources` 读它；构建后把 jar 里的
`META-INF/mods.toml` 读回来核对是否展开。

</details>

## 许可与鸣谢

代码采用 **GPL-3.0-only**。美术来自 1.21.1 那条线，除
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 另注明者外保留所有权利；本线 213 张资源 PNG
与那边的同路径文件逐字节相同。由 **reliqwq** 维护。与 Mojang、Microsoft、Applied Energistics 2、
Neo ECO AE Extension 均无隶属或背书关系。

