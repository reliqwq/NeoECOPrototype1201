package cn.dancingsnow.neoecoprototype1201.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.Position;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.style.Text;
import appeng.client.gui.style.TextAlignment;
import appeng.client.gui.widgets.IconButton;
import appeng.menu.SlotSemantics;
import cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCellSettings;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.menu.EnergizedMEChestMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * The single-cell screen of our ME chests. AEBaseScreen resolves its help topic from the ItemIndex of
 * the host's block id, so the guide button points at the chest's guide page automatically.
 */
public class EnergizedMEChestScreen extends AEBaseScreen<EnergizedMEChestMenu> {
    private static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger("neoeco1201-me-chest-screen");
    private static final ResourceLocation STYLE_LOCATION =
            new ResourceLocation(Prototype1201.MOD_ID, "screens/energized_me_chest.json");
    private static final ScreenStyle STYLE = loadStyle();
    private static final ResourceLocation GUI_TEXTURE =
            new ResourceLocation(Prototype1201.MOD_ID, "textures/gui/energized_me_chest.png");

    private final Slot cellSlot;
    private final ToolbarButton cellWorkbenchButton;

    public EnergizedMEChestScreen(EnergizedMEChestMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, STYLE);
        widgets.addOpenPriorityButton();
        cellSlot = menu.getSlots(SlotSemantics.STORAGE_CELL).get(0);
        cellWorkbenchButton = new ToolbarButton(Icon.WRENCH, 25, 27, 32, 1, 22,
                pressed -> menu.sendCellWorkbenchRequest(),
                Component.translatable("gui.neoecoprototype1201.energized_me_chest.configure"));
    }

    @Override
    protected void init() {
        super.init();
        cellWorkbenchButton.setPosition(leftPos - 19, topPos + 25);
        addRenderableWidget(cellWorkbenchButton);
    }

    private static ScreenStyle loadStyle() {
        try (var reader = net.minecraft.client.Minecraft.getInstance()
                .getResourceManager().openAsReader(STYLE_LOCATION)) {
            ScreenStyle style = ScreenStyle.GSON.fromJson(reader, ScreenStyle.class);
            style.validate();
            Text dialogTitle = style.getText().computeIfAbsent("dialog_title", ignored -> new Text());
            Position titlePosition = new Position();
            titlePosition.setLeft(14);
            titlePosition.setTop(6);
            dialogTitle.setPosition(titlePosition);
            dialogTitle.setAlign(TextAlignment.LEFT);
            return style;
        } catch (Exception e) {
            LOGGER.error("failed to load Energized ME Chest style {}", STYLE_LOCATION, e);
            throw new IllegalStateException("Failed to load the Energized ME Chest screen style", e);
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        if (!title.getString().isEmpty()) {
            setTextContent("dialog_title", title);
        }
        cellWorkbenchButton.setVisibility(true);
        cellWorkbenchButton.active = ECOStorageCellSettings.canConfigure(cellSlot.getItem());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 1 && !hasShiftDown() && cellSlot.hasItem()
                && ECOStorageCellSettings.canConfigure(cellSlot.getItem())
                && isHovering(cellSlot, mouseX, mouseY)) {
            menu.sendCellWorkbenchRequest();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private final class ToolbarButton extends IconButton {
        private static final int WIDTH = 22;
        private static final int TEXTURE_WIDTH = 25;
        private static final int ICON_HEIGHT = 20;

        private final Icon icon;
        private final int slotY;
        private final int slotHeight;
        private final int hoverY;
        private final int hoverOffsetY;
        private final int hoverWidth;

        private ToolbarButton(Icon icon, int slotY, int slotHeight, int hoverY, int hoverOffsetY, int hoverWidth,
                Button.OnPress onPress, Component message) {
            super(onPress);
            this.icon = icon;
            this.slotY = slotY;
            this.slotHeight = slotHeight;
            this.hoverY = hoverY;
            this.hoverOffsetY = hoverOffsetY;
            this.hoverWidth = hoverWidth;
            setWidth(WIDTH);
            setHeight(slotHeight);
            setMessage(message);
        }

        @Override
        protected Icon getIcon() {
            return icon;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (!visible) {
                return;
            }
            graphics.blit(GUI_TEXTURE, getX(), getY(), 0, slotY, TEXTURE_WIDTH, slotHeight, 256, 256);
            if (isHovered()) {
                graphics.blit(GUI_TEXTURE, getX() + 3, getY() + hoverOffsetY, 208, hoverY,
                        hoverWidth, ICON_HEIGHT, 256, 256);
            }
        }
    }
}
