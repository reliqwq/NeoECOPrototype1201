package cn.dancingsnow.neoecoprototype1201.block.crafting;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.util.InteractionUtil;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.blockentity.crafting.SimplifyStonecuttingAssemblerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The L1 processor assembler as its own block, in the shape of the 1.21.1 line: an {@code AEBaseEntityBlock}
 * with a {@code powered} flag driven by our standalone BE, no inheritance from AE2's
 * {@code MolecularAssemblerBlock}. Inheriting from AE2's block was a crash waiting to happen: its
 * {@code updateBlockStateFromBlockEntity} unchecked-casts the BE to {@code MolecularAssemblerBlockEntity},
 * so any {@code markForUpdate()} on our BE (power/animation sync) threw ClassCastException on the grid tick.
 * The blockstate's {@code ""} variant maps every state to one model, so the property is state for Jade and
 * the TESR rather than a visual switch.
 */
public class SimplifyStonecuttingAssemblerBlock
        extends AEBaseEntityBlock<SimplifyStonecuttingAssemblerBlockEntity> {
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");

    public SimplifyStonecuttingAssemblerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }

    @Override
    protected BlockState updateBlockStateFromBlockEntity(BlockState state,
                                                         SimplifyStonecuttingAssemblerBlockEntity blockEntity) {
        return state.setValue(POWERED, blockEntity.isPowered());
    }

    /**
     * AE2's own implementation names {@code MolecularAssemblerMenu.TYPE} here in hard-coded form, so the
     * only way to hand the GUI to our menu type is this override. Everything else - the alternate-use
     * (wrench) branch, the client/server answer - is kept exactly as AE2 writes it.
     */
    @Override
    public InteractionResult onActivated(Level level, BlockPos pos, Player player, InteractionHand hand,
                                         ItemStack heldItem, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SimplifyStonecuttingAssemblerBlockEntity blockEntity)
                || InteractionUtil.isInAlternateUseMode(player)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            MenuOpener.open(Registration.PROCESSOR_ASSEMBLER_MENU.get(), player,
                    MenuLocators.forBlockEntity(blockEntity));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
