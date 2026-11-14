package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jspecify.annotations.Nullable;

/**
 * A bell carries its village with it: broken (by a player, an explosion, anything that drops it), the bell item keeps
 * the village's laws, its owner and council, and what the union holds against players; put down again, the new bell
 * has them. A village can be moved without starting over, and breaking the bell no longer wipes the slate.
 *
 * <p>Kept in the item's custom data (a vanilla component, so players without the mod see a plain bell), under
 * {@value #KEY}, with a format number for later changes.
 */
public final class BellMemory {
	static final String KEY = "fairtrade_village";
	/** The layout of what the item keeps; raise it and read the old one when the layout changes. */
	static final int FORMAT = 1;

	private BellMemory() {
	}

	/** One piece of a village a bell keeps. */
	private record Carried<T>(String name, Attachment<T> attachment, Codec<T> codec) {
		void save(BellBlockEntity bell, DynamicOps<Tag> ops, CompoundTag into) {
			T value = this.attachment.get(bell);
			if (value != null) {
				this.codec.encodeStart(ops, value).ifSuccess(tag -> into.put(this.name, tag))
					.ifError(error -> FairTrade.LOGGER.warn("Couldn't keep the bell's {}: {}", this.name, error.message()));
			}
		}

		void load(BellBlockEntity bell, DynamicOps<Tag> ops, CompoundTag from) {
			Tag tag = from.get(this.name);
			if (tag != null) {
				this.codec.parse(ops, tag).ifSuccess(value -> this.attachment.set(bell, value))
					.ifError(error -> FairTrade.LOGGER.warn("Couldn't read the bell's {}: {}", this.name, error.message()));
			}
		}
	}

	private static List<Carried<?>> carried() {
		return List.of(
			new Carried<>("laws", Laws.VILLAGE_LAWS, VillageLaws.CODEC),
			new Carried<>("union", Union.STATE, UnionState.CODEC)
		);
	}

	public static boolean enabled() {
		return ConfigManager.get().enabled && ConfigManager.get().laws.bellRemembersVillage;
	}

	/** A bell broke and drops these: the bell among them remembers the village. */
	public static void dropped(@Nullable BlockEntity blockEntity, ServerLevel level, List<ItemStack> drops) {
		if (!enabled() || !(blockEntity instanceof BellBlockEntity bell)) {
			return;
		}

		VillageLaws laws = Laws.VILLAGE_LAWS.get(bell);
		UnionState union = Union.STATE.get(bell);
		if (laws == null && (union == null || union.isEmpty())) {
			return;
		}

		DynamicOps<Tag> ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		CompoundTag village = new CompoundTag();
		village.putInt("format", FORMAT);
		for (Carried<?> piece : carried()) {
			piece.save(bell, ops, village);
		}

		for (ItemStack drop : drops) {
			if (drop.is(Items.BELL) && drop.getCount() == 1) {
				CompoundTag data = drop.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
				data.put(KEY, village);
				drop.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
				drop.set(DataComponents.LORE, new ItemLore(lore(laws, union)));
				return;
			}
		}
	}

	private static List<Component> lore(@Nullable VillageLaws laws, @Nullable UnionState union) {
		List<Component> lines = new ArrayList<>();
		String owner = laws != null && laws.isOwned() ? laws.ownerName() : "";
		lines.add((owner.isEmpty() ? ServerText.tr("fairtrade.bell_memory.village") : ServerText.tr("fairtrade.bell_memory.owner", owner))
			.withStyle(ChatFormatting.GRAY));
		lines.add(ServerText.tr("fairtrade.bell_memory.hint").withStyle(ChatFormatting.DARK_GRAY));
		return lines;
	}

	/** A bell was put down from this item: if the item remembers a village, the new bell has it. */
	public static void placed(ServerLevel level, BlockEntity blockEntity, ItemStack stack) {
		if (!(blockEntity instanceof BellBlockEntity bell)) {
			return;
		}

		CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
		CompoundTag village = custom != null ? custom.copyTag().getCompoundOrEmpty(KEY) : new CompoundTag();
		if (village.isEmpty() || !enabled()) {
			return;
		}

		DynamicOps<Tag> ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		for (Carried<?> piece : carried()) {
			piece.load(bell, ops, village);
		}

		bell.setChanged();
		FairTrade.debug("A bell put down at {} brought its village with it", bell.getBlockPos());
	}
}
