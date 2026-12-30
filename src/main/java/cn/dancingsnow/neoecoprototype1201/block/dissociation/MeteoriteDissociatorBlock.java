package cn.dancingsnow.neoecoprototype1201.block.dissociation;

import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import cn.dancingsnow.neoecoprototype1201.Registration;
import cn.dancingsnow.neoecoprototype1201.blockentity.dissociation.MeteoriteDissociatorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidUtil;

/**
 * The dissociator's block: right-click opens the machine, and a bucket on the outside is how a player
 * without pipes fills the coolant bath.
 */
public class MeteoriteDissociatorBlock extends AEBaseEntityBlock<MeteoriteDissociatorBlockEntity> {
    public MeteoriteDissociatorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onActivated(Level level, BlockPos pos, Player player, InteractionHand hand,
                                         ItemStack heldItem, BlockHitResult hitResult) {
        MeteoriteDissociatorBlockEntity host = getBlockEntity(level, pos);
        if (host == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            if (!heldItem.isEmpty() && FluidUtil.interactWithFluidHandler(player, hand,
                    level, pos, hitResult.getDirection())) {
                return InteractionResult.SUCCESS;
            }
            MenuOpener.open(Registration.METEORITE_DISSOCIATOR_MENU.get(), player,
                    MenuLocators.forBlockEntity(host));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
