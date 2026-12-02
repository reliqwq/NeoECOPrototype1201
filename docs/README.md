# Neo ECO Prototype 1.20.1 文档

按读者分：给玩家和整合包的指南、给接坑人的机制说明、项目编年史。目录形状与 1.21.1 那条线保持一致
（`guides/` / `internals/` / `history/`），但这条线是裁剪移植，内容按这边的事实写。

## 玩家与整合包

- [KubeJS 扩展指南](guides/kubejs.md) — 自定义矩阵、改配方、工作站合成，附可复制的 [示例脚本](guides/kubejs-example.js)。

## 机制与接口

- [eco 20.5.10 的 API 差异](internals/eco-20.5-api-differences.md) — 移植时量过的形状差，换基线要重读。
- [给上游要 API 的请求格式](internals/upstream-api-request-format.md) — 正文五段怎么写、长证据留哪。
- 工程约束、版本地板、可移植边界在 [AGENTS.md](../AGENTS.md)；工具链、eco 20.5.10 的 API
  差异与产物名在 [README.md](../README.md)。

## 项目编年史

- [CHANGELOG.md](../CHANGELOG.md) — 每版玩家可见的变化与升级前必读。
- [上游请求台账](history/upstream-asks.md) — 发过哪些请求、交付形状、我们接了几行。

## 发布

- 发布前核对清单见 [CONTRIBUTING.md](../CONTRIBUTING.md) 的 Release checklist。
