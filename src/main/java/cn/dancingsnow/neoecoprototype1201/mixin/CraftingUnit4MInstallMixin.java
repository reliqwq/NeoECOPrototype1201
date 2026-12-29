package cn.dancingsnow.neoecoprototype1201.mixin;

/*
 * Version lock: Forge 47.4.20, AE2 15.4.10. Checked against that jar on 2026-12-28:
 * AbstractCraftingUnitBlock declares public InteractionResult use(BlockState, Level, BlockPos, Player,
 * InteractionHand, BlockHitResult), which opens the formed CPU menu on an active cluster and otherwise
 * falls back to AEBaseEntityBlock. This inject binds to that HEAD and cancels when the held item is our
 * 4M component or when shift-clicking our storage with an empty hand. remap = false because this line's
 * `mappings channel: 'official'` uses Mojang names in both dev and production, so `use` is the name in
 * the shipped AE2 jar too - writing the obfuscated m_6227_ here fails to apply (measured on dev server).
 */

import cn.dancingsnow.neoecoprototype1201.block.crafting.CraftingStorage4MBlock;
import cn.dancingsnow.neoecoprototype1201.registration.ModRegistration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Let a 4M storage component turn a plain crafting unit into our 4M crafting storage, and reverse it.
 *
 * <p>AE2's own installations go through the {@code crafting_unit_transform} recipe and only target AE2's
 * own block definitions. Our unit type needs custom blocks, so this hook handles just that one item on
 * either a plain AE2 unit or our own L1 unit, and turns the storage back into our own unit on shift-click.
 * The whole cycle stays in our namespace once the player starts from our block.</p>
 */
@Mixin(value = appeng.block.crafting.AbstractCraftingUnitBlock.class, remap = false)
public abstract class CraftingUnit4MInstallMixin {
    @Inject(method = "use(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;"
            + "Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void neoecoprototype1201$install4MStorage(BlockState state, Level level, BlockPos pos,
                                                      Player player, InteractionHand hand, BlockHitResult hit,
                                                      CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) {
            // Shift + empty hand on our storage: return the component and put the plain unit back.
            if (player.isShiftKeyDown()
                    && state.getBlock() instanceof CraftingStorage4MBlock) {
                level.setBlock(pos, ModRegistration.CRAFTING_UNIT_BLOCK.get().defaultBlockState(), 3);
                player.getInventory().placeItemBackInInventory(
                        new ItemStack(cn.dancingsnow.neoecoprototype1201.Registration.SIMPLIFY_STORAGE_COMPONENT_4M.get()));
                cir.setReturnValue(InteractionResult.SUCCESS);
            }
            return;
        }
        if (!stack.is(cn.dancingsnow.neoecoprototype1201.Registration.SIMPLIFY_STORAGE_COMPONENT_4M.get())) {
            return;
        }
        if (state.getBlock() != ModRegistration.CRAFTING_UNIT_BLOCK.get()
                && state.getBlock() != appeng.core.definitions.AEBlocks.CRAFTING_UNIT.block()) {
            return;
        }
        if (!stack.isDamageableItem()) {
            stack.shrink(1);
        }
        level.setBlock(pos, ModRegistration.CRAFTING_STORAGE_4M_BLOCK.get().defaultBlockState(), 3);
        cir.setReturnValue(InteractionResult.SUCCESS);
    }
}
