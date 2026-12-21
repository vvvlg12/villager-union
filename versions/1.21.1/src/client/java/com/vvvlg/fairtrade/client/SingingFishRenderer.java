package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.SingingFish;
import com.vvvlg.fairtrade.fish.SingingFishBlock;
import com.vvvlg.fairtrade.fish.SingingFishBlockEntity;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws the singing fish on its plaque (1.21.1: renderers draw straight away, without a render state). See the shared
 * class: the body, head, jaw and tail as item models of the fish's kind, moved as {@link FishPose} says.
 */
public class SingingFishRenderer implements BlockEntityRenderer<SingingFishBlockEntity> {
	private final ItemRenderer itemRenderer;
	private final VanillaFish vanilla;

	public SingingFishRenderer(BlockEntityRendererProvider.Context context) {
		this.itemRenderer = context.getItemRenderer();
		this.vanilla = new VanillaFish(context::bakeLayer);
	}

	@Override
	public void render(SingingFishBlockEntity fish, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
		BlockState block = fish.getBlockState();
		Direction facing = block.hasProperty(SingingFishBlock.FACING) ? block.getValue(SingingFishBlock.FACING) : Direction.NORTH;
		FishKind kind = SingingFish.kind(block);
		double time = fish.getLevel() != null ? fish.getLevel().getGameTime() + partialTick : 0.0;
		FishPose pose = FishPose.of(fish.show(), time, kind);
		boolean hat = !HolidayHats.hat().isEmpty();
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.mulPose(Axis.YP.rotationDegrees(SingingFish.yaw(facing)));
		poseStack.translate(-0.5F, 0.0F, -0.5F);
		if (!SingingFish.fancy(block)) {
			VanillaFish.Model model = this.vanilla.model(kind, pose.puff(), fish.getBlockPos().asLong());
			VanillaFish.place(poseStack, PoseStack::mulPose, model, pose);
			VanillaFish.pose(model, pose, time);
			for (VanillaFish.Layer layer : model.layers()) {
				layer.root().render(poseStack, buffers.getBuffer(RenderType.entityCutout(layer.texture())), light, OverlayTexture.NO_OVERLAY, layer.color());
			}

			poseStack.popPose();
			return;
		}

		about(poseStack, kind.base(), 0.0F, FishPose.BACK, () -> poseStack.mulPose(Axis.YP.rotationDegrees(-pose.turn() * FishPose.TURN_DEGREES)));

		poseStack.pushPose();
		float swell = 1.0F + pose.puff() * FishPose.PUFF_SCALE;
		about(poseStack, kind.middle(), 8.75F, FishPose.BACK, () -> poseStack.scale(swell, swell, swell));
		this.part(fish, kind, FishPose.BODY, poseStack, buffers, light);
		poseStack.pushPose();
		about(poseStack, kind.neck(), 0.0F, FishPose.NECK, () -> poseStack.mulPose(Axis.YP.rotationDegrees(-FishPose.headDegrees(pose))));
		this.part(fish, kind, FishPose.HEAD, poseStack, buffers, light);
		if (hat) {
			this.part(fish, kind, FishPose.HAT, poseStack, buffers, light);
		}

		about(poseStack, kind.hinge(), kind.mouth(), 0.0F, () -> poseStack.mulPose(Axis.ZP.rotationDegrees(pose.jaw() * FishPose.JAW_DEGREES)));
		this.part(fish, kind, FishPose.JAW, poseStack, buffers, light);
		poseStack.popPose();
		poseStack.popPose();

		about(poseStack, kind.base(), 0.0F, 13.75F, () -> poseStack.mulPose(Axis.YP.rotationDegrees(FishPose.tailDegrees(pose))));
		this.part(fish, kind, FishPose.TAIL, poseStack, buffers, light);
		poseStack.popPose();
	}

	private static void about(PoseStack poseStack, float x, float y, float z, Runnable move) {
		poseStack.translate(x / 16.0F, y / 16.0F, z / 16.0F);
		move.run();
		poseStack.translate(-x / 16.0F, -y / 16.0F, -z / 16.0F);
	}

	private void part(SingingFishBlockEntity fish, FishKind kind, int part, PoseStack poseStack, MultiBufferSource buffers, int light) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		this.itemRenderer.renderStatic(FishPose.part(kind, part), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, poseStack, buffers, fish.getLevel(), part);
		poseStack.popPose();
	}
}
