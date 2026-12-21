package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.content.FairTradeContent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What a singing fish remembers (1.21.1: block entities read and write NBT directly). See the shared class: the song
 * picked, the battery, the songs sung, who hung it and its name are saved; the song being sung goes to the clients only.
 */
public class SingingFishBlockEntity extends BlockEntity implements Nameable {
	static final int FORMAT = 1;
	static final String CHARGE = "fairtrade_fish_charge";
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
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		SingingFish.Memory m = this.memory;
		m.song = tag.getString("song");
		m.charge = tag.contains("charge") ? tag.getInt("charge") : -1;
		m.plays = tag.getInt("plays");
		m.day = tag.contains("day") ? tag.getLong("day") : -1L;
		m.playsToday = tag.getInt("plays_today");
		m.owner = tag.getString("owner");
		m.name = tag.getString("name");
		m.wakeNights = tag.getInt("wake_nights");
		m.lastWake = tag.contains("last_wake") ? tag.getLong("last_wake") : -1L;
		m.protestDay = tag.contains("protest_day") ? tag.getLong("protest_day") : -1L;
		m.protestCulprit = tag.getString("protest_culprit");
		m.alarm = tag.getBoolean("alarm");
		m.lastAlarm = tag.contains("last_alarm") ? tag.getLong("last_alarm") : -1L;
		m.wear = tag.getInt("wear");
		SingingFish.learned(m, tag.getString("learned"));
		m.radio = tag.getBoolean("radio");
		m.fame = tag.getInt("fame");
		SingingFish.list(m.towns, tag.getString("towns"), ";");
		m.lastFishDay = (tag.contains("last_fish_day") ? tag.getLong("last_fish_day") : -1L);
		SingingFish.list(m.custom, tag.getString("custom"), "\n");
		m.dried = tag.getInt("dried");
		SingingFish.Show s = this.show;
		s.start = tag.contains("start") ? tag.getLong("start") : -1L;
		s.stepTicks = tag.contains("step") ? tag.getInt("step") : 3;
		s.steps = tag.getInt("steps");
		s.voice = tag.getString("voice");
		s.chorus = tag.getIntArray("chorus");
		s.twitch = tag.contains("twitch") ? tag.getLong("twitch") : -1L;
		s.parsed = null;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		SingingFish.Memory m = this.memory;
		tag.putInt("format", FORMAT);
		tag.putString("song", m.song);
		tag.putInt("charge", m.charge);
		tag.putInt("plays", m.plays);
		tag.putLong("day", m.day);
		tag.putInt("plays_today", m.playsToday);
		tag.putString("owner", m.owner);
		tag.putString("name", m.name);
		tag.putInt("wake_nights", m.wakeNights);
		tag.putLong("last_wake", m.lastWake);
		tag.putLong("protest_day", m.protestDay);
		tag.putString("protest_culprit", m.protestCulprit);
		tag.putBoolean("alarm", m.alarm);
		tag.putLong("last_alarm", m.lastAlarm);
		tag.putInt("wear", m.wear);
		tag.putString("learned", String.join(";", m.learned));
		tag.putBoolean("radio", m.radio);
		tag.putInt("fame", m.fame);
		tag.putString("towns", String.join(";", m.towns));
		tag.putLong("last_fish_day", m.lastFishDay);
		tag.putString("custom", String.join("\n", m.custom));
		tag.putInt("dried", m.dried);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		SingingFish.Show s = this.show;
		tag.putLong("start", s.start);
		tag.putInt("step", s.stepTicks);
		tag.putInt("steps", s.steps);
		tag.putString("voice", s.voice);
		tag.putIntArray("chorus", s.chorus);
		tag.putLong("twitch", s.twitch);
		return tag;
	}

	@Override
	protected void applyImplicitComponents(BlockEntity.DataComponentInput components) {
		super.applyImplicitComponents(components);
		Component name = components.get(DataComponents.CUSTOM_NAME);
		this.memory.name = name != null ? name.getString() : "";
		CustomData data = components.get(DataComponents.CUSTOM_DATA);
		if (data != null) {
			CompoundTag tag = data.copyTag();
			this.memory.charge = tag.contains(CHARGE) ? tag.getInt(CHARGE) : -1;
			this.memory.wear = tag.getInt(WEAR);
			this.memory.alarm = tag.getBoolean(ALARM);
			SingingFish.learned(this.memory, tag.getString(LEARNED));
			this.memory.radio = tag.getBoolean(RADIO);
			this.memory.fame = tag.getInt(FAME);
			SingingFish.list(this.memory.towns, tag.getString(TOWNS), ";");
			SingingFish.list(this.memory.custom, tag.getString(CUSTOM), "\n");
		}
	}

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
