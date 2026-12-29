package cn.dancingsnow.neoecoprototype1201.block.crafting;

import appeng.block.crafting.AbstractCraftingUnitBlock;
import appeng.blockentity.crafting.CraftingBlockEntity;
import cn.dancingsnow.neoecoprototype1201.registration.ModRegistration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A 4M crafting storage made from our L1 4M storage component.
 *
 * <p>The shape is AE2's own - an {@link AbstractCraftingUnitBlock} over AE2's {@link CraftingBlockEntity},
 * so the CPU calculator accepts it as a member and the cluster sums {@link CraftingStorage4MType#BYTES_4M}.
 * The component is handled here rather than through AE2's {@code crafting_unit_transform} recipe: that
 * recipe's reverse path is gated to the vanilla UNIT type and its target block has to be one of AE2's own
 * definitions, neither of which a custom unit type can satisfy. Right-click with the component turns a
 * plain AE2 crafting unit into this block; shift-right-click with an empty hand turns it back and puts the
 * component in the player's hand.</p>
 *
 * <p>1.20.1 uses {@link #use} with {@link InteractionResult} rather than 1.21.1's
 * {@code useItemOn(ItemInteractionResult)}; the install mixin binds to this method's HEAD.</p>
 */
public final class CraftingStorage4MBlock extends AbstractCraftingUnitBlock<CraftingBlockEntity> {
    public CraftingStorage4MBlock(BlockBehaviour.Properties properties, CraftingStorage4MType type) {
        super(properties, type);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && !stack.isEmpty()
                && stack.is(cn.dancingsnow.neoecoprototype1201.Registration.SIMPLIFY_STORAGE_COMPONENT_4M.get())
                && state.getBlock() == appeng.core.definitions.AEBlocks.CRAFTING_UNIT.block()) {
            if (!stack.isDamageableItem()) {
                stack.shrink(1);
            }
            level.setBlock(pos, defaultBlockState(), 3);
            return InteractionResult.SUCCESS;
        }
        return super.use(state, level, pos, player, hand, hit);
    }
}
