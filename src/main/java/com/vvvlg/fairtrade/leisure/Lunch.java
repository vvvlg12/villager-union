package com.vvvlg.fairtrade.leisure;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.union.Union;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.jspecify.annotations.Nullable;

/**
 * Lunch: in a break of the working day (free hours between two working hours, see {@link WorkSchedule#isBreak}) a
 * villager under laws goes to a campfire near its workstation, or to its village bell, and eats bread there. Only for
 * the looks: what a break does to fatigue is in {@link Laws} (a break rests). The bread in its hand is marked, so it is
 * taken away again even after a reload, and never dropped.
 */
public final class Lunch {
	private static final String MARK = "fairtrade_lunch";
	/** Where this villager eats today, found once a break: a campfire, or the bell. Not saved. */
	private static final Attachment<Spot> SPOT = Platform.INSTANCE.attachment(FairTrade.id("lunch_spot"), null);
	/** Close enough to the spot to eat. */
	private static final double EAT_DISTANCE = 3.0;
	/** A bite every this many updates (an update a second). */
	private static final int BITE_EVERY = 3;

	private Lunch() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/** The spot chosen for a break, by game day and hour, so a new break looks again. */
	private record Spot(long day, int hour, @Nullable BlockPos pos) {
	}

	/** Called from the villager's tick once a second. */
	public static void tick(Villager villager, ServerLevel level) {
		FairTradeConfig config = ConfigManager.get();
		int hour = clockHour(level);
		boolean onBreak = config.enabled && config.laws.lunch && Laws.appliesTo(villager) && !villager.isSleeping()
			&& villager.getTradingPlayer() == null && Union.rallying(villager) == null && !Contracts.isHired(villager)
			&& Laws.level(villager) != FatigueMath.Level.COLLAPSED && handFree(villager) && Laws.onBreak(villager, level);
		if (!onBreak) {
			stop(villager);
			return;
		}

		long day = level.getOverworldClockTime() / ((long) WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR);
		Spot spot = SPOT.get(villager);
		if (spot == null || spot.day() != day || spot.hour() != hour) {
			spot = new Spot(day, hour, find(villager, level, config.laws.lunchRadius));
			SPOT.set(villager, spot);
		}

		BlockPos pos = spot.pos();
		if (pos != null && pos.distToCenterSqr(villager.position()) > EAT_DISTANCE * EAT_DISTANCE) {
			villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(pos, 0.5F, 2));
			return;
		}

		eat(villager, level, pos);
	}

	private static void eat(Villager villager, ServerLevel level, @Nullable BlockPos pos) {
		ItemStack held = villager.getItemBySlot(EquipmentSlot.MAINHAND);
		if (held.isEmpty()) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, bread());
			villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
		} else if (!isBread(held)) {
			// Its hand is busy (a gift held up): no lunch to see.
			return;
		}

		if (pos != null) {
			villager.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		}

		if ((villager.tickCount / 20 + villager.getId()) % BITE_EVERY == 0) {
			level.playSound(null, villager.getX(), villager.getY(), villager.getZ(), SoundEvents.FOX_EAT, SoundSource.NEUTRAL, 0.5F,
				0.9F + level.getRandom().nextFloat() * 0.2F);
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.BREAD), villager.getX(), villager.getEyeY() - 0.1, villager.getZ(),
				4, 0.1, 0.05, 0.1, 0.02);
		}
	}

	/** Takes its bread away and forgets the spot. */
	public static void stop(Villager villager) {
		if (SPOT.has(villager)) {
			SPOT.remove(villager);
		}

		if (isBread(villager.getItemBySlot(EquipmentSlot.MAINHAND))) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}
	}

	/** Its main hand is empty or holds its lunch: not an order being handed over or a gift held up. */
	private static boolean handFree(Villager villager) {
		ItemStack held = villager.getItemBySlot(EquipmentSlot.MAINHAND);
		return held.isEmpty() || isBread(held);
	}

	/** A lit campfire within the radius of its workstation, else its village bell, else nowhere (it eats where it is). */
	private static @Nullable BlockPos find(Villager villager, ServerLevel level, int radius) {
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		BlockPos center = site.filter(s -> s.dimension().equals(level.dimension())).map(GlobalPos::pos).orElse(villager.blockPosition());
		BlockPos fire = null;
		double nearest = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius), center.offset(radius, 2, radius))) {
			if (level.isLoaded(pos) && level.getBlockState(pos).is(BlockTags.CAMPFIRES) && pos.distSqr(center) < nearest) {
				nearest = pos.distSqr(center);
				fire = pos.immutable();
			}
		}

		if (fire != null) {
			return fire;
		}

		return Laws.bellOf(villager, level);
	}

	private static ItemStack bread() {
		ItemStack stack = new ItemStack(Items.BREAD);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(MARK, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return stack;
	}

	/** Whether the stack is a lunch bread put in a villager's hand. */
	public static boolean isBread(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return stack.is(Items.BREAD) && data != null && data.copyTag().contains(MARK);
	}

	private static int clockHour(ServerLevel level) {
		long ticks = Math.floorMod(level.getOverworldClockTime(), (long) WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR);
		return (int) ((ticks / WorkSchedule.TICKS_PER_HOUR + WorkSchedule.SUNRISE_HOUR) % WorkSchedule.HOURS_PER_DAY);
	}
}
