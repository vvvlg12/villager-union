package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.content.ShowcaseBlock;
import com.vvvlg.fairtrade.content.ShowcaseBlockEntity;
import com.vvvlg.fairtrade.content.ShowcaseTrade;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws a showcase's goods standing in a row on its counter (or its shelf behind the glass), facing the customers
 * (1.21.1: renderers draw straight away, without a render state).
 */
public class ShowcaseRenderer implements BlockEntityRenderer<ShowcaseBlockEntity> {
	private static final float SCALE = 0.45F;
	/** Between the goods in the row, in blocks. */
	private static final float SPACING = 0.3F;
	private final ItemRenderer itemRenderer;

	public ShowcaseRenderer(BlockEntityRendererProvider.Context context) {
		this.itemRenderer = context.getItemRenderer();
	}

	@Override
	public void render(ShowcaseBlockEntity showcase, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
		BlockState block = showcase.getBlockState();
		Direction facing = block.hasProperty(ShowcaseBlock.FACING) ? block.getValue(ShowcaseBlock.FACING) : Direction.NORTH;
		ShowcaseTrade trade = block.hasProperty(ShowcaseBlock.TRADE) ? block.getValue(ShowcaseBlock.TRADE) : ShowcaseTrade.NONE;
		float surface = trade.surface() / 16.0F;
		List<ItemStack> goods = new ArrayList<>();
		for (ItemStack stack : showcase.shown()) {
			if (!stack.isEmpty()) {
				goods.add(stack);
			}
		}

		int seed = (int) showcase.getBlockPos().asLong();
		for (int i = 0; i < goods.size(); i++) {
			poseStack.pushPose();
			poseStack.translate(0.5F, surface + SCALE / 2.0F, 0.5F);
			// The goods face the front, the side the customers stand on.
			poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
			poseStack.translate((i - (goods.size() - 1) / 2.0F) * SPACING, 0.0F, 0.0F);
			poseStack.scale(SCALE, SCALE, SCALE);
			this.itemRenderer.renderStatic(goods.get(i), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poseStack, buffers, showcase.getLevel(), seed + i);
			poseStack.popPose();
		}
	}
}
