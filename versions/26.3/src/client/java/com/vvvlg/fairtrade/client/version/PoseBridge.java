package com.vvvlg.fairtrade.client.version;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Client calls that differ between the Minecraft versions; every version has its own copy (this one is for 26.3). */
public final class PoseBridge {
	private PoseBridge() {
	}

	/** Turns the pose by a rotation: 26.3's PoseStack takes matrices, not quaternions. */
	public static void rotate(PoseStack poseStack, Quaternionf rotation) {
		poseStack.mulPose(new Matrix4f().rotation(rotation));
	}

	/**
	 * Draws the model once more in this render type, untinted and without a glow outline (the last int is the outline
	 * colour; 26.3's collector takes none).
	 */
	public static <S> void submitModel(SubmitNodeCollector collector, Model<? super S> model, S state, PoseStack poseStack,
		RenderType type, int light) {
		collector.submitModel(model, state, poseStack, type, light, OverlayTexture.NO_OVERLAY, 0);
	}
}
