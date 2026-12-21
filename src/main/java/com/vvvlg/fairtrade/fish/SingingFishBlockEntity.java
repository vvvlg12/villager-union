package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.content.FairTradeContent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * What a singing fish remembers (see {@link SingingFish}). Saved with the world: the song picked, the battery, how many
 * songs it has sung (all told and today), who hung it, its name from an anvil. Sent to the clients, not saved: the song
 * it is singing, as its voice's notes and its chorus, and when it started, so every client moves the fish in time.
 * The name and the battery go into the item when the fish is broken (its loot table copies them) and back on placing.
 */
public class SingingFishBlockEntity extends BlockEntity implements Nameable {
	/** The layout of what is saved, for a future change. */
	static final int FORMAT = 1;
	/** In the item's custom data: the battery's charge. */
	static final String CHARGE = "fairtrade_fish_charge";
	/** In the item's custom data: songs since its last honey, and whether it is set with a clock. */
	static final String WEAR = "fairtrade_fish_wear";
	static final String ALARM = "fairtrade_fish_alarm";
	static final String LEARNED = "fairtrade_fish_learned";
	static final String RADIO = "fairtrade_fish_radio";
	static final String FAME = "fairtrade_fish_fame";
	static final String TOWNS = "fairtrade_fish_towns";
	static final String CUSTOM = "fairtrade_fish_custom";
	final SingingFish.Memory memory = new SingingFish.Memory();
	final SingingFish.Show show = new SingingFish.Show();

	public SingingFishBlockEntity(BlockPos pos, BlockState state) {
		super(FairTradeContent.singingFishEntity(), pos, state);
	}

	public SingingFish.Show show() {
		return this.show;
	}

	public SingingFish.Memory memory() {
		return this.memory;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		SingingFish.Memory m = this.memory;
		m.song = input.getStringOr("song", "");
		m.charge = input.getIntOr("charge", -1);
		m.plays = input.getIntOr("plays", 0);
		m.day = input.getLongOr("day", -1L);
		m.playsToday = input.getIntOr("plays_today", 0);
		m.owner = input.getStringOr("owner", "");
		m.name = input.getStringOr("name", "");
		m.wakeNights = input.getIntOr("wake_nights", 0);
		m.lastWake = input.getLongOr("last_wake", -1L);
		m.protestDay = input.getLongOr("protest_day", -1L);
		m.protestCulprit = input.getStringOr("protest_culprit", "");
		m.alarm = input.getBooleanOr("alarm", false);
		m.lastAlarm = input.getLongOr("last_alarm", -1L);
		m.wear = input.getIntOr("wear", 0);
		SingingFish.learned(m, input.getStringOr("learned", ""));
		m.radio = input.getBooleanOr("radio", false);
		m.fame = input.getIntOr("fame", 0);
		SingingFish.list(m.towns, input.getStringOr("towns", ""), ";");
		m.lastFishDay = input.getLongOr("last_fish_day", -1L);
		SingingFish.list(m.custom, input.getStringOr("custom", ""), "\n");
		m.dried = input.getIntOr("dried", 0);
		// Only the update a client gets has the show.
		SingingFish.Show s = this.show;
		s.start = input.getLongOr("start", -1L);
		s.stepTicks = input.getIntOr("step", 3);
		s.steps = input.getIntOr("steps", 0);
		s.voice = input.getStringOr("voice", "");
		s.chorus = input.getIntArray("chorus").orElse(new int[0]);
		s.twitch = input.getLongOr("twitch", -1L);
		s.parsed = null;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		SingingFish.Memory m = this.memory;
		output.putInt("format", FORMAT);
		output.putString("song", m.song);
		output.putInt("charge", m.charge);
		output.putInt("plays", m.plays);
		output.putLong("day", m.day);
		output.putInt("plays_today", m.playsToday);
		output.putString("owner", m.owner);
		output.putString("name", m.name);
		output.putInt("wake_nights", m.wakeNights);
		output.putLong("last_wake", m.lastWake);
		output.putLong("protest_day", m.protestDay);
		output.putString("protest_culprit", m.protestCulprit);
		output.putBoolean("alarm", m.alarm);
		output.putLong("last_alarm", m.lastAlarm);
		output.putInt("wear", m.wear);
		output.putString("learned", String.join(";", m.learned));
		output.putBoolean("radio", m.radio);
		output.putInt("fame", m.fame);
		output.putString("towns", String.join(";", m.towns));
		output.putLong("last_fish_day", m.lastFishDay);
		output.putString("custom", String.join("\n", m.custom));
		output.putInt("dried", m.dried);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), com.mojang.logging.LogUtils.getLogger())) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			SingingFish.Show s = this.show;
			output.putLong("start", s.start);
			output.putInt("step", s.stepTicks);
			output.putInt("steps", s.steps);
			output.putString("voice", s.voice);
			output.putIntArray("chorus", s.chorus);
			output.putLong("twitch", s.twitch);
			return output.buildResult();
		}
	}

	/** The name and the battery from the item it was placed from. */
	@Override
	protected void applyImplicitComponents(DataComponentGetter components) {
		super.applyImplicitComponents(components);
		Component name = components.get(DataComponents.CUSTOM_NAME);
		this.memory.name = name != null ? name.getString() : "";
		CustomData data = components.get(DataComponents.CUSTOM_DATA);
		if (data != null) {
			CompoundTag tag = data.copyTag();
			this.memory.charge = tag.getIntOr(CHARGE, -1);
			this.memory.wear = tag.getIntOr(WEAR, 0);
			this.memory.alarm = tag.getBooleanOr(ALARM, false);
			SingingFish.learned(this.memory, tag.getStringOr(LEARNED, ""));
			this.memory.radio = tag.getBooleanOr(RADIO, false);
			this.memory.fame = tag.getIntOr(FAME, 0);
			SingingFish.list(this.memory.towns, tag.getStringOr(TOWNS, ""), ";");
			SingingFish.list(this.memory.custom, tag.getStringOr(CUSTOM, ""), "\n");
		}
	}

	/** The name and the battery, for the item it drops. */
	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		if (!this.memory.name.isEmpty()) {
			components.set(DataComponents.CUSTOM_NAME, Component.literal(this.memory.name));
		}

		CompoundTag tag = new CompoundTag();
		if (this.memory.charge >= 0) {
			tag.putInt(CHARGE, this.memory.charge);
		}

		if (this.memory.wear > 0) {
			tag.putInt(WEAR, this.memory.wear);
		}

		if (this.memory.alarm) {
			tag.putBoolean(ALARM, true);
		}

		if (!this.memory.learned.isEmpty()) {
			tag.putString(LEARNED, String.join(";", this.memory.learned));
		}

		if (this.memory.radio) {
			tag.putBoolean(RADIO, true);
		}

		if (this.memory.fame > 0) {
			tag.putInt(FAME, this.memory.fame);
		}

		if (!this.memory.towns.isEmpty()) {
			tag.putString(TOWNS, String.join(";", this.memory.towns));
		}

		if (!this.memory.custom.isEmpty()) {
			tag.putString(CUSTOM, String.join("\n", this.memory.custom));
		}

		if (!tag.isEmpty()) {
			components.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}
	}

	@Override
	public Component getName() {
		Component custom = this.getCustomName();
		return custom != null ? custom : this.getBlockState().getBlock().getName();
	}

	@Override
	public @Nullable Component getCustomName() {
		return this.memory.name.isEmpty() ? null : Component.literal(this.memory.name);
	}
}
