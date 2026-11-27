package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.laws.CrackedBellLook;
import com.vvvlg.fairtrade.client.version.PoseBridge;
import com.vvvlg.fairtrade.laws.CrackedBell;

import net.minecraft.client.model.object.bell.BellModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BellRenderer;
import net.minecraft.client.renderer.blockentity.state.BellRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cracked bell (see {@link CrackedBell}) gets its cracks drawn over the body, swinging with it. */
@Mixin(BellRenderer.class)
public abstract class BellRendererMixin {
	@Shadow
	@Final
	private BellModel model;

	@Inject(method = "extractRenderState(Lnet/minecraft/world/level/block/entity/BellBlockEntity;Lnet/minecraft/client/renderer/blockentity/state/BellRenderState;FLnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
		at = @At("TAIL"))
	private void fairtrade$cracked(BellBlockEntity bell, BellRenderState state, float partialTick, Vec3 camera,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress, CallbackInfo ci) {
		((CrackedBellLook) state).fairtrade$setCracked(CrackedBell.is(bell));
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BellRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At("TAIL"))
	private void fairtrade$drawCracks(BellRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		if (((CrackedBellLook) state).fairtrade$cracked()) {
			// Pulled a little towards the eye (z offset), so the cracks lie on the body rather than fight it.
			PoseBridge.submitModel(collector, this.model, new BellModel.State(state.ticks, state.shakeDirection), poseStack,
				RenderTypes.entityCutoutZOffset(CrackedBellLook.CRACKS), state.lightCoords);
		}
	}
}
