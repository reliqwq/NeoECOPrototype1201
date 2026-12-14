# KubeJS 支持

KubeJS 可选，本线面向 **KubeJS 2001.6.x（Forge 1.20.1）**。装上之后能用脚本造矩阵、改配方，
脚本注册的物品 id 都是 `kubejs:<你写的名字>`。builder 类型名沿用两线共用的 `neoecoprototype:`，
资源 id 是本线的 `neoecoprototype1201:`。

物品注册只能跑在 `kubejs/startup_scripts/`，改完必须重启；配方改动放 `kubejs/server_scripts/`，
`/reload` 就生效。示例：[`docs/guides/kubejs-example.js`](kubejs-example.js)。

## 造矩阵

### 无限存储矩阵

`neoecoprototype:infinite_storage_matrix` 绑一种物品或流体：存进去直接融合，取出来无限，
L1 级、待机 8 AE/t，装进驱动器就拆不下来。

```js
StartupEvents.registry('item', event => {
  event.create('infinite_dirt', 'neoecoprototype:infinite_storage_matrix')
    .itemType('minecraft:dirt')
    .displayName('无限泥土矩阵')

  event.create('infinite_water', 'neoecoprototype:infinite_storage_matrix')
    .fluidType('minecraft:water')
    .displayName('无限水矩阵')
})
```

外观默认跟着绑定类型走；`.material(...)` 换壳，`.cellModel(...)` 换驱动器里的芯片，
后者要传 6×12×2 的芯片模型，整方块模型会穿模。这个 builder 只认 `size('infinite')` 和
`tier('l1')`，写别的当场报错。

### 有限矩阵

`neoecoprototype:storage_matrix` 造普通的物品、流体、化学品盘：

```js
StartupEvents.registry('item', event => {
  event.create('hydrogen_matrix_4k', 'neoecoprototype:storage_matrix')
    .chemicalType('mekanism:hydrogen')
    .size('4k')
    .displayName('4K 氢气矩阵')

  event.create('stone_matrix_1k', 'neoecoprototype:storage_matrix')
    .itemType('minecraft:stone')
    .size('1k')
})
```

只有无限档（`size('infinite')`）绑定具体物品或流体；有限档写 `itemType(...)` 只决定外壳，
不限定存什么——做出来是通用盘，默认 256 种类型，绑定会被忽略。化学品有限档例外：
`chemicalType(...)` 真的绑那一种，需要 Mekanism 和 Applied Mekanistics。

容量用 `.size('1k'/'4k'/'16k'/'64k'/'1m'/'4m')`，数字就是裸 2 的幂；成品盘那种多 25%
的容量写 `.bytes(1280)`，`.bytes(...)` 会顶掉 `size(...)`。类型上限用 `.totalTypes(n)` 改，
填满类型只占 20% 容量。`.type('universal')` / `.type('quantum')` 要 AE2 OmniCells
（本线全能默认 512 类型）；小宗家族要 MEGA Cells；`.keyType(() => key)` 给魔源这类
既不是物品也不是流体的键用，只对无限档和 `.grows(...)` 生效。

带分区表的矩阵都认模糊卡和反转卡；溢流销毁卡小宗矩阵（3/10 类型上限）不收，其他族包括
全能和量子都收。没有分区表的那几只（自产、无限、脚本自建无限矩阵）本来就收不了卡。

### 自产矩阵

`.grows(单批产量, 间隔刻)` 造出来的是只出不进的矩阵，插进驱动器、被网络问过库存之后
按世界刻自己长货。本模组的奇点元件也是这么注册出来的。

```js
StartupEvents.registry('item', event => {
  event.create('lava_grower', 'neoecoprototype:storage_matrix')
    .fluidType('minecraft:lava')
    .grows(128, 600) // 每 600 刻 128 mB 岩浆
    .displayName('熔岩自产矩阵')
})
```

两个参数必须为正，这是脚本自己的数字，不读服务端配置。产量按绑定 key 的计量单位算：
物品按个，流体按 mB；128 桶岩浆对应 128000。往里推东西一律拒收；放背包里不算进度。
库存没有上限，长到 `long` 顶就饱和、不回绕。它没有字节预算，`bytes(...)` / `size(...)` /
`totalTypes(...)` 都会被拒绝；不写 `material` 时默认穿无限家族的银灰外壳。
eco 20.5.11 提供了 exact-amount 接口，但目前只用在内置的无限混凝土矩阵上；脚本自产矩阵仍按很大的
有限数列出、按量付电——它是创造便利工具，不是白嫖机。

### 无限供给矩阵

`neoecoprototype:eco_supply_cell` 用的是 eco 的 `ECOInfiniteResourceCell` 引擎，跟上面的
无限盘不是一回事：它不存东西，网络需要时直接刷出来，推进来的同类资源直接销毁，别的键不收。

```js
const MekanismAPI = Java.loadClass('mekanism.api.MekanismAPI')
const BuiltInRegistries = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries')
const ResourceLocation = Java.loadClass('net.minecraft.resources.ResourceLocation')
const MekanismKey = Java.loadClass('me.ramidzkh.mekae2.ae2.MekanismKey')

const gasRegistry = BuiltInRegistries.REGISTRY.get(MekanismAPI.GAS_REGISTRY_NAME)

StartupEvents.registry('item', event => {
  event.create('base_resources', 'neoecoprototype:eco_supply_cell')
    .supplies('minecraft:redstone')
    .suppliesFluid('minecraft:milk')
    .suppliesKey(() => MekanismKey.of(gasRegistry.get(
      ResourceLocation.parse('mekanism:antimatter')).getStack(1)))
    .displayName('基础资源无限供给矩阵')
})
```

Mekanism **10.4** 没有 `MekanismAPI.CHEMICAL_REGISTRY`（拆成四个子注册表的 ResourceKey），
且 `ChemicalStack` 是抽象类，所以要用 `getStack(1)`，不能照抄 1.21 的写法。
`.supplies()` / `.suppliesFluid()` 可以绑多个，顺序就是 tooltip 里的顺序；id 是延迟解析的，
可以绑比脚本更晚注册的物品，写错了只是 tooltip 变红、日志里报错，不会崩游戏。
魔源、能量这类键用 `.suppliesKey(() => key)`，键对象得从对应模组的 API 拿，裸 id 造不出来。
三种绑法可以混用，引擎不看键的类型。

`.tier('l4'/'l6'/'l9')` 选的是 eco 自己的档位（默认 l9），只影响每类型成本和待机耗电。
1.21 那条线在 eco 21.2.16 上量到 `l4=8192/16 AE/t`、`l6=16384/64`、`l9=32768/256`；
本线基线是 20.5.11，没有逐项复核这张表，以游戏内悬停与主机面板读数为准。
默认外观是 eco 那只的整件模型 + L9 格模型，想换用 `.cellModel(...)`。
eco 自己没注册 builder 类型，脚本在它那边只能写配方，这个入口由本模组提供。

## 改配方与工作站

改配方先删旧的再注册，避免 id 撞车：

```js
ServerEvents.recipes(event => {
  event.remove({ id: 'neoecoprototype1201:simplify_storage_component_4m' })

  event.shaped('neoecoprototype1201:simplify_storage_component_4m', [
    'ADA', 'BCB', 'AEA'
  ], {
    A: 'minecraft:iron_ingot',
    B: 'neoecoprototype1201:simplify_storage_component_1m',
    C: 'ae2:quartz_glass',
    D: 'ae2:printed_engineering_processor',
    E: 'minecraft:gold_ingot'
  }).id('neoecoprototype1201:simplify_storage_component_4m')
})
```

eco 的一体化工作站配方走原生 JSON，用 `event.custom`：

```js
ServerEvents.recipes(event => {
  event.custom({
    type: 'neoecoae:integrated_working_station',
    energy: 10000,
    inputItems: [
      { item: 'neoecoprototype1201:simplify_storage_component_4m', count: 3 },
      { item: 'neoecoae:energized_superconductive_ingot', count: 26 },
      { item: 'neoecoae:superconducting_processor', count: 1 },
      { item: 'neoecoae:crystal_ingot', count: 1 }
    ],
    itemOutput: { id: 'neoecoae:eco_cell_component_16m', count: 1 }
  })
})
```

删工作站配方也是 `event.remove({ id: '...' })`。具体物品 id 去
`src/main/resources/data/neoecoprototype1201/recipes` 翻。

## 外观

默认模型按矩阵类型自动选择，脚本不用配置。要完全接管物品栏外观时注意：本线是 KubeJS 6，
多张贴图用 `.texture(槽位, id)` 逐张给，没有 1.21 的 `.textures({...})` 一口喂法。
设了 `.parentModel(...)` 或 `.texture(...)` 就不再套默认矩阵模型。
矩阵贴图不在游戏里改色；离线改色工具只在 1.21.1 那条线，产物拷过来即可用。

## 档位

内置配方档位物品、流体、化学品统一，都是 1k / 16k / 64k / 1m / 4m 五档，没有 4k。
脚本注册矩阵不受这套档位限制，`.size('4k')` 照样能用——上面示例里的
`hydrogen_matrix_4k` 就是这么来的。

## 脚本的边界

脚本能改的是内容：绑什么、多大容量、什么材质、怎么合成、材料平衡。AE2 菜单语义、
L1 接口排版坐标、机器被动发电、升级卡关联、多方块结构判定都在 Java 里，脚本改不了这些。
builder 方法带 `@Info` 注释，装了 ProbeJS 会在 VSCode 里直接补全；没装就以本页和示例脚本为准。

Java 侧新增有限矩阵仍用 `StorageMatrixDefinition` / `StorageMatrixRegistration` /
`StorageMatrixRegistry`，这是已发布的注册入口，不会移动或改名。Forge 的 `DeferredRegister`
不公开 modid，所以本线只校验定义路径，不校验命名空间归属。
