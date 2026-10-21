package com.vvvlg.fairtrade.union;

import java.util.Set;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * One of vanilla's idle behaviors that a rallying villager leaves alone: chatting with a neighbour (the two walk up to
 * each other and stay there), strolling, showing its trades. One that was running when the rally began stops. Without
 * this, {@link RallyBehavior} keeps the villager in its place, but a chat partner's walk pulls it out again.
 */
public record NotWhileRallying(BehaviorControl<? super Villager> behavior) implements BehaviorControl<Villager> {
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
		return Union.rallying(villager) == null && this.behavior.tryStart(level, villager, timestamp);
	}

	@Override
	public void tickOrStop(ServerLevel level, Villager villager, long timestamp) {
		if (Union.rallying(villager) != null) {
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
		return "NotWhileRallying(" + this.behavior.debugString() + ")";
	}
}
