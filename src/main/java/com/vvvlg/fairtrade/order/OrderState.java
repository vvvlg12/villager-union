package com.vvvlg.fairtrade.order;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;

/**
 * A special order a master took, stored on the villager (and saved with it).
 *
 * @param id        the order's number, written on its ticket too
 * @param orderer   who ordered it, told when it is ready
 * @param deposit   emeralds paid when ordering, given back if the order comes to nothing
 * @param remainder emeralds still to pay when collecting it
 * @param progress  ticks of work done on it
 * @param duration  ticks of work it takes
 * @param strain    how tired or gloomy the villager was while it worked on it: 0, 1 or 2 for each second of work
 * @param seconds   seconds of work it was looked at for {@code strain}
 * @param quality   how it came out ({@link Quality#ordinal}), once it is ready
 * @param flaws     the steps it couldn't do for want of a station, by flaw name (not sharpened), once it is ready
 * @param seed      what it is: the order is made from this when it is collected, so it is a surprise till then
 * @param readyDay  the in-game day it was ready, -1 while it is being made
 * @param breakUntil the game time a break after a round of work ends; 0 for none
 */
public record OrderState(int id, Optional<UUID> orderer, int deposit, int remainder, int progress, int duration, int strain, int seconds,
	int quality, List<String> flaws, long seed, long readyDay, long breakUntil) {
	public static final Codec<OrderState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.INT.fieldOf("id").forGetter(OrderState::id),
		UUIDUtil.CODEC.optionalFieldOf("orderer").forGetter(OrderState::orderer),
		Codec.INT.fieldOf("deposit").forGetter(OrderState::deposit),
		Codec.INT.fieldOf("remainder").forGetter(OrderState::remainder),
		Codec.INT.fieldOf("progress").forGetter(OrderState::progress),
		Codec.INT.fieldOf("duration").forGetter(OrderState::duration),
		Codec.INT.optionalFieldOf("strain", 0).forGetter(OrderState::strain),
		Codec.INT.optionalFieldOf("seconds", 0).forGetter(OrderState::seconds),
		Codec.INT.optionalFieldOf("quality", 0).forGetter(OrderState::quality),
		Codec.STRING.listOf().optionalFieldOf("flaws", List.of()).forGetter(OrderState::flaws),
		Codec.LONG.optionalFieldOf("seed", 0L).forGetter(OrderState::seed),
		Codec.LONG.optionalFieldOf("ready_day", -1L).forGetter(OrderState::readyDay),
		Codec.LONG.optionalFieldOf("break_until", 0L).forGetter(OrderState::breakUntil)
	).apply(i, (format, id, orderer, deposit, remainder, progress, duration, strain, seconds, quality, flaws, seed, readyDay, breakUntil) ->
		new OrderState(id, orderer, deposit, remainder, progress, duration, strain, seconds, quality, flaws, seed, readyDay, breakUntil)));

	public OrderState {
		flaws = List.copyOf(flaws);
	}

	public static OrderState taken(int id, UUID orderer, int deposit, int remainder, int duration) {
		return new OrderState(id, Optional.of(orderer), deposit, remainder, 0, duration, 0, 0, 0, List.of(), 0L, -1L, 0L);
	}

	public boolean ready() {
		return this.readyDay >= 0;
	}

	public int ticksLeft() {
		return Math.max(0, this.duration - this.progress);
	}

	/** One more second of work, with how tired or gloomy the villager is (0 to 2). */
	public OrderState worked(int ticks, int strained) {
		return new OrderState(this.id, this.orderer, this.deposit, this.remainder, this.progress + ticks, this.duration, this.strain + strained,
			this.seconds + 1, this.quality, this.flaws, this.seed, this.readyDay, this.breakUntil);
	}

	/** A break from the work till the game time until. */
	public OrderState breakTill(long until) {
		return new OrderState(this.id, this.orderer, this.deposit, this.remainder, this.progress, this.duration, this.strain, this.seconds,
			this.quality, this.flaws, this.seed, this.readyDay, until);
	}

	/** Made: how it came out, and what it is. */
	public OrderState finished(Quality quality, List<String> flaws, long seed, long day) {
		return new OrderState(this.id, this.orderer, this.deposit, this.remainder, this.duration, this.duration, this.strain, this.seconds,
			quality.ordinal(), flaws, seed, day, 0L);
	}

	/** Of the work so far, the share the villager was tired or gloomy: 0 (never) to 1 (exhausted or gloomy all the while). */
	public double strained() {
		return this.seconds == 0 ? 0.0 : Math.min(1.0, this.strain / (2.0 * this.seconds));
	}

	public Quality qualityOf() {
		Quality[] values = Quality.values();
		return values[Math.clamp(this.quality, 0, values.length - 1)];
	}
}
