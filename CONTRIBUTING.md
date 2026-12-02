# Contributing

Thank you for helping improve the 1.20.1 line of Neo ECO Prototype.

## Before opening an issue

- Confirm the issue is reproducible on Minecraft **1.20.1** and MinecraftForge **47.4.20**.
- Record the Neo ECO Prototype version (`mod_version` in `gradle.properties`), Neo ECO AE Extension **20.5.10**,
  Applied Energistics 2 **15.4.10**, and Java **17**.
- Include the relevant `run/logs/latest.log` excerpt or crash report. Logs get overwritten on the next
  launch, so copy the relevant run out first.
- Remove usernames, access tokens, local paths, and world data from logs. Do not attach dependency JARs.

## Pull requests

- Keep changes focused and explain the player-facing behavior.
- This is a trimmed port of `F:/neoecoSimplify` (1.21.1 / NeoForge), not a second copy. Art flows **one way**:
  textures, models, blockstates, lang and GuideME pages are copied from the 1.21.1 line; do not edit them
  here and expect a merge back. The four `forge_data` light overrides in the two formed storage-controller
  models must survive every sync.
- Do not batch-edit JSON through `json.dumps`: it reorders arrays and turns a few flag changes into
  thousands of lines. Edit text lines and verify that every original line is still present and the file
  still parses.
- Keep resources in the `neoecoprototype1201` namespace. `neoecoae:` must not appear in our assets'
  JSON/MCMeta — CI rejects it.
- Optional dependencies need three checks: content gate, must-resolve class links, and registration order.
  Forge 1.20.1 force-loads every class in our jar while building the event table, so a third-party name
  in `extends` or a field type crashes before any `isLoaded` gate runs. Put references in method bodies
  behind the same-method `ModList.get().isLoaded(...)` check, and never extend an optional mod's class.
- Keep the compile baseline (eco **20.5.10**) equal to the runtime floor in `mods.toml`; do not add an
  upper bound. Prefer injections and accessors to Mixin `@Overwrite`.
- Add or update guards when changing shared behavior. Run `./gradlew compileJava --no-daemon`,
  `python tools/check_data_sync.py`, and `./gradlew runServer --offline` for registration, recipe and
  Mixin changes. Rendering, panel text and guide pages still need a client-side visual check — the guards
  cannot see them.
- CI only runs whitespace, grep and data-reference checks; it never compiles. A green CI is not a build
  or launch proof.
- Do not commit `build/`, `run/`, `.gradle/`, `libs/`, `旧jar/`, `_removed_sources/`, `备份_*/`,
  `参考模组/` or any dependency JAR other than the Gradle wrapper.

## Commit messages

提交信息用「英文 type: 中文 subject」：冒号是英文冒号加一个空格，subject 不超过 50 字、末尾不加句号。
type 只取这九个全小写单词：

- `feat` 新功能
- `fix` 修 Bug
- `refactor` 重构，不增功能也不修 Bug
- `perf` 性能优化
- `docs` 文档
- `style` 格式调整，不改逻辑
- `test` 测试
- `build` 构建或依赖变更
- `chore` 其他不改逻辑的杂活

例如 `feat: 添加奇点矩阵自产逻辑`、`fix: 修复在无网络时仍扣除待机电量的问题`、`build: 升级 eco 基线至 20.5.10`。

造成旧存档不兼容、API 废弃或配置不兼容的改动，type 后加 `!`，正文写清破坏了什么：

```
feat!: 移除旧矩阵注册 API
```

一句话说不清时，标题下空一行写正文：

```
feat: 支持 L1 机器原位升格

- 实现 40 tick 内的逐格替换逻辑
- 替换期间冻结 cluster 重算以保留外观
- 补充 L4/L6/L9 的档位目标映射
```

这个格式用于生成 CHANGELOG，别写 `update`、纯英文标题或缺 type 的标题。边界上的每条提交都应能
独立编译并通过守卫（`AGENTS.md` §7）。

## Release checklist

- Bump `mod_version` in `gradle.properties`. `mods.toml` reads `${mod_version}` and `processResources`
  expands it, so there is no second copy to bump; after `./gradlew build --offline`, read
  `META-INF/mods.toml` back out of the jar and check that the version is literal.
- Write the `CHANGELOG.md` entry with in-game display names (lang entries), never internal class or
  registry names. Player-breaking changes go under 「升级前必读」.
- Add Forge conditionals to any recipe referencing items registered only when an optional mod is present.
- Run `python tools/check_data_sync.py`, `./gradlew compileJava --no-daemon`,
  `./gradlew runServer --offline`, and `./gradlew build --offline`. Client-visible changes additionally
  need a real client check.
- Tag `v<version>` and attach the JAR to the GitHub release. Publishing to other platforms has not been
  decided; ask before doing it.

By submitting a contribution, you agree that it may be distributed under the repository's GPLv3-only license.
