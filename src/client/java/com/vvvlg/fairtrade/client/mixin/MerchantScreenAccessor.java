package com.vvvlg.fairtrade.client.mixin;

import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantScreen.class)
public interface MerchantScreenAccessor {
	/** How many offers the list is scrolled past: the top row shows the offer at this index. */
	@Accessor("scrollOff")
	int fairtrade$getScrollOff();
}
