package cn.dancingsnow.neoecoprototype1201.client.renderer.blockentity;

import appeng.api.storage.cells.CellState;
import appeng.client.render.tesr.CellLedRenderer;
import cn.dancingsnow.neoecoae.api.ECOCellModels;
import cn.dancingsnow.neoecoae.api.storage.ECOStorageCells;
import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import cn.dancingsnow.neoecoprototype1201.blockentity.storage.EnergizedMEChestBlockEntity;
import cn.dancingsnow.neoecoprototype1201.blockentity.storage.EnergizedMEChestBlockEntity.DisplayState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Matrix4f;

import java.util.List;

/** Draws the mounted cell in the chest cavity and lights its status LED. */
public class EnergizedMEChestRenderer implements BlockEntityRenderer<EnergizedMEChestBlockEntity> {
    private static final ResourceLocation DEFAULT_ITEM_CELL_MODEL =
            new ResourceLocation(Prototype1201.MOD_ID, "block/cell/storage_cell_l1_item");
    private static final Direction[] DIRECTIONS = Direction.values();

    private final RandomSource modelRandom = RandomSource.create(42L);

    public EnergizedMEChestRenderer() {
    }

    public EnergizedMEChestRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(EnergizedMEChestBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        renderCell(blockEntity, poseStack, bufferSource, packedLight, packedOverlay);
        DisplayState displayState = blockEntity.getDisplayState();
        CellState cellState = switch (displayState) {
            case EMPTY -> CellState.EMPTY;
            case PARTIAL -> CellState.NOT_EMPTY;
            case TYPES_FULL -> CellState.TYPES_FULL;
            case FULL -> CellState.FULL;
            default -> null;
        };
        if (cellState != null) {
            int rgb = cellState.getStateColor();
            renderLed(blockEntity, poseStack, bufferSource,
                    FastColor.ARGB32.color(255, (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255));
        }
    }

    private static void renderLed(EnergizedMEChestBlockEntity blockEntity, PoseStack poseStack,
                                  MultiBufferSource bufferSource, int color) {
        int red = FastColor.ARGB32.red(color);
        int green = FastColor.ARGB32.green(color);
        int blue = FastColor.ARGB32.blue(color);
        Direction opposite = blockEntity.getBlockState()
                .getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(opposite.getRotation());
        poseStack.translate(0, -0.501, 0);
        float unit = 0.0625f;
        float x = -5.0f * unit;
        float y = -5.0f * unit;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer buffer = bufferSource.getBuffer(CellLedRenderer.RENDER_LAYER);
        buffer.vertex(matrix, x, 0, y).color(red, green, blue, 255).endVertex();
        buffer.vertex(matrix, x + unit, 0, y).color(red, green, blue, 255).endVertex();
        buffer.vertex(matrix, x + unit, 0, y + 2.0f * unit).color(red, green, blue, 255).endVertex();
        buffer.vertex(matrix, x, 0, y + 2.0f * unit).color(red, green, blue, 255).endVertex();
        poseStack.popPose();
    }

    private void renderCell(EnergizedMEChestBlockEntity blockEntity, PoseStack poseStack,
                            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        ItemStack cellStack = blockEntity.getCellStack();
        if (cellStack == null || cellStack.isEmpty()) {
            return;
        }
        Direction facing = blockEntity.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(Axis.YN.rotationDegrees(yRotForFacing(facing)));
        poseStack.translate(-0.5, -0.5, -0.5);
        switch (facing) {
            case NORTH -> poseStack.translate(2 / 16f, 2 / 16f, 0);
            case SOUTH -> poseStack.translate(14 / 16f, 2 / 16f, 1);
            case WEST -> poseStack.translate(0, 2 / 16f, 14 / 16f);
            case EAST -> poseStack.translate(1, 2 / 16f, 2 / 16f);
        }
        tessellateModel(poseStack, bufferSource, modelFor(cellStack), packedLight, packedOverlay);
        poseStack.popPose();
    }

    private static float yRotForFacing(Direction facing) {
        return switch (facing) {
            case NORTH -> 0f;
            case EAST -> 90f;
            case SOUTH -> 180f;
            case WEST -> 270f;
            default -> 0f;
        };
    }

    private void tessellateModel(PoseStack poseStack, MultiBufferSource bufferSource,
                                 ResourceLocation modelLocation, int packedLight, int packedOverlay) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(modelLocation);
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.cutout());
        this.modelRandom.setSeed(42L);
        for (Direction direction : DIRECTIONS) {
            renderQuads(poseStack, buffer, model.getQuads(null, direction, this.modelRandom),
                    packedLight, packedOverlay);
        }
        renderQuads(poseStack, buffer, model.getQuads(null, null, this.modelRandom), packedLight, packedOverlay);
    }

    private void renderQuads(PoseStack poseStack, VertexConsumer buffer, List<BakedQuad> quads,
                             int packedLight, int packedOverlay) {
        for (BakedQuad quad : quads) {
            buffer.putBulkData(poseStack.last(), quad, 1.0F, 1.0F, 1.0F, 1.0F, packedLight, packedOverlay, false);
        }
    }

    private static ResourceLocation modelFor(ItemStack cellStack) {
        if (ECOStorageCells.isCellHandled(cellStack)) {
            return ECOCellModels.getModelLocation(cellStack.getItem());
        }
        return DEFAULT_ITEM_CELL_MODEL;
    }
}
