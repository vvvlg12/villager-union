package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.OwnershipMath;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import com.vvvlg.fairtrade.laws.Laws;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.entity.BellBlockEntity;

/**
 * Calling the elder to a free bell: a player the village trusts, whose elder is not by the bell, calls it from the bell
 * screen. The elder walks there and hands the bell over ({@link LawActions#handBell}); the player has to stay about.
 * A call is not saved: a world closed meanwhile is called again.
 */
public final class ElderCall {
	private static final float SPEED = 0.6F;
	/** This close to the bell, across the ground, the elder is there. */
	private static final double ARRIVED = 3.5;
	/** A call a second at most: each rings the bell. */
	private static final PlayerCooldown CALLED = new PlayerCooldown(20L);
	/** The elder on its way to each bell. */
	private static final Map<GlobalPos, Call> CALLS = new HashMap<>();
	/** The elder at a bell it has just handed over, standing by for the ceremony. */
	private static final Map<GlobalPos, Ceremony> CEREMONIES = new HashMap<>();

	private record Call(UUID elder, UUID player, long until) {
	}

	private record Ceremony(UUID elder, UUID player, long start, long until) {
	}

	private ElderCall() {
	}

	public static void clear() {
		CALLS.clear();
		CEREMONIES.clear();
	}

	/** Whether an elder is on its way to this bell. */
	public static boolean coming(ServerLevel level, BlockPos bell) {
		Call call = CALLS.get(GlobalPos.of(level.dimension(), bell));
		return call != null && level.getGameTime() <= call.until();
	}

	/** Whether the elder is at this bell for the ceremony of its handing over. */
	public static boolean ceremony(ServerLevel level, BlockPos bell) {
		return CEREMONIES.containsKey(GlobalPos.of(level.dimension(), bell));
	}

	/** The player calls the elder to this free bell. The caller has checked that the player is at the bell. */
	public static void call(ServerPlayer player, BlockPos bell) {
		ServerLevel level = player.level();
		VillageLaws laws = Ownership.current(level, bell);
		if (laws != null && laws.isOwned() || CALLED.busy(player)) {
			return;
		}

		if (!player.mayInteract(level, bell)) {
			say(player, "fairtrade.laws.cannot_claim", ChatFormatting.RED);
			return;
		}

		if (Ownership.mayClaim(player, level, bell) == OwnershipMath.Verdict.NEEDS_TRUST) {
			player.sendOverlayMessage(Ownership.lockedReason(player, level, bell, laws).copy().withStyle(ChatFormatting.RED));
			return;
		}

		GlobalPos village = GlobalPos.of(level.dimension(), bell);
		Call other = CALLS.get(village);
		if (other != null && level.getGameTime() <= other.until() && !other.player().equals(player.getUUID())) {
			say(player, "fairtrade.elder.call.busy", ChatFormatting.RED);
			return;
		}

		Villager elder = Elders.loaded(level, bell);
		if (elder == null || !elder.blockPosition().closerThan(bell, ConfigManager.get().ownership.elderCallRadius) || elder.isPassenger()) {
			say(player, "fairtrade.elder.call.far", ChatFormatting.RED);
			return;
		}

		if (elder.isSleeping()) {
			say(player, "fairtrade.elder.call.asleep", ChatFormatting.RED);
			return;
		}

		CALLS.put(village, new Call(elder.getUUID(), player.getUUID(), level.getGameTime() + 20L * ConfigManager.get().ownership.elderCallSeconds));
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.0F);
		say(player, "fairtrade.elder.call.coming", ChatFormatting.GREEN);
		walk(elder, level, bell);
	}

	/** Once a second for each villager of a bell: a called elder goes on, and hands the bell over once there. */
	static void tick(Villager villager, ServerLevel level, BlockPos bell) {
		if (!CALLS.isEmpty()) {
			walk(villager, level, bell);
		}

		if (!CEREMONIES.isEmpty()) {
			ceremony(villager, level, bell);
		}
	}

	/** The elder stays by the bell, facing the player, and the bell rings twice more, a second apart. */
	private static void ceremony(Villager elder, ServerLevel level, BlockPos bell) {
		GlobalPos village = GlobalPos.of(level.dimension(), bell);
		Ceremony ceremony = CEREMONIES.get(village);
		if (ceremony == null || !ceremony.elder().equals(elder.getUUID())) {
			return;
		}

		long now = level.getGameTime();
		if (now >= ceremony.until() || elder.isSleeping() || elder.isPassenger()) {
			CEREMONIES.remove(village);
			elder.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			return;
		}

		ServerPlayer player = level.getServer().getPlayerList().getPlayer(ceremony.player());
		if (player != null && player.level() == level) {
			elder.getLookControl().setLookAt(player);
			elder.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
		}

		elder.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(elder.blockPosition(), SPEED, 0));
		long seconds = (now - ceremony.start()) / 20L;
		if (seconds >= 1 && seconds <= 2) {
			level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.0F + 0.1F * seconds);
			level.sendParticles(ParticleTypes.NOTE, bell.getX() + 0.5, bell.getY() + 0.5, bell.getZ() + 0.5, 3, 0.5, 0.4, 0.5, 0.0);
		}

		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, elder.getX(), elder.getEyeY() + 0.4, elder.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
	}

	private static void walk(Villager elder, ServerLevel level, BlockPos bell) {
		GlobalPos village = GlobalPos.of(level.dimension(), bell);
		Call call = CALLS.get(village);
		if (call == null || !call.elder().equals(elder.getUUID())) {
			return;
		}

		ServerPlayer player = level.getServer().getPlayerList().getPlayer(call.player());
		VillageLaws laws = Ownership.current(level, bell);
		// The player went away, or the bell is gone or taken: nobody to hand it to, nothing to hand.
		if (player == null || player.level() != level || !player.blockPosition().closerThan(bell, ConfigManager.get().ownership.elderCallRadius)
			|| !(level.getBlockEntity(bell) instanceof BellBlockEntity) || laws != null && laws.isOwned()) {
			CALLS.remove(village);
			return;
		}

		if (level.getGameTime() > call.until() || elder.isSleeping() || elder.isPassenger()) {
			CALLS.remove(village);
			say(player, "fairtrade.elder.call.failed", ChatFormatting.RED);
			return;
		}

		double dx = elder.getX() - (bell.getX() + 0.5);
		double dz = elder.getZ() - (bell.getZ() + 0.5);
		if (dx * dx + dz * dz <= ARRIVED * ARRIVED && elder.blockPosition().closerThan(bell, ConfigManager.get().ownership.elderRadius)) {
			CALLS.remove(village);
			elder.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			LawActions.handBell(player, bell);
			VillageLaws now = Laws.villageLaws(level, bell);
			int seconds = ConfigManager.get().ownership.ceremonySeconds;
			if (seconds > 0 && now != null && now.isOwner(player.getUUID())) {
				CEREMONIES.put(village, new Ceremony(elder.getUUID(), player.getUUID(), level.getGameTime(), level.getGameTime() + 20L * seconds));
			}

			return;
		}

		// Seen on its way: it glows and leaves sparkles.
		elder.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
		level.sendParticles(ParticleTypes.WAX_ON, elder.getX(), elder.getEyeY() + 0.5, elder.getZ(), 4, 0.3, 0.3, 0.3, 0.0);
		elder.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(bell, SPEED, 2));
	}

	private static void say(ServerPlayer player, String key, ChatFormatting color) {
		player.sendOverlayMessage(ServerText.tr(key).withStyle(color));
	}
}
