package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * The village's gift to the player it thanks: a red bundle tied up, which a right-click unwraps into emeralds and a
 * poppy. Vanilla items only, so it works with the mod's content off and on clients without the mod.
 */
public final class ThanksGift {
	private static final String MARK = "fairtrade_gift";
	/** On the copy a giver holds up before it hands the gift over: only to look at. */
	private static final String SHOWN = "fairtrade_gift_shown";

	private ThanksGift() {
	}

	/** The gift from the giver of the village at the bell, with this many emeralds in it. */
	public static ItemStack item(Component giver, BlockPos bell, int emeralds) {
		CompoundTag data = new CompoundTag();
		data.putInt("emeralds", Math.max(0, emeralds));
		ItemStack stack = wrapped(MARK, data);
		stack.set(DataComponents.ITEM_NAME, ServerText.tr("fairtrade.gift.name").withStyle(ChatFormatting.GOLD));
		stack.set(DataComponents.LORE, new ItemLore(List.of(
			ServerText.tr("fairtrade.gift.from", giver, bell.getX(), bell.getZ()).withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.gift.for").withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.gift.how").withStyle(ChatFormatting.DARK_GRAY)
		)));
		return stack;
	}

	/** What the giver holds up before handing the gift over. */
	public static ItemStack shown() {
		return wrapped(SHOWN, new CompoundTag());
	}

	/** Whether the stack is the copy a giver holds up. */
	public static boolean isShown(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().contains(SHOWN);
	}

	private static ItemStack wrapped(String mark, CompoundTag data) {
		ItemStack stack = new ItemStack(Items.DYED_BUNDLE.red());
		// Not a bundle to put things in: what is inside is the gift's own.
		stack.remove(DataComponents.BUNDLE_CONTENTS);
		CompoundTag tag = new CompoundTag();
		tag.put(mark, data);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	/** Emeralds in the gift, or -1 if the stack isn't one. */
	private static int emeralds(ItemStack stack) {
		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null || !stack.is(Items.DYED_BUNDLE.red())) {
			return -1;
		}

		return custom.copyTag().getCompound(MARK).map(data -> Math.max(0, data.getIntOr("emeralds", 0))).orElse(-1);
	}

	/** Puts the stack into the player's inventory, at their feet if it is full. */
	static void give(ServerLevel level, ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) {
			level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack));
		}
	}

	/** A right-click with the gift in hand unwraps it. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		int emeralds = player.isSpectator() ? -1 : emeralds(stack);
		if (emeralds < 0) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			// Gone once unwrapped, in creative mode too.
			stack.shrink(1);
			List<ItemStack> inside = new ArrayList<>();
			if (emeralds > 0) {
				inside.add(new ItemStack(Items.EMERALD, emeralds));
			}

			inside.add(new ItemStack(Items.POPPY));
			for (ItemStack item : inside) {
				give(serverLevel, serverPlayer, item);
			}

			level.playSound(null, player.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 1.0F, 1.0F);
			serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getEyeY() - 0.3, player.getZ(), 12, 0.4, 0.3, 0.4, 0.0);
			serverPlayer.sendOverlayMessage((emeralds > 0 ? ServerText.tr("fairtrade.gift.unwrapped", emeralds) : ServerText.tr("fairtrade.gift.unwrapped_poppy"))
				.withStyle(ChatFormatting.GREEN));
		}

		return InteractionResult.SUCCESS;
	}
}
