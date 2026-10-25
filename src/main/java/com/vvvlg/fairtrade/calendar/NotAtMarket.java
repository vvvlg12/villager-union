package com.vvvlg.fairtrade.calendar;

import java.util.Set;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * One of vanilla's meeting behaviors (the walk to the bell, chats, strolls) that a villager at the market leaves alone,
 * so {@link MarketBehavior} keeps it at its stall; one that was running when the market began stops.
 */
public record NotAtMarket(BehaviorControl<? super Villager> behavior) implements BehaviorControl<Villager> {
	@Override
	public Behavior.Status getStatus() {
		return this.behavior.getStatus();
	}

	@Override
	public Set<MemoryModuleType<?>> getRequiredMemories() {
		return this.behavior.getRequiredMemories();
	}

	@Override
	public boolean tryStart(ServerLevel level, Villager villager, long timestamp) {
		return !MarketBehavior.atMarket(level, villager) && this.behavior.tryStart(level, villager, timestamp);
	}

	@Override
	public void tickOrStop(ServerLevel level, Villager villager, long timestamp) {
		if (MarketBehavior.atMarket(level, villager)) {
			this.behavior.doStop(level, villager, timestamp);
		} else {
			this.behavior.tickOrStop(level, villager, timestamp);
		}
	}

	@Override
	public void doStop(ServerLevel level, Villager villager, long timestamp) {
		this.behavior.doStop(level, villager, timestamp);
	}

	@Override
	public String debugString() {
		return "NotAtMarket(" + this.behavior.debugString() + ")";
	}
}
