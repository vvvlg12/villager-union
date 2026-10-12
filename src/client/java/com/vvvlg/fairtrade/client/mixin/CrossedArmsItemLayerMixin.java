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
	/**
	 * A child's flag, in the child's own model (its head from 8 to 16 pixels down, its crossed arms at 17.5): the foot of
	 * the stick in its hands, the stick up beside its head, the flag by the top of it.
	 */
	private static final float FLAG_X = 5.0F / 16.0F;
	private static final float FLAG_Y = 14.8F / 16.0F;
	private static final float FLAG_Z = -3.0F / 16.0F;
	private static final float FLAG_SCALE = 1.3F;

	// A rallying villager holds its placard up over its head rather than in front of its crossed arms: upright, facing
	// the way the villager looks, bobbing up with each shake. A child holds up its flag.
	@Inject(method = "applyTranslation(Lnet/minecraft/client/renderer/entity/state/HoldingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
		at = @At("HEAD"), cancellable = true)
	private void fairtrade$placardUp(HoldingEntityRenderState state, PoseStack poseStack, CallbackInfo ci) {
		if (state instanceof BlowPose pose && pose.fairtrade$placard()) {
			float scale = state.isBaby ? FLAG_SCALE : PLACARD_SCALE;
			if (state.isBaby) {
				poseStack.translate(FLAG_X, FLAG_Y, FLAG_Z);
			} else {
				poseStack.translate(0.0F, PLACARD_Y - pose.fairtrade$lift() * 0.075F, PLACARD_Z);
			}

			// Turned half round the x axis, as vanilla turns what villagers hold, and made bigger: one call that works on
			// both versions (26.3 has no mulPose with a quaternion, 26.2 no rotate with an axis).
			poseStack.scale(scale, -scale, -scale);
			ci.cancel();
		}
	}
}
