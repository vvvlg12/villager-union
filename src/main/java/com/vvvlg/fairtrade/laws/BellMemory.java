package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * A bell carries its village's laws with it: broken (by a player, an explosion, anything that drops it), the bell item
 * keeps the laws, the owner and the council; put down again, the new bell has them. What the union holds against
 * players stays with the villagers instead (see {@link BellLink}): a crafted bell in its place gets it all the same.
 *
 * <p>A village's bell taken down comes out cracked (see {@link CrackedBell}): its item shows cracks and doesn't stack
 * with plain bells, and put up again it stays cracked, so the village's old bell can be told from a new one.
 *
 * <p>Kept in the item's custom data (a vanilla component, so players without the mod see a plain bell), under
 * {@value #KEY}, with a format number for later changes. An item with it is a cracked bell.
 */
public final class BellMemory {
	static final String KEY = "fairtrade_village";
	/** The layout of what the item keeps; raise it and read the old one when the layout changes. */
	static final int FORMAT = 1;
	/** The model of a cracked bell's item. */
	private static final Identifier CRACKED_MODEL = FairTrade.id("cracked_bell");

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
			new Carried<>("laws", Laws.VILLAGE_LAWS, VillageLaws.CODEC)
		);
	}

	public static boolean enabled() {
		return ConfigManager.get().enabled && ConfigManager.get().laws.bellRemembersVillage;
	}

	/**
	 * A bell broke and drops these: if it was a village's bell (its laws, a union, villagers who go to it, or cracked
	 * already), the bell among them comes out cracked and remembers the village.
	 */
	public static void dropped(@Nullable BlockEntity blockEntity, ServerLevel level, List<ItemStack> drops) {
		if (!enabled() || !(blockEntity instanceof BellBlockEntity bell)) {
			return;
		}

		VillageLaws laws = Laws.VILLAGE_LAWS.get(bell);
		if (laws == null && !CrackedBell.is(bell) && !Union.keeps(level, bell.getBlockPos()) && !hasVillagers(level, bell.getBlockPos())) {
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
				drop.set(DataComponents.LORE, new ItemLore(lore(laws)));
				if (FairTradeContent.isRegistered()) {
					// Every client has the mod's models then.
					VersionBridge.bellModel(drop, CRACKED_MODEL);
				}

				return;
			}
		}
	}

	/** Villagers about go to this bell (its block may be gone already: they still remember it). */
	private static boolean hasVillagers(ServerLevel level, BlockPos bell) {
		GlobalPos spot = GlobalPos.of(level.dimension(), bell);
		return !level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(Union.VILLAGE_RADIUS),
			v -> v.isAlive() && v.getBrain().getMemory(MemoryModuleType.MEETING_POINT).filter(spot::equals).isPresent()).isEmpty();
	}

	private static List<Component> lore(@Nullable VillageLaws laws) {
		List<Component> lines = new ArrayList<>();
		lines.add(ServerText.tr("fairtrade.bell_memory.cracked").withStyle(ChatFormatting.GOLD));
		String owner = laws != null && laws.isOwned() ? laws.ownerName() : "";
		lines.add((owner.isEmpty() ? ServerText.tr("fairtrade.bell_memory.village") : ServerText.tr("fairtrade.bell_memory.owner", owner))
			.withStyle(ChatFormatting.GRAY));
		lines.add(ServerText.tr("fairtrade.bell_memory.hint").withStyle(ChatFormatting.DARK_GRAY));
		return lines;
	}

	/** A bell was put down from this item: if the item remembers a village, the new bell has it, and is cracked. */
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

		((CrackedBell) bell).fairtrade$setCracked(true);
		bell.setChanged();
		level.sendBlockUpdated(bell.getBlockPos(), bell.getBlockState(), bell.getBlockState(), Block.UPDATE_CLIENTS);
		FairTrade.debug("A bell put down at {} brought its village with it", bell.getBlockPos());
	}
}
