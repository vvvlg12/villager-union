package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.laws.CrackedBellLook;

import net.minecraft.client.renderer.blockentity.state.BellRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BellRenderState.class)
public abstract class BellRenderStateMixin implements CrackedBellLook {
	@Unique
	private boolean fairtrade$cracked;

	@Override
	public boolean fairtrade$cracked() {
		return this.fairtrade$cracked;
	}

	@Override
	public void fairtrade$setCracked(boolean cracked) {
		this.fairtrade$cracked = cracked;
	}
}
