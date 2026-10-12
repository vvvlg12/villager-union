package com.vvvlg.fairtrade.client.version;

import com.mojang.blaze3d.vertex.PoseStack;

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
}
