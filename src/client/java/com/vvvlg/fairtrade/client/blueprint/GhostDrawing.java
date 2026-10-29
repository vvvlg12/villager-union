package com.vvvlg.fairtrade.client.blueprint;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vvvlg.fairtrade.blueprint.BlueprintPlacement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Draws the blueprint ghosts ({@link BlueprintGhost}): a frame round the layers shown, the missing blocks see-through,
 * red frames where something is in the way. Apart from the ghost because it is all render API: 1.21.1 has its own
 * file of it.
 */
public final class GhostDrawing {
	private static final int GHOST_COLOR = ARGB.color(0x90, 0xFF, 0xFF, 0xFF);
	private static final int FOLLOW_FRAME = ARGB.color(0xFF, 0xFF, 0xD3, 0x4D);
	private static final int PLACED_FRAME = ARGB.color(0xFF, 0x6F, 0xC3, 0xFF);
	private static final int WRONG_FRAME = ARGB.color(0xFF, 0xFF, 0x40, 0x40);
	/** Each ghost's block models, collected once; gone with the ghost. */
	private static final Map<BlueprintGhost, Map<BlockState, List<BlockStateModelPart>>> MODELS = new WeakHashMap<>();

	private GhostDrawing() {
	}

	/** Adds the ghosts to the frame; the pose stack is relative to the camera. */
	public static void submit(SubmitNodeCollector collector, PoseStack poseStack, Vec3 camera) {
		Level level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}

		for (BlueprintGhost ghost : BlueprintGhost.drawn(level)) {
			submit(ghost, collector, poseStack, camera, level);
		}

		SelectionFrame.drawn(level).ifPresent(frame -> {
			BlockPos min = frame.min();
			BlockPos max = frame.max();
			poseStack.pushPose();
			poseStack.translate(min.getX() - camera.x, min.getY() - camera.y, min.getZ() - camera.z);
			VoxelShape box = Shapes.create(0, 0, 0, max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
			collector.submitShapeOutline(poseStack, box, RenderTypes.lines(), frame.color(), 3.0F, false);
			poseStack.popPose();
		});
	}

	private static void submit(BlueprintGhost ghost, SubmitNodeCollector collector, PoseStack poseStack, Vec3 camera, Level level) {
		BlueprintPlacement placement = ghost.placement();
		BlockPos origin = ghost.origin();
		poseStack.pushPose();
		poseStack.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
		VoxelShape frame = Shapes.create(0, ghost.shownBottom(), 0, placement.turnedWidth(), ghost.shownTop(), placement.turnedDepth());
		collector.submitShapeOutline(poseStack, frame, RenderTypes.lines(), ghost.following() ? FOLLOW_FRAME : PLACED_FRAME, 2.5F, false);

		List<BlueprintGhost.Cell> shown = ghost.missingShown();
		if (!shown.isEmpty()) {
			collector.submitCustomGeometry(poseStack, Sheets.translucentBlockItemSheet(), (pose, buffer) -> {
				for (BlueprintGhost.Cell cell : shown) {
					drawBlock(ghost, pose, buffer, level, cell, cell.pos().getX() - origin.getX(), cell.pos().getY() - origin.getY(),
						cell.pos().getZ() - origin.getZ());
				}
			});
		}

		for (BlueprintGhost.Cell cell : ghost.wrongShown()) {
			poseStack.pushPose();
			poseStack.translate(cell.pos().getX() - origin.getX(), cell.pos().getY() - origin.getY(), cell.pos().getZ() - origin.getZ());
			collector.submitShapeOutline(poseStack, Shapes.block(), RenderTypes.lines(), WRONG_FRAME, 3.0F, false);
			poseStack.popPose();
		}

		poseStack.popPose();
	}

	/** One block of the ghost, see-through and evenly lit; faces against another ghost block or a solid one are left out. */
	private static void drawBlock(BlueprintGhost ghost, PoseStack.Pose pose, VertexConsumer buffer, Level level, BlueprintGhost.Cell cell,
		float x, float y, float z) {
		List<BlockStateModelPart> parts = MODELS.computeIfAbsent(ghost, key -> new HashMap<>()).computeIfAbsent(cell.state(), state -> {
			BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
			List<BlockStateModelPart> collected = new ArrayList<>();
			model.collectParts(RandomSource.create(42L), collected);
			return collected;
		});
		int tint = 0xFF000000 | mapColor(cell.state(), level, cell.pos());
		if (parts.stream().allMatch(GhostDrawing::empty)) {
			// Chests, beds, signs, banners: drawn by their own renderers, their models are empty. Their shape, in their particle texture.
			drawShape(pose, buffer, cell.state(), x, y, z);
			return;
		}

		for (BlockStateModelPart part : parts) {
			for (Direction side : Direction.values()) {
				BlockPos next = cell.pos().relative(side);
				if (ghost.hidesFace(next, cell.layer() + side.getStepY()) || level.getBlockState(next).isSolidRender()) {
					continue;
				}

				for (BakedQuad quad : part.getQuads(side)) {
					quad(pose, buffer, quad, x, y, z, tint);
				}
			}

			for (BakedQuad quad : part.getQuads(null)) {
				quad(pose, buffer, quad, x, y, z, tint);
			}
		}
	}

	/** The block has no model of its own to draw (a chest): the ghost draws its shape instead. For tests too. */
	public static boolean drawnAsShape(BlockState state) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(42L), parts);
		return parts.stream().allMatch(GhostDrawing::empty);
	}

	private static boolean empty(BlockStateModelPart part) {
		if (!part.getQuads(null).isEmpty()) {
			return false;
		}

		for (Direction side : Direction.values()) {
			if (!part.getQuads(side).isEmpty()) {
				return false;
			}
		}

		return true;
	}

	/** The block's shape, box by box, each face in the block's particle texture. */
	private static void drawShape(PoseStack.Pose pose, VertexConsumer buffer, BlockState state, float x, float y, float z) {
		TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite();
		VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		List<AABB> boxes = shape.isEmpty() ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : shape.toAabbs();
		Matrix4f matrix = pose.pose();
		Vector3f position = new Vector3f();
		for (AABB box : boxes) {
			for (Direction side : Direction.values()) {
				Vector3f normal = pose.transformNormal(side.getUnitVec3f(), new Vector3f());
				float[][] corners = corners(box, side);
				float[][] uvs = {{sprite.getU0(), sprite.getV1()}, {sprite.getU0(), sprite.getV0()}, {sprite.getU1(), sprite.getV0()}, {sprite.getU1(), sprite.getV1()}};
				for (int vertex = 0; vertex < 4; vertex++) {
					matrix.transformPosition(corners[vertex][0] + x, corners[vertex][1] + y, corners[vertex][2] + z, position);
					buffer.addVertex(position.x(), position.y(), position.z(), GHOST_COLOR, uvs[vertex][0], uvs[vertex][1], OverlayTexture.NO_OVERLAY,
						LightCoordsUtil.FULL_BRIGHT, normal.x(), normal.y(), normal.z());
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

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, BakedQuad quad, float x, float y, float z, int tint) {
		// Tinted faces (grass, leaves, water) take the block's map color: close enough to the biome's for a ghost.
		int color = quad.materialInfo().isTinted() ? ARGB.multiply(GHOST_COLOR, tint) : GHOST_COLOR;
		Matrix4f matrix = pose.pose();
		Vector3f normal = pose.transformNormal(quad.direction().getUnitVec3f(), new Vector3f());
		Vector3f position = new Vector3f();
		for (int vertex = 0; vertex < 4; vertex++) {
			Vector3fc corner = quad.position(vertex);
			matrix.transformPosition(corner.x() + x, corner.y() + y, corner.z() + z, position);
			long uv = quad.packedUV(vertex);
			buffer.addVertex(position.x(), position.y(), position.z(), color, UVPair.unpackU(uv), UVPair.unpackV(uv), OverlayTexture.NO_OVERLAY,
				LightCoordsUtil.FULL_BRIGHT, normal.x(), normal.y(), normal.z());
		}
	}

	private static int mapColor(BlockState state, Level level, BlockPos pos) {
		MapColor color = state.getMapColor(level, pos);
		return color == MapColor.NONE ? 0xFFFFFF : color.col;
	}
}
