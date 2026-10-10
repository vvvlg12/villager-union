package com.vvvlg.fairtrade.version;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;

/**
 * The 26.x tag getters (Optional results and `...Or` defaults) on 1.21.1's tags, which answer with a default. The
 * build for 1.21.1 sends the shared calls here (versions/1.21.1/port.java.replace).
 */
public final class Nbt {
	private Nbt() {
	}

	public static int getIntOr(CompoundTag tag, String key, int fallback) {
		return tag.get(key) instanceof NumericTag number ? number.getAsInt() : fallback;
	}

	public static int getIntOr(ListTag list, int index, int fallback) {
		return index >= 0 && index < list.size() && list.get(index) instanceof NumericTag number ? number.getAsInt() : fallback;
	}

	public static String getStringOr(CompoundTag tag, String key, String fallback) {
		return tag.contains(key, Tag.TAG_STRING) ? tag.getString(key) : fallback;
	}

	public static boolean getBooleanOr(CompoundTag tag, String key, boolean fallback) {
		return tag.get(key) instanceof NumericTag number ? number.getAsByte() != 0 : fallback;
	}

	public static Optional<String> getString(CompoundTag tag, String key) {
		return tag.contains(key, Tag.TAG_STRING) ? Optional.of(tag.getString(key)) : Optional.empty();
	}

	public static Optional<CompoundTag> getCompound(CompoundTag tag, String key) {
		return tag.get(key) instanceof CompoundTag compound ? Optional.of(compound) : Optional.empty();
	}

	public static Optional<ListTag> getList(CompoundTag tag, String key) {
		return tag.get(key) instanceof ListTag list ? Optional.of(list) : Optional.empty();
	}

	public static Optional<int[]> getIntArray(CompoundTag tag, String key) {
		return tag.contains(key, Tag.TAG_INT_ARRAY) ? Optional.of(tag.getIntArray(key)) : Optional.empty();
	}

	public static Optional<long[]> getLongArray(CompoundTag tag, String key) {
		return tag.contains(key, Tag.TAG_LONG_ARRAY) ? Optional.of(tag.getLongArray(key)) : Optional.empty();
	}

	public static CompoundTag getCompoundOrEmpty(CompoundTag tag, String key) {
		return tag.get(key) instanceof CompoundTag compound ? compound : new CompoundTag();
	}

	public static CompoundTag getCompoundOrEmpty(ListTag list, int index) {
		return index >= 0 && index < list.size() && list.get(index) instanceof CompoundTag compound ? compound : new CompoundTag();
	}

	public static ListTag getListOrEmpty(CompoundTag tag, String key) {
		return tag.get(key) instanceof ListTag list ? list : new ListTag();
	}

	public static ListTag getListOrEmpty(ListTag list, int index) {
		return index >= 0 && index < list.size() && list.get(index) instanceof ListTag inner ? inner : new ListTag();
	}

	public static Stream<CompoundTag> compoundStream(ListTag list) {
		return list.stream().filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast);
	}

	public static Set<String> keySet(CompoundTag tag) {
		return tag.getAllKeys();
	}
}
