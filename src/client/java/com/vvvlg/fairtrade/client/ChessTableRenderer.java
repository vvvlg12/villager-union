package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.fish.ChessTable3D;
import com.vvvlg.fairtrade.client.version.PoseBridge;
import com.vvvlg.fairtrade.core.ChessBoard;
import com.vvvlg.fairtrade.fish.ChessTableBlock;
import com.vvvlg.fairtrade.fish.ChessTableBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws the game on a chess table: its pieces, the last move's piece sliding in (see {@link ChessTable3D}). */
public class ChessTableRenderer implements BlockEntityRenderer<ChessTableBlockEntity, ChessTableRenderer.State> {
	public static class State extends BlockEntityRenderState {
		Direction facing = Direction.SOUTH;
		ChessBoard board = ChessBoard.start();
		int lastMove = -1;
		double slid = 1.0;
	}

	public ChessTableRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(ChessTableBlockEntity table, State state, float partialTicks, Vec3 cameraPosition,
		ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(table, state, partialTicks, cameraPosition, breakProgress);
		BlockState block = table.getBlockState();
		state.facing = block.hasProperty(ChessTableBlock.FACING) ? block.getValue(ChessTableBlock.FACING) : Direction.SOUTH;
		state.board = table.board();
		state.lastMove = table.lastMove();
		double time = table.getLevel() != null ? table.getLevel().getGameTime() + partialTicks : 0.0;
		state.slid = table.movedAt() < 0 ? 1.0 : Math.max(0.0, Math.min(1.0, (time - table.movedAt()) / ChessTable3D.SLIDE_TICKS));
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		PoseBridge.rotate(poseStack, Axis.YP.rotationDegrees(-ChessTable3D.turn(state.facing)));
		poseStack.translate(-0.5F, 0.0F, -0.5F);
		ChessBoard board = state.board;
		int lastMove = state.lastMove;
		double slid = state.slid;
		int light = state.lightCoords;
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ChessTable3D.TEXTURE), (pose, out) -> ChessTable3D.draw(pose, out, board, lastMove, slid, light));
		poseStack.popPose();
	}
}
