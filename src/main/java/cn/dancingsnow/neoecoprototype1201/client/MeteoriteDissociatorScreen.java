package cn.dancingsnow.neoecoprototype1201.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.menu.SlotSemantics;
import cn.dancingsnow.neoecoprototype1201.menu.MeteoriteDissociatorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * A 1.20.1-native screen over the shipped dissociator panel art. 1.21.1 uses an LDLib2 modular UI,
 * which is not available on Forge 1.20.1; this screen keeps the same background, core/catalyst/product
 * slots, two bath gauges and progress groove so the machine is fully usable here.
 */
public class MeteoriteDissociatorScreen extends AEBaseScreen<MeteoriteDissociatorMenu> {
    private static final ScreenStyle STYLE = loadStyle();
    private static final ResourceLocation GUI_TEXTURE =
            new ResourceLocation("neoecoprototype1201", "textures/gui/meteorite_dissociator.png");

    public MeteoriteDissociatorScreen(MeteoriteDissociatorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, STYLE);
    }

    @Override
    protected void init() {
        super.init();
        // The art's product area is four columns by three rows, which AE2's preset slot grids do not
        // express; place those twelve slots directly against the painted recesses.
        var outputs = menu.getSlots(SlotSemantics.MACHINE_OUTPUT);
        for (int index = 0; index < outputs.size(); index++) {
            Slot slot = outputs.get(index);
            slot.x = leftPos + 114 + (index % 4) * 18;
            slot.y = topPos + 13 + (index / 4) * 18;
        }
    }

    @Override
    public void drawFG(GuiGraphics graphics, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(graphics, offsetX, offsetY, mouseX, mouseY);
        drawFluidGauge(graphics, menu.coolant(), 28, 11);
        drawFluidGauge(graphics, menu.solution(), 42, 11);
        float progress = menu.getMaxProgress() > 0
                ? (float) menu.getCurrentProgress() / menu.getMaxProgress() : 0.0F;
        if (progress > 0.0F) {
            int fill = Math.max(1, (int) (17 * progress));
            graphics.fill(leftPos + 105, topPos + 31 + 17 - fill, leftPos + 110, topPos + 48, 0xFF9CD3FF);
        }
    }

    private void drawFluidGauge(GuiGraphics graphics, MeteoriteDissociatorMenu.FluidPreview preview,
                                int x, int y) {
        if (preview.stack().isEmpty() || preview.capacity() <= 0) {
            return;
        }
        int height = (int) (58L * preview.stack().getAmount() / preview.capacity());
        graphics.fill(leftPos + x, topPos + y + 58 - height, leftPos + x + 8, topPos + y + 58,
                x == 28 ? 0xFF3E9ED6 : 0xFF74C7EC);
        graphics.drawString(font, preview.stack().getAmount() + " mB", leftPos + x - 8, topPos + y + 61,
                0xFF413F54, false);
    }

    @Override
    protected appeng.client.guidebook.PageAnchor getHelpTopic() {
        return null;
    }

    private static ScreenStyle loadStyle() {
        try (InputStream input = MeteoriteDissociatorScreen.class.getResourceAsStream(
                "/assets/neoecoprototype1201/screens/meteorite_dissociator.json")) {
            return ScreenStyle.GSON.fromJson(
                    new InputStreamReader(input, StandardCharsets.UTF_8), ScreenStyle.class);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load the dissociator screen style", e);
        }
    }
}
