package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.crafting.WorkBlows;
import com.vvvlg.fairtrade.union.RallyBehavior;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;

/**
 * 1.21.1's villager model gets the villager itself, not a render state (no VillagerRendererMixin or
 * VillagerRenderStateMixin here). It has no field for the arms and never sets their pose, and one model draws every
 * villager: so the arms go back to their pose first each time.
 */
@Mixin(VillagerModel.class)
public abstract class VillagerModelMixin {
	@Shadow
	@Final
	private ModelPart root;

	@Shadow
	@Final
	private ModelPart head;

	// A blow at the work: the crossed arms, and what they hold, swing up and come down; the head nods with them.
	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", at = @At("TAIL"))
	private void fairtrade$blow(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw, float headPitch,
		CallbackInfo ci) {
		ModelPart arms = this.root.getChild("arms");
		arms.resetPose();
		if (!(entity instanceof Villager villager)) {
			return;
		}

		// ageInTicks is the tick count with the frame's part of a tick.
		float lift = WorkBlows.lift(villager, ageInTicks - villager.tickCount);
		boolean placard = RallyBehavior.isPlacard(villager.getMainHandItem());
		if (placard && villager.isBaby()) {
			// A child's flag (CrossedArmsItemLayerMixin): it holds it in its crossed arms as they are.
			return;
		} else if (placard) {
			// A placard up over its head (CrossedArmsItemLayerMixin puts it there): the crossed arms stick out at the chest,
			// gripping the foot of the stick in front of the nose, and push it up with each shake. Low and forward enough
			// that they pass under the nose even at the top of a shake.
			arms.xRot = -1.6F;
			arms.y += 1.3F - lift * 1.2F;
			arms.z -= 1.5F;
		} else if (lift > 0.0F) {
			arms.xRot -= lift * 0.9F;
			arms.y -= lift * 1.5F;
			this.head.xRot += lift * 0.25F;
		}
	}
}
