package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.fish.ChessTable3D;
import com.vvvlg.fairtrade.fish.ChessTableBlock;
import com.vvvlg.fairtrade.fish.ChessTableBlockEntity;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Draws the game on a chess table (1.21.1: renderers draw straight away). See the shared class. */
public class ChessTableRenderer implements BlockEntityRenderer<ChessTableBlockEntity> {
	public ChessTableRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public void render(ChessTableBlockEntity table, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
		BlockState block = table.getBlockState();
		Direction facing = block.hasProperty(ChessTableBlock.FACING) ? block.getValue(ChessTableBlock.FACING) : Direction.SOUTH;
		double time = table.getLevel() != null ? table.getLevel().getGameTime() + partialTick : 0.0;
		double slid = table.movedAt() < 0 ? 1.0 : Math.max(0.0, Math.min(1.0, (time - table.movedAt()) / ChessTable3D.SLIDE_TICKS));
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.mulPose(Axis.YP.rotationDegrees(-ChessTable3D.turn(facing)));
		poseStack.translate(-0.5F, 0.0F, -0.5F);
		ChessTable3D.draw(poseStack.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(ChessTable3D.TEXTURE)), table.board(), table.lastMove(), slid, light);
		poseStack.popPose();
	}
}
