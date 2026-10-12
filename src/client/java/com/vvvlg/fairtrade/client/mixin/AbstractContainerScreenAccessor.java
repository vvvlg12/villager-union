package com.vvvlg.fairtrade.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int fairtrade$getLeftPos();

	@Accessor("topPos")
	int fairtrade$getTopPos();

	@Accessor("imageWidth")
	int fairtrade$getImageWidth();

	@Accessor("imageHeight")
	int fairtrade$getImageHeight();
}
