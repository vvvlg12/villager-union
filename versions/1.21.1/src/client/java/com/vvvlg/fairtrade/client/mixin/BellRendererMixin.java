package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.laws.CrackedBellLook;
import com.vvvlg.fairtrade.laws.CrackedBell;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BellRenderer;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A cracked bell (see {@link CrackedBell}) gets its cracks drawn over the body, swinging with it. 1.21.1 draws the
 * block entity straight from it, without a render state.
 */
@Mixin(BellRenderer.class)
public abstract class BellRendererMixin {
	@Shadow
	@Final
	private ModelPart bellBody;

	@Inject(method = "render(Lnet/minecraft/world/level/block/entity/BellBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
		at = @At("TAIL"))
	private void fairtrade$drawCracks(BellBlockEntity bell, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay,
		CallbackInfo ci) {
		if (CrackedBell.is(bell)) {
			// The body keeps the swing the bell was just drawn with; pulled a little towards the eye, so the cracks lie on it.
			this.bellBody.render(poseStack, buffers.getBuffer(RenderType.entityCutoutNoCullZOffset(CrackedBellLook.CRACKS)), light, overlay);
		}
	}
}
