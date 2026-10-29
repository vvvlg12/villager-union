package com.vvvlg.fairtrade.client.blueprint;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vvvlg.fairtrade.blueprint.BlueprintPlacement;

import java.util.List;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws the blueprint ghosts on 1.21.1: the same as 26.x's GhostDrawing (a frame round the layers shown, the missing
 * blocks see-through, red frames where something is in the way), straight into the level's buffers after the entities,
 * as the speech bubbles are (1.21.1 has no SubmitNodeCollector). Block models are 1.21.1's BakedModel: its quads go in
 * whole with putBulkData. The frames are vanilla's line boxes, of one width.
 */
public final class GhostDrawing {
	private static final float GHOST_ALPHA = 0x90 / 255.0F;
	private static final int GHOST_COLOR = 0x90FFFFFF;
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float[] FOLLOW_FRAME = {0xFF / 255.0F, 0xD3 / 255.0F, 0x4D / 255.0F};
	private static final float[] PLACED_FRAME = {0x6F / 255.0F, 0xC3 / 255.0F, 0xFF / 255.0F};
	private static final float[] WRONG_FRAME = {0xFF / 255.0F, 0x40 / 255.0F, 0x40 / 255.0F};
	/** Block models give their quads by a random number; the same one every time, so a block doesn't flicker. */
	private static final long SEED = 42L;

	private GhostDrawing() {
	}

	/** Draws the ghosts; the pose stack is relative to the camera, the buffers are the level's. */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Camera camera) {
		Level level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}

		for (BlueprintGhost ghost : BlueprintGhost.drawn(level)) {
			render(ghost, poseStack, buffers, camera.getPosition(), level);
		}

		SelectionFrame.drawn(level).ifPresent(frame -> {
			Vec3 at = camera.getPosition();
			BlockPos min = frame.min();
			BlockPos max = frame.max();
			int color = frame.color();
			LevelRenderer.renderLineBox(poseStack, buffers.getBuffer(RenderType.lines()), min.getX() - at.x, min.getY() - at.y, min.getZ() - at.z,
				max.getX() + 1 - at.x, max.getY() + 1 - at.y, max.getZ() + 1 - at.z,
				(color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, 1.0F);
		});
	}

	private static void render(BlueprintGhost ghost, PoseStack poseStack, MultiBufferSource buffers, Vec3 camera, Level level) {
		BlueprintPlacement placement = ghost.placement();
		BlockPos origin = ghost.origin();
		poseStack.pushPose();
		poseStack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
		float[] frame = ghost.following() ? FOLLOW_FRAME : PLACED_FRAME;
		LevelRenderer.renderLineBox(poseStack, buffers.getBuffer(RenderType.lines()), 0, ghost.shownBottom(), 0, placement.turnedWidth(),
			ghost.shownTop(), placement.turnedDepth(), frame[0], frame[1], frame[2], 1.0F);

		List<BlueprintGhost.Cell> shown = ghost.missingShown();
		if (!shown.isEmpty()) {
			VertexConsumer buffer = buffers.getBuffer(Sheets.translucentItemSheet());
			RandomSource random = RandomSource.create();
			for (BlueprintGhost.Cell cell : shown) {
				poseStack.pushPose();
				poseStack.translate(cell.pos().getX() - origin.getX(), cell.pos().getY() - origin.getY(), cell.pos().getZ() - origin.getZ());
				drawBlock(ghost, poseStack.last(), buffer, level, cell, random);
				poseStack.popPose();
			}
		}

		List<BlueprintGhost.Cell> wrong = ghost.wrongShown();
		if (!wrong.isEmpty()) {
			VertexConsumer lines = buffers.getBuffer(RenderType.lines());
			for (BlueprintGhost.Cell cell : wrong) {
				double x = cell.pos().getX() - origin.getX();
				double y = cell.pos().getY() - origin.getY();
				double z = cell.pos().getZ() - origin.getZ();
				LevelRenderer.renderLineBox(poseStack, lines, x, y, z, x + 1, y + 1, z + 1, WRONG_FRAME[0], WRONG_FRAME[1], WRONG_FRAME[2], 1.0F);
			}
		}

		poseStack.popPose();
	}

	/** One block of the ghost, see-through and evenly lit; faces against another ghost block or a solid one are left out. */
	private static void drawBlock(BlueprintGhost ghost, PoseStack.Pose pose, VertexConsumer buffer, Level level, BlueprintGhost.Cell cell,
		RandomSource random) {
		BlockState state = cell.state();
		BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
		if (empty(model, state, random)) {
			// Chests, beds, signs, banners: drawn by their own renderers, their models are empty. Their shape, in their particle texture.
			drawShape(pose, buffer, state, model.getParticleIcon());
			return;
		}

		int tint = mapColor(state, level, cell.pos());
		for (Direction side : Direction.values()) {
			BlockPos next = cell.pos().relative(side);
			if (ghost.hidesFace(next, cell.layer() + side.getStepY()) || level.getBlockState(next).isSolidRender(level, next)) {
				continue;
			}

			random.setSeed(SEED);
			for (BakedQuad quad : model.getQuads(state, side, random)) {
				quad(pose, buffer, quad, tint);
			}
		}

		random.setSeed(SEED);
		for (BakedQuad quad : model.getQuads(state, null, random)) {
			quad(pose, buffer, quad, tint);
		}
	}

	/** The block has no model of its own to draw (a chest): the ghost draws its shape instead. */
	public static boolean drawnAsShape(BlockState state) {
		return empty(Minecraft.getInstance().getBlockRenderer().getBlockModel(state), state, RandomSource.create());
	}

	private static boolean empty(BakedModel model, BlockState state, RandomSource random) {
		random.setSeed(SEED);
		if (!model.getQuads(state, null, random).isEmpty()) {
			return false;
		}

		for (Direction side : Direction.values()) {
			random.setSeed(SEED);
			if (!model.getQuads(state, side, random).isEmpty()) {
				return false;
			}
		}

		return true;
	}

	/** The block's shape, box by box, each face in the block's particle texture. */
	private static void drawShape(PoseStack.Pose pose, VertexConsumer buffer, BlockState state, TextureAtlasSprite sprite) {
		VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		List<AABB> boxes = shape.isEmpty() ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : shape.toAabbs();
		Matrix4f matrix = pose.pose();
		Vector3f position = new Vector3f();
		for (AABB box : boxes) {
			for (Direction side : Direction.values()) {
				Vector3f normal = pose.transformNormal(side.step(), new Vector3f());
				float[][] corners = corners(box, side);
				float[][] uvs = {{sprite.getU0(), sprite.getV1()}, {sprite.getU0(), sprite.getV0()}, {sprite.getU1(), sprite.getV0()}, {sprite.getU1(), sprite.getV1()}};
				for (int vertex = 0; vertex < 4; vertex++) {
					matrix.transformPosition(corners[vertex][0], corners[vertex][1], corners[vertex][2], position);
					buffer.addVertex(position.x(), position.y(), position.z(), GHOST_COLOR, uvs[vertex][0], uvs[vertex][1], OverlayTexture.NO_OVERLAY,
						FULL_BRIGHT, normal.x(), normal.y(), normal.z());
				}
			}
		}
	}

	/** The four corners of a box's face, counter-clockwise seen from outside. */
	private static float[][] corners(AABB box, Direction side) {
		float x0 = (float) box.minX;
		float y0 = (float) box.minY;
		float z0 = (float) box.minZ;
		float x1 = (float) box.maxX;
		float y1 = (float) box.maxY;
		float z1 = (float) box.maxZ;
		return switch (side) {
			case DOWN -> new float[][] {{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
			case UP -> new float[][] {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
			case NORTH -> new float[][] {{x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}};
			case SOUTH -> new float[][] {{x0, y0, z1}, {x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}};
			case WEST -> new float[][] {{x0, y0, z0}, {x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}};
			case EAST -> new float[][] {{x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}};
		};
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, BakedQuad quad, int tint) {
		// Tinted faces (grass, leaves, water) take the block's map color: close enough to the biome's for a ghost.
		int color = quad.isTinted() ? tint : 0xFFFFFF;
		buffer.putBulkData(pose, quad, (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, GHOST_ALPHA, FULL_BRIGHT,
			OverlayTexture.NO_OVERLAY);
	}

	private static int mapColor(BlockState state, Level level, BlockPos pos) {
		MapColor color = state.getMapColor(level, pos);
		return color == MapColor.NONE ? 0xFFFFFF : color.col;
	}
}
