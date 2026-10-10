package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;

/**
 * The village's gift to the player it thanks: a red bundle tied up, which a right-click unwraps into what the village put
 * in it (see {@link UnionMath#gift}). Vanilla items only, so it works with the mod's content off and on clients
 * without the mod.
 */
public final class ThanksGift {
	private static final String MARK = "fairtrade_gift";
	/** On the copy a giver holds up before it hands the gift over: only to look at. */
	private static final String SHOWN = "fairtrade_gift_shown";

	private ThanksGift() {
	}

	/** The gift from the giver of the village at the bell, with these things in it. */
	public static ItemStack item(Component giver, BlockPos bell, List<UnionMath.GiftItem> gift) {
		CompoundTag data = new CompoundTag();
		data.putString("items", UnionMath.writeGift(gift));
		ItemStack stack = wrapped(MARK, data);
		stack.set(DataComponents.ITEM_NAME, ServerText.tr("fairtrade.gift.name").withStyle(ChatFormatting.GOLD));
		List<Component> lore = new ArrayList<>();
		lore.add(ServerText.tr("fairtrade.gift.from", giver, bell.getX(), bell.getZ()).withStyle(ChatFormatting.GRAY));
		lore.add(ServerText.tr("fairtrade.gift.for").withStyle(ChatFormatting.GRAY));
		if (rare(gift)) {
			// A hint, not what it is.
			lore.add(ServerText.tr("fairtrade.gift.heavy").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
		}

		lore.add(ServerText.tr("fairtrade.gift.how").withStyle(ChatFormatting.DARK_GRAY));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	private static boolean rare(List<UnionMath.GiftItem> gift) {
		return gift.stream().anyMatch(item -> item.rarity() == UnionMath.Rarity.RARE);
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

	/** What is in the gift, or null if the stack isn't one. */
	private static @Nullable List<UnionMath.GiftItem> contents(ItemStack stack) {
		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null || !stack.is(Items.DYED_BUNDLE.red())) {
			return null;
		}

		Optional<CompoundTag> data = custom.copyTag().getCompound(MARK);
		if (data.isEmpty()) {
			return null;
		}

		String items = data.get().getStringOr("items", "");
		if (!items.isEmpty()) {
			return UnionMath.readGift(items);
		}

		// Wrapped before gifts held more: emeralds and a poppy.
		List<UnionMath.GiftItem> old = new ArrayList<>();
		int emeralds = data.get().getIntOr("emeralds", 0);
		if (emeralds > 0) {
			old.add(new UnionMath.GiftItem("minecraft:emerald", emeralds, UnionMath.Rarity.COMMON));
		}

		old.add(new UnionMath.GiftItem("minecraft:poppy", 1, UnionMath.Rarity.COMMON));
		return old;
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
		List<UnionMath.GiftItem> gift = player.isSpectator() ? null : contents(stack);
		if (gift == null) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			// Gone once unwrapped, in creative mode too.
			stack.shrink(1);
			List<Component> names = new ArrayList<>();
			for (UnionMath.GiftItem entry : gift) {
				Identifier id = Identifier.tryParse(entry.id());
				Optional<Item> item = id != null ? BuiltInRegistries.ITEM.getOptional(id) : Optional.empty();
				if (item.isEmpty()) {
					continue;
				}

				ItemStack inside = new ItemStack(item.get(), Math.min(entry.count(), item.get().getDefaultMaxStackSize()));
				names.add(inside.getCount() > 1 ? ServerText.tr("fairtrade.gift.item", inside.getHoverName(), inside.getCount()) : inside.getHoverName());
				give(serverLevel, serverPlayer, inside);
			}

			boolean rare = rare(gift);
			level.playSound(null, player.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 1.0F, 1.0F);
			serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getEyeY() - 0.3, player.getZ(), 12, 0.4, 0.3, 0.4, 0.0);
			if (rare) {
				level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.2F);
				serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getEyeY() - 0.3, player.getZ(), 30, 0.5, 0.5, 0.5, 0.3);
			}

			serverPlayer.sendSystemMessage(ServerText.tr(rare ? "fairtrade.gift.unwrapped_rare" : "fairtrade.gift.unwrapped",
				ComponentUtils.formatList(names, Component.literal(", "))).withStyle(rare ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GREEN));
		}

		return InteractionResult.SUCCESS;
	}
}
