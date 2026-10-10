package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.crafting.BlowPose;

import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CrossedArmsItemLayer.class)
public abstract class CrossedArmsItemLayerMixin {
	/**
	 * Where the placard goes, in blocks from the model's origin at the neck (its y grows downwards, -z is forward), on top
	 * of the model's ground transform (half size): the foot of the stick in the hands at the chest, the board above the
	 * eyes; in front of the nose (it reaches 6 pixels out), so neither goes through it.
	 */
	private static final float PLACARD_Y = -0.15F;
	private static final float PLACARD_Z = -0.45F;
	private static final float PLACARD_SCALE = 1.36F;

	// A rallying villager holds its placard up over its head rather than in front of its crossed arms: upright, facing
	// the way the villager looks, bobbing up with each shake.
	@Inject(method = "applyTranslation(Lnet/minecraft/client/renderer/entity/state/HoldingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
		at = @At("HEAD"), cancellable = true)
	private void fairtrade$placardUp(HoldingEntityRenderState state, PoseStack poseStack, CallbackInfo ci) {
		if (state instanceof BlowPose pose && pose.fairtrade$placard()) {
			poseStack.translate(0.0F, PLACARD_Y - pose.fairtrade$lift() * 0.075F, PLACARD_Z);
			// Turned half round the x axis, as vanilla turns what villagers hold, and made bigger: one call that works on
			// both versions (26.3 has no mulPose with a quaternion, 26.2 no rotate with an axis).
			poseStack.scale(PLACARD_SCALE, -PLACARD_SCALE, -PLACARD_SCALE);
			ci.cancel();
		}
	}
}
