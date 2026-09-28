package com.vvvlg.fairtrade.platform;

import org.jspecify.annotations.Nullable;

/**
 * A piece of data the mod keeps on an entity, a block entity or a level, made with
 * {@link Platform#attachment}. Absent data reads as null.
 */
public interface Attachment<T> {
	/** The data on this entity, block entity or level; null if it has none. */
	@Nullable T get(Object holder);

	/** Sets the data; null removes it. */
	void set(Object holder, @Nullable T value);

	default boolean has(Object holder) {
		return this.get(holder) != null;
	}

	default T getOrElse(Object holder, T fallback) {
		T value = this.get(holder);
		return value != null ? value : fallback;
	}

	default void remove(Object holder) {
		this.set(holder, null);
	}
}
