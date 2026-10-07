package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.crafting.BlowPose;

import net.minecraft.client.renderer.entity.state.VillagerRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(VillagerRenderState.class)
public abstract class VillagerRenderStateMixin implements BlowPose {
	@Unique
	private float fairtrade$lift;

	@Unique
	private boolean fairtrade$placard;

	@Override
	public float fairtrade$lift() {
		return this.fairtrade$lift;
	}

	@Override
	public void fairtrade$setLift(float lift) {
		this.fairtrade$lift = lift;
	}

	@Override
	public boolean fairtrade$placard() {
		return this.fairtrade$placard;
	}

	@Override
	public void fairtrade$setPlacard(boolean placard) {
		this.fairtrade$placard = placard;
	}
}
