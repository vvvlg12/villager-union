package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.version.PoseBridge;
import com.vvvlg.fairtrade.content.ShowcaseBlock;
import com.vvvlg.fairtrade.content.ShowcaseBlockEntity;
import com.vvvlg.fairtrade.content.ShowcaseTrade;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws a showcase's goods standing in a row on its counter (or its shelf behind the glass), facing the customers. */
public class ShowcaseRenderer implements BlockEntityRenderer<ShowcaseBlockEntity, ShowcaseRenderer.State> {
	private static final float SCALE = 0.45F;
	/** Between the goods in the row, in blocks. */
	private static final float SPACING = 0.3F;
	private final ItemModelResolver itemModelResolver;

	public static class State extends BlockEntityRenderState {
		Direction facing = Direction.NORTH;
		float surface = 1.0F;
		final List<ItemStackRenderState> goods = new ArrayList<>();
	}

	public ShowcaseRenderer(BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(ShowcaseBlockEntity showcase, State state, float partialTicks, Vec3 cameraPosition,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(showcase, state, partialTicks, cameraPosition, breakProgress);
		BlockState block = showcase.getBlockState();
		state.facing = block.hasProperty(ShowcaseBlock.FACING) ? block.getValue(ShowcaseBlock.FACING) : Direction.NORTH;
		ShowcaseTrade trade = block.hasProperty(ShowcaseBlock.TRADE) ? block.getValue(ShowcaseBlock.TRADE) : ShowcaseTrade.NONE;
		state.surface = trade.surface() / 16.0F;
		state.goods.clear();
		int seed = (int) showcase.getBlockPos().asLong();
		for (ItemStack stack : showcase.shown()) {
			if (!stack.isEmpty()) {
				ItemStackRenderState item = new ItemStackRenderState();
				this.itemModelResolver.updateForTopItem(item, stack, ItemDisplayContext.FIXED, showcase.getLevel(), null, seed + state.goods.size());
				state.goods.add(item);
			}
		}
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		int count = state.goods.size();
		for (int i = 0; i < count; i++) {
			poseStack.pushPose();
			poseStack.translate(0.5F, state.surface + SCALE / 2.0F, 0.5F);
			// The goods face the front, the side the customers stand on.
			PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(-state.facing.toYRot()));
			poseStack.translate((i - (count - 1) / 2.0F) * SPACING, 0.0F, 0.0F);
			poseStack.scale(SCALE, SCALE, SCALE);
			state.goods.get(i).submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
	}
}
