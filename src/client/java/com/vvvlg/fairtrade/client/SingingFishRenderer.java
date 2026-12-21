package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.version.PoseBridge;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.SingingFish;
import com.vvvlg.fairtrade.fish.SingingFishBlock;
import com.vvvlg.fairtrade.fish.SingingFishBlockEntity;

import java.util.Map;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws the singing fish on its plaque (the plaque itself is the block's model): its body, head, jaw and tail, each an
 * item model of the fish's kind, moved as {@link FishPose} says. The fish turns out about the root of its tail, the jaw
 * drops about its hinge, the tail beats about the same root; a pufferfish swells about its middle. On a holiday it
 * wears a hat.
 */
public class SingingFishRenderer implements BlockEntityRenderer<SingingFishBlockEntity, SingingFishRenderer.State> {
	private final ItemModelResolver itemModelResolver;
	private final VanillaFish vanilla;

	public static class State extends BlockEntityRenderState {
		Direction facing = Direction.NORTH;
		FishKind kind = FishKind.COD;
		FishPose pose = FishPose.REST;
		boolean hat;
		boolean fancy;
		long place;
		double time;
		final Map<Integer, ItemStackRenderState> parts = new java.util.HashMap<>();
	}

	public SingingFishRenderer(BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.vanilla = new VanillaFish(context::bakeLayer);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SingingFishBlockEntity fish, State state, float partialTicks, Vec3 cameraPosition,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(fish, state, partialTicks, cameraPosition, breakProgress);
		BlockState block = fish.getBlockState();
		state.facing = block.hasProperty(SingingFishBlock.FACING) ? block.getValue(SingingFishBlock.FACING) : Direction.NORTH;
		state.kind = SingingFish.kind(block);
		double time = fish.getLevel() != null ? fish.getLevel().getGameTime() + partialTicks : 0.0;
		state.pose = FishPose.of(fish.show(), time, state.kind);
		state.hat = !HolidayHats.hat().isEmpty();
		state.fancy = SingingFish.fancy(block);
		state.place = fish.getBlockPos().asLong();
		state.time = time;
		for (int part : FishPose.PARTS) {
			ItemStackRenderState item = state.parts.computeIfAbsent(part, p -> new ItemStackRenderState());
			this.itemModelResolver.updateForTopItem(item, FishPose.part(state.kind, part), ItemDisplayContext.FIXED, fish.getLevel(), null, part);
		}
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		FishPose pose = state.pose;
		FishKind kind = state.kind;
		poseStack.pushPose();
		// The plaque's way.
		poseStack.translate(0.5F, 0.0F, 0.5F);
		PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(SingingFish.yaw(state.facing)));
		poseStack.translate(-0.5F, 0.0F, -0.5F);
		if (!state.fancy) {
			this.plain(state, poseStack, collector);
			poseStack.popPose();
			return;
		}

		// The body stirs a little on the board, about the root of its tail; the head turns out on its own.
		about(poseStack, kind.base(), 0.0F, FishPose.BACK, () -> PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(-pose.turn() * FishPose.TURN_DEGREES)));

		poseStack.pushPose();
		float swell = 1.0F + pose.puff() * FishPose.PUFF_SCALE;
		about(poseStack, kind.middle(), 8.75F, FishPose.BACK, () -> poseStack.scale(swell, swell, swell));
		this.part(state, FishPose.BODY, poseStack, collector);
		poseStack.pushPose();
		about(poseStack, kind.neck(), 0.0F, FishPose.NECK, () -> PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(-FishPose.headDegrees(pose))));
		this.part(state, FishPose.HEAD, poseStack, collector);
		if (state.hat) {
			this.part(state, FishPose.HAT, poseStack, collector);
		}

		about(poseStack, kind.hinge(), kind.mouth(), 0.0F, () -> PoseBridge.rotate(poseStack, Axis.ZP.rotationDegrees(pose.jaw() * FishPose.JAW_DEGREES)));
		this.part(state, FishPose.JAW, poseStack, collector);
		poseStack.popPose();
		poseStack.popPose();

		about(poseStack, kind.base(), 0.0F, 13.75F, () -> PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(FishPose.tailDegrees(pose))));
		this.part(state, FishPose.TAIL, poseStack, collector);
		poseStack.popPose();
	}

	/** A plain fish: the game's own, drawn layer by layer, its parts set as each layer is drawn (the drawing comes later). */
	private void plain(State state, PoseStack poseStack, SubmitNodeCollector collector) {
		VanillaFish.Model model = this.vanilla.model(state.kind, state.pose.puff(), state.place);
		VanillaFish.place(poseStack, PoseBridge::rotate, model, state.pose);
		FishPose pose = state.pose;
		double time = state.time;
		int light = state.lightCoords;
		for (VanillaFish.Layer layer : model.layers()) {
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(layer.texture()), (at, consumer) -> {
				VanillaFish.pose(model, pose, time);
				PoseStack drawn = new PoseStack();
				drawn.last().set(at);
				layer.root().render(drawn, consumer, light, OverlayTexture.NO_OVERLAY, layer.color());
			});
		}
	}

	/** Does a move about a point of the model, in sixteenths. */
	private static void about(PoseStack poseStack, float x, float y, float z, Runnable move) {
		poseStack.translate(x / 16.0F, y / 16.0F, z / 16.0F);
		move.run();
		poseStack.translate(-x / 16.0F, -y / 16.0F, -z / 16.0F);
	}

	/** An item model is drawn about its middle: the part's model lies in the block's space, so it goes there first. */
	private void part(State state, int part, PoseStack poseStack, SubmitNodeCollector collector) {
		ItemStackRenderState item = state.parts.get(part);
		if (item == null) {
			return;
		}

		poseStack.pushPose();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}
}
