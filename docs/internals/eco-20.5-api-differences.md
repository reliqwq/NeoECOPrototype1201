# eco 20.5.10 的 API 差异

这些是移植时逐条 javap 量出来的事实，不是从 1.21.1 那条线推的。换 eco 基线要整条重读一遍，
不能拿这份当版本无关的清单。绿色 `compileJava` 只证明当前基线能对上，不证明下一个版本也对。

- `ECOCellType` 是 `record(Component desc, int typeCount, boolean visible)`，构造与 builder 同形。
- `ECOStorageCellItem` 的构造子是 `(Properties, IECOTier, AEKeyType, Supplier<ECOCellType>,
  long bytes, int bytesPerType, double idleDrain)`；`totalTypes` 在 cell type 里，不在构造参数里。
- `ECOStorageCellItem.Handler.INSTANCE` 处理所有子类；再注册我们自己的 handler 会盖掉仓库释放。
- `NEBlockEntity` 没有 `writeUiSyncTag` / `readUiSyncTag`；客户端状态走更新 tag。
- `NEClusterCalculator` 要求 `casing()`；`validateBlockLine` 返回 `Optional<BlockPos>`。
- `NEItemColors.getCellColor(ItemStack, int)` 注册在 `RegisterColorHandlersEvent.Item`。
- `IFixedBlockEntityRenderer` 在 `client.rendering`；`tessellateModel` 不再收 block entity。

更完整的形状差和搬运记录见 [`AGENTS.md`](../../AGENTS.md) 的 §4.1 / §4.2。
