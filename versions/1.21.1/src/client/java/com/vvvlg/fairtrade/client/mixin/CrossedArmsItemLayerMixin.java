package com.vvvlg.fairtrade.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vvvlg.fairtrade.client.crafting.WorkBlows;
import com.vvvlg.fairtrade.union.RallyBehavior;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.SkullModel;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;

/**
 * 1.21.1's layer gets the villager itself, not a render state, and draws what it holds in one method: this replaces
 * that method for a placard instead of only its translation, as 26.x's mixin does, and draws the culprit's face on the
 * board, which 26.x's item model draws (a player head, flattened, between the board and the no sign).
 */
@Mixin(CrossedArmsItemLayer.class)
public abstract class CrossedArmsItemLayerMixin {
	/**
	 * Where the placard goes, in blocks from the model's origin at the neck (its y grows downwards, -z is forward), on top
	 * of the model's ground transform (half size): the foot of the stick in the hands at the chest, the board above the
	 * eyes; in front of the nose (it reaches 6 pixels out), so neither goes through it.
	 */
	@Unique
	private static final float PLACARD_Y = -0.15F;
	@Unique
	private static final float PLACARD_Z = -0.45F;
	@Unique
	private static final float PLACARD_SCALE = 1.36F;
	/**
	 * A child's flag. 1.21.1's child is the grown-up model at half size, so this is in the grown-up model's pixels: the
	 * foot of the stick in its crossed arms (about 6 pixels down, 4 forward), the stick up beside its head.
	 */
	@Unique
	private static final float FLAG_X = 5.0F / 16.0F;
	@Unique
	private static final float FLAG_Y = 3.2F / 16.0F;
	@Unique
	private static final float FLAG_Z = -4.5F / 16.0F;
	@Unique
	private static final float FLAG_SCALE = 1.3F;
	/** The culprit's face on the board, as 26.x's item model places its player head (placard.json, "culprit"). */
	@Unique
	private static final float FACE_Y = 1.21875F;
	@Unique
	private static final float FACE_Z = 0.6125F;
	@Unique
	private static final float FACE_DEPTH = 0.05F;

	/**
	 * A held item on the arms: the arms' rest tilt (VillagerModel, -0.75 round x) turned back, then from their pivot (3
	 * pixels down, 1 forward) to vanilla's fixed point (0.4 down, 0.4 forward).
	 */
	@Unique
	private static final float ARMS_TILT = 0.75F;
	@Unique
	private static final float ARMS_ITEM_Y = 0.4F - 3.0F / 16.0F;
	@Unique
	private static final float ARMS_ITEM_Z = -0.4F + 1.0F / 16.0F;

	@Unique
	private static SkullModelBase fairtrade$head;

	@Shadow
	@Final
	private ItemInHandRenderer itemInHandRenderer;

	// A rallying villager holds its placard up over its head rather than in front of its crossed arms: upright, facing
	// the way the villager looks, bobbing up with each shake. A child holds up its flag.
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At("HEAD"), cancellable = true)
	private void fairtrade$placardUp(PoseStack poseStack, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing,
		float limbSwingAmount, float partialTicks, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
		ItemStack stack = entity.getItemBySlot(EquipmentSlot.MAINHAND);
		if (!(entity instanceof Villager villager) || !RallyBehavior.isPlacard(stack)) {
			return;
		}

		float scale = villager.isBaby() ? FLAG_SCALE : PLACARD_SCALE;
		poseStack.pushPose();
		if (villager.isBaby()) {
			poseStack.translate(FLAG_X, FLAG_Y, FLAG_Z);
		} else {
			poseStack.translate(0.0F, PLACARD_Y - WorkBlows.lift(villager, partialTicks) * 0.075F, PLACARD_Z);
		}

		// Turned half round the x axis, as vanilla turns what villagers hold, and made bigger.
		poseStack.scale(scale, -scale, -scale);
		this.itemInHandRenderer.renderItem(villager, stack, ItemDisplayContext.GROUND, false, poseStack, buffers, light);
		ResolvableProfile face = stack.get(DataComponents.PROFILE);
		if (face != null) {
			fairtrade$face(villager, stack, face, poseStack, buffers, light);
		}

		poseStack.popPose();
		ci.cancel();
	}

	// What a villager holds in its crossed arms rises with them at a blow (VillagerModelMixin), as 26.x's layer puts it
	// on the arms: 1.21.1's puts it at a fixed point. At rest the arms' own place and tilt, undone, give that same point.
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At("HEAD"), cancellable = true)
	private void fairtrade$followArms(PoseStack poseStack, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing,
		float limbSwingAmount, float partialTicks, float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
		ItemStack stack = entity.getItemBySlot(EquipmentSlot.MAINHAND);
		if (!(entity instanceof Villager villager) || stack.isEmpty() || RallyBehavior.isPlacard(stack)
			|| !(((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof VillagerModel<?> model)) {
			return;
		}

		poseStack.pushPose();
		model.root().getChild("arms").translateAndRotate(poseStack);
		poseStack.mulPose(Axis.XP.rotation(ARMS_TILT));
		poseStack.translate(0.0F, ARMS_ITEM_Y, ARMS_ITEM_Z);
		poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
		this.itemInHandRenderer.renderItem(villager, stack, ItemDisplayContext.GROUND, false, poseStack, buffers, light);
		poseStack.popPose();
		ci.cancel();
	}

	/**
	 * The culprit's head, flattened onto the board: in the item model's space (its ground transform, then its corner at
	 * the origin, as the item renderer does), then as 26.x's composite model places its player head.
	 */
	@Unique
	private static void fairtrade$face(Villager villager, ItemStack stack, ResolvableProfile face, PoseStack poseStack, MultiBufferSource buffers,
		int light) {
		Minecraft minecraft = Minecraft.getInstance();
		if (fairtrade$head == null) {
			fairtrade$head = new SkullModel(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER_HEAD));
		}

		BakedModel model = minecraft.getItemRenderer().getModel(stack, villager.level(), villager, villager.getId());
		poseStack.pushPose();
		model.getTransforms().getTransform(ItemDisplayContext.GROUND).apply(false, poseStack);
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		poseStack.translate(0.5F, FACE_Y, FACE_Z);
		poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
		poseStack.scale(1.0F, 1.0F, FACE_DEPTH);
		// The model as it is, as 26.x's skull special renderer draws it: SkullBlockRenderer.renderSkull would move it half a
		// block sideways and turn it over, for a block's head.
		fairtrade$head.setupAnim(0.0F, 0.0F, 0.0F);
		fairtrade$head.renderToBuffer(poseStack, buffers.getBuffer(SkullBlockRenderer.getRenderType(SkullBlock.Types.PLAYER, face)), light,
			OverlayTexture.NO_OVERLAY);
		poseStack.popPose();
	}
}
