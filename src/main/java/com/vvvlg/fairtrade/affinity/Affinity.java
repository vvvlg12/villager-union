package com.vvvlg.fairtrade.affinity;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.union.Union;

import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

import org.jspecify.annotations.Nullable;

/**
 * Affinity: every villager has its own attitude to every player. It grows from trades with that villager, tips and
 * special orders, only while the villager works in decent conditions, and is kept on the villager: a dead villager takes
 * its friendships with it (one turned into a zombie villager or a witch too: the mod's data is not carried over).
 * Nothing reads it yet but the villager's Jade line and the debug command; the discount and the village's trust come
 * next (docs/design/0.5.0-trust.md).
 */
public final class Affinity {
	/** In the data a looked-at villager sends to Jade: how it treats the player who looks, and the points in creative mode. */
	public static final String BAND = "fairtrade_affinity";
	public static final String POINTS = "fairtrade_affinity_points";

	/** Each player's bond with this villager. */
	private static final Attachment<Map<UUID, AffinityMath.Bond>> BONDS = Platform.INSTANCE.attachment(FairTrade.id("affinity"),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, AffinityMath.Bond.CODEC));

	private Affinity() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.affinity.enabled;
	}

	public static AffinityMath.Bond bond(Villager villager, UUID player) {
		return BONDS.getOrElse(villager, Map.<UUID, AffinityMath.Bond>of()).getOrDefault(player, AffinityMath.Bond.NONE);
	}

	public static double points(Villager villager, UUID player) {
		return bond(villager, player).points();
	}

	public static AffinityMath.Band band(Villager villager, UUID player) {
		return ConfigManager.get().affinity.math().band(points(villager, player));
	}

	/** Sets a player's points with a villager, within 0 and the cap: for the debug command and tests. */
	public static void setPoints(Villager villager, UUID player, double points) {
		AffinityMath.Bond old = bond(villager, player);
		save(villager, player, new AffinityMath.Bond(Math.clamp(points, 0.0, ConfigManager.get().affinity.cap), old.day(), old.today()));
	}

	/**
	 * After a completed trade.
	 *
	 * @param assessment  how the villager was found when the trade opened; null to look now
	 */
	public static void onTrade(Villager villager, ServerLevel level, ServerPlayer player, @Nullable TraderAssessment assessment) {
		gain(villager, level, player, AffinityMath.Source.TRADE, assessment);
	}

	/** After the villager took an emerald as a tip. */
	public static void onTip(Villager villager, ServerLevel level, ServerPlayer player) {
		gain(villager, level, player, AffinityMath.Source.TIP, null);
	}

	/** After the villager handed over a finished special order. */
	public static void onOrder(Villager villager, ServerLevel level, ServerPlayer player) {
		gain(villager, level, player, AffinityMath.Source.ORDER, null);
	}

	/**
	 * How the villager is kept now. Locked up, in a boat or a cart, tired or worse, under a longer working day than
	 * fair_work_hours, on strike or hired away from its village: it warms to nobody.
	 *
	 * @param assessment  how the villager was found when a trade opened; null to look now
	 */
	public static AffinityMath.Conditions conditions(Villager villager, ServerLevel level, @Nullable TraderAssessment assessment) {
		FairTradeConfig config = ConfigManager.get();
		TraderAssessment found = assessment != null ? assessment
			: StateResolver.resolve(TraderInspector.inspect(villager, level, config, false).facts(), config.pricingSettings());
		FatigueMath.Level fatigue = Laws.level(villager);
		boolean mistreated = found.penalties().contains(TraderState.CONFINED) || found.penalties().contains(TraderState.IN_VEHICLE)
			|| fatigue != FatigueMath.Level.RESTED || Union.overworked(villager, level, config) || Union.striking(villager, level)
			|| Contracts.isHired(villager);
		if (mistreated) {
			return AffinityMath.Conditions.MISTREATED;
		}

		return found.atShop() ? AffinityMath.Conditions.DECENT : AffinityMath.Conditions.OFF_SHOP;
	}

	private static void gain(Villager villager, ServerLevel level, ServerPlayer player, AffinityMath.Source source, @Nullable TraderAssessment assessment) {
		if (!enabled() || villager.isBaby() || !villager.isAlive() || player.isSpectator()) {
			return;
		}

		AffinityMath math = ConfigManager.get().affinity.math();
		AffinityMath.Bond old = bond(villager, player.getUUID());
		AffinityMath.Bond bond = math.gain(old, LeisureMath.day(level.getOverworldClockTime()), source, conditions(villager, level, assessment));
		if (bond == old) {
			return;
		}

		save(villager, player.getUUID(), bond);
		AffinityMath.Band band = math.band(bond.points());
		if (band.ordinal() > math.band(old.points()).ordinal()) {
			// A step closer: the villager shows it, no words needed.
			villager.makeSound(SoundEvents.VILLAGER_YES);
			level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 2 + band.ordinal(), 0.3, 0.2, 0.3, 0.0);
			player.sendOverlayMessage(ServerText.tr("fairtrade.affinity.now." + band.key(), villager.getDisplayName()).withStyle(ChatFormatting.GREEN));
		}
	}

	private static void save(Villager villager, UUID player, AffinityMath.Bond bond) {
		Map<UUID, AffinityMath.Bond> bonds = AffinityMath.with(BONDS.getOrElse(villager, Map.of()), player, bond);
		BONDS.set(villager, bonds.isEmpty() ? null : Map.copyOf(bonds));
	}

	/**
	 * What a villager tells the player who looks at it (Jade): how it treats that player, never anybody else, and the
	 * points if the viewer is in creative mode. Nothing while there is no bond.
	 */
	public static void describe(CompoundTag data, Villager villager, @Nullable Player viewer) {
		if (!enabled() || viewer == null) {
			return;
		}

		double points = points(villager, viewer.getUUID());
		if (points <= 0.0) {
			return;
		}

		data.putString(BAND, ConfigManager.get().affinity.math().band(points).key());
		if (viewer.isCreative()) {
			data.putInt(POINTS, (int) Math.floor(points));
		}
	}
}
