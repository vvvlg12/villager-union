package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.fish.FishKind;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;

/**
 * The plain (crafted) singing fish: the game's own fish, its swimming model and texture from the player's game (nothing
 * of Mojang's is in the mod), hung on the plaque side on, head to the left. While it sings it turns out from the board
 * and flops, shakes its head in time with the notes and beats its tail; a pufferfish puffs up in the chorus as it does
 * when scared, through its three sizes. Each game version's renderer draws the layers this gives; this part they share.
 */
public final class VanillaFish {
	/** How far the body stirs on the board (it stays on it), rolls as it flops, its head shakes and turns out and its tail beats, in degrees. */
	private static final float TURN = 5.0F;
	private static final float ROLL = 2.0F;
	private static final float SHAKE = 18.0F;
	private static final float HEAD_OUT = 26.0F;
	private static final float BEAT = 35.0F;
	/** The fish's middle on the plaque, in sixteenths, and the board's face. */
	private static final float MIDDLE_X = 8.0F;
	private static final float MIDDLE_Y = 8.75F;
	private static final float BOARD = 14.5F;
	/** A tropical fish's look by the plaque's place: a pattern of the six and two colours, as the game's own fish have. */
	private static final int[] COLORS = {0xFFF9FFFE, 0xFFF9801D, 0xFFC74EBD, 0xFF3AB3DA, 0xFFFED83D, 0xFF80C71F, 0xFFF38BAA, 0xFF474F52,
		0xFF9D9D97, 0xFF169C9C, 0xFF8932B8, 0xFF3C44AA, 0xFF835432, 0xFF5E7C16, 0xFFB02E26, 0xFF1D1D21};
	/** Its body is a bright one of them. */
	private static final int[] BRIGHT = {0xFFF9FFFE, 0xFFF9801D, 0xFFC74EBD, 0xFF3AB3DA, 0xFFFED83D, 0xFF80C71F, 0xFFF38BAA, 0xFF169C9C};

	/** One textured model to draw, tinted. */
	public record Layer(ModelPart root, Identifier texture, int color) {
	}

	/**
	 * A fish model on the plaque.
	 *
	 * @param layers    what to draw
	 * @param middleZ   the model's middle along its length, in its pixels
	 * @param middleY   the model's middle in height
	 * @param halfWidth half its thickness (side to side)
	 * @param scale     how big it is drawn on the plaque
	 * @param head      the parts that shake with the notes
	 * @param tail      the part that beats
	 */
	public record Model(List<Layer> layers, float middleZ, float middleY, float halfWidth, float scale, List<String> head, String tail) {
	}

	private final Model cod;
	private final Model salmon;
	private final ModelPart tropicalBody;
	private final ModelPart tropicalPattern;
	private final Model pufferSmall;
	private final Model pufferMid;
	private final Model pufferBig;

	public VanillaFish(Function<ModelLayerLocation, ModelPart> bake) {
		this.cod = new Model(List.of(new Layer(bake.apply(ModelLayers.COD), texture("cod"), -1)), 2.2F, 22.0F, 1.0F, 0.75F,
			List.of("head", "nose"), "tail_fin");
		this.salmon = new Model(List.of(new Layer(bake.apply(ModelLayers.SALMON), texture("salmon"), -1)), 0.2F, 20.0F, 1.5F, 0.5F,
			List.of("head"), "body_back");
		this.tropicalBody = bake.apply(ModelLayers.TROPICAL_FISH_SMALL);
		this.tropicalPattern = bake.apply(ModelLayers.TROPICAL_FISH_SMALL_PATTERN);
		ModelPart puffer = bake.apply(ModelLayers.PUFFERFISH_SMALL);
		this.pufferSmall = new Model(List.of(new Layer(puffer, texture("pufferfish"), -1)), 1.0F, 22.0F, 1.5F, 1.6F, List.of(), "");
		this.pufferMid = new Model(List.of(new Layer(bake.apply(ModelLayers.PUFFERFISH_MEDIUM), texture("pufferfish"), -1)), 0.5F, 19.5F,
			2.5F, 1.1F, List.of(), "");
		this.pufferBig = new Model(List.of(new Layer(bake.apply(ModelLayers.PUFFERFISH_BIG), texture("pufferfish"), -1)), 0.5F, 18.0F,
			4.0F, 0.8F, List.of(), "");
	}

	private static Identifier texture(String name) {
		return Identifier.withDefaultNamespace("textures/entity/fish/" + name + ".png");
	}

	/** The model of a kind of plain fish now: a pufferfish's by how puffed up it is; a tropical fish's look by its place. */
	public Model model(FishKind kind, float puff, long place) {
		return switch (kind) {
			case SALMON -> this.salmon;
			case TROPICAL -> {
				int look = (int) Math.floorMod(place * 31L + 7L, 6L * BRIGHT.length * COLORS.length);
				int pattern = look % 6 + 1;
				int body = BRIGHT[look / 6 % BRIGHT.length];
				int stripes = COLORS[look / 6 / BRIGHT.length % COLORS.length];
				yield new Model(List.of(new Layer(this.tropicalBody, texture("tropical_a"), body),
					new Layer(this.tropicalPattern, texture("tropical_a_pattern_" + pattern), stripes)), 3.0F, 22.0F, 1.0F, 0.9F, List.of(), "tail");
			}
			case PUFFERFISH -> puff < 0.34F ? this.pufferSmall : puff < 0.67F ? this.pufferMid : this.pufferBig;
			default -> this.cod;
		};
	}

	/**
	 * Hangs the fish on the plaque (the pose stack at the block's corner, turned the plaque's way), turned out and rolled
	 * as the pose says. {@code rotate} turns the pose stack (versions do that differently).
	 */
	public static void place(PoseStack poseStack, BiConsumer<PoseStack, Quaternionf> rotate, Model model, FishPose pose) {
		float tailX = MIDDLE_X + 6.0F;
		poseStack.translate(tailX / 16.0F, 0.0F, BOARD / 16.0F);
		rotate.accept(poseStack, Axis.YP.rotationDegrees(-pose.turn() * TURN));
		poseStack.translate(-tailX / 16.0F, 0.0F, -BOARD / 16.0F);
		float depth = BOARD - model.halfWidth() * model.scale() - 0.05F;
		poseStack.translate(MIDDLE_X / 16.0F, MIDDLE_Y / 16.0F, depth / 16.0F);
		rotate.accept(poseStack, Axis.ZP.rotationDegrees(pose.tail() * ROLL));
		// Side on, head to the left: the model swims towards its -Z, its up is -Y.
		rotate.accept(poseStack, Axis.YP.rotationDegrees(-90.0F));
		poseStack.scale(-model.scale(), -model.scale(), model.scale());
		poseStack.translate(0.0F, -model.middleY() / 16.0F, -model.middleZ() / 16.0F);
	}

	/** Sets the moving parts of every layer for this moment: the head shakes with the notes, the tail beats outwards. */
	public static void pose(Model model, FishPose pose, double time) {
		// Out from the board (the model's +x is out), never into it: turned out while it sings, shaking further with the notes.
		float shake = (float) -Math.toRadians(pose.turn() * HEAD_OUT + pose.jaw() * SHAKE * (0.5 + 0.5 * Math.sin(time * 1.3)));
		float beat = (float) Math.toRadians(Math.abs(pose.tail()) * BEAT);
		for (Layer layer : model.layers()) {
			ModelPart root = layer.root();
			for (String name : model.head()) {
				if (root.hasChild(name)) {
					ModelPart head = root.getChild(name);
					head.resetPose();
					head.yRot = shake;
					// The nose sits ahead of the head's pivot: it goes round with it.
					if (name.equals("nose")) {
						float reach = -3.0F;
						head.x += reach * (float) Math.sin(shake);
						head.z += reach * ((float) Math.cos(shake) - 1.0F);
					}
				}
			}

			if (!model.tail().isEmpty() && root.hasChild(model.tail())) {
				ModelPart tail = root.getChild(model.tail());
				tail.resetPose();
				tail.yRot = beat;
			}
		}
	}
}
