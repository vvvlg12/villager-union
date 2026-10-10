package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.crafting.BlowPose;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerModel.class)
public abstract class VillagerModelMixin {
	@Shadow
	@Final
	private ModelPart arms;

	@Shadow
	@Final
	private ModelPart head;

	// A blow at the work: the crossed arms, and what they hold, swing up and come down; the head nods with them.
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)V", at = @At("TAIL"))
	private void fairtrade$blow(VillagerRenderState state, CallbackInfo ci) {
		float lift = ((BlowPose) state).fairtrade$lift();
		if (((BlowPose) state).fairtrade$placard() && state.isBaby) {
			// A child's flag (CrossedArmsItemLayerMixin): it holds it in its crossed arms as they are.
			return;
		} else if (((BlowPose) state).fairtrade$placard()) {
			// A placard up over its head (CrossedArmsItemLayerMixin puts it there): the crossed arms stick out at the chest,
			// gripping the foot of the stick in front of the nose, and push it up with each shake. Low and forward enough
			// that they pass under the nose even at the top of a shake.
			this.arms.xRot = -1.6F;
			this.arms.y += 1.3F - lift * 1.2F;
			this.arms.z -= 1.5F;
		} else if (lift > 0.0F) {
			this.arms.xRot -= lift * 0.9F;
			this.arms.y -= lift * 1.5F;
			this.head.xRot += lift * 0.25F;
		}
	}
}
