package cn.dancingsnow.neoecoprototype1201.mixin;

import cn.dancingsnow.neoecoprototype1201.items.PigmeeDisassemblySound;
import cn.dancingsnow.neoecoprototype1201.items.PigmeeStorageCellItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Version lock: Forge 47.4.20, eco 20.5.11. In that jar
 * {@code ECOStorageCellItem.disassembleDrive(ItemStack, Level, Player)} is private, returns true only
 * after the held matrix has been replaced by the AE2 storage-cell disassembly items, and returns true
 * early on the client; only the logical server reaches the end. Remove this mixin when eco exposes a
 * disassembly hook or renames that method (verifiable with {@code javap -c -p}).
 *
 * <p>Guarding on the return value keeps the sound off failed attempts (non-empty cell, wrong hand, no
 * disassembly recipe), and the {@code instanceof} check leaves every other ECO and L1 matrix silent.
 * Ported from the 1.21.1 line, where the version lock read NeoForge 21.1.251 / eco 21.3.3.</p>
 */
@Mixin(cn.dancingsnow.neoecoae.items.ECOStorageCellItem.class)
public abstract class PigmeeDisassemblySoundMixin {
    @Inject(method = "disassembleDrive", at = @At("RETURN"), require = 1)
    private void neoecoprototype1201$oinkOnPigmeeDisassembly(ItemStack stack, Level level, Player player,
                                                             CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && (Object) this instanceof PigmeeStorageCellItem) {
            PigmeeDisassemblySound.play(level, player);
        }
    }
}
