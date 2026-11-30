package com.vvvlg.fairtrade.affinity;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.trust.Outcasts;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
 * A bond left alone cools, and it makes that villager's prices a little lower for that player
 * ({@link #priceMultiplier}). The village's trust comes next (docs/design/0.5.0-trust.md).
 */
public final class Affinity {
	/**
	 * In the data a looked-at villager sends to Jade: how it treats the player who looks, the points in creative mode,
	 * and the discount it gives that player now, in tenths of a percent.
	 */
	public static final String BAND = "fairtrade_affinity";
	public static final String POINTS = "fairtrade_affinity_points";
	public static final String DISCOUNT = "fairtrade_affinity_discount";
	/** Why a villager that likes the player gives no discount now: the reasons, comma apart (see {@link #mistreatment}). */
	public static final String REASONS = "fairtrade_affinity_reasons";

	/** Each player's bond with this villager, as saved: what it is today, see {@link #bond}. */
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

	/** The player's bond with the villager as it is today, cooled if it was left alone. */
	public static AffinityMath.Bond bond(Villager villager, UUID player) {
		AffinityMath.Bond saved = saved(villager, player);
		return villager.level() instanceof ServerLevel level ? ConfigManager.get().affinity.math().cooled(saved, today(level)) : saved;
	}

	private static AffinityMath.Bond saved(Villager villager, UUID player) {
		return BONDS.getOrElse(villager, Map.<UUID, AffinityMath.Bond>of()).getOrDefault(player, AffinityMath.Bond.NONE);
	}

	private static long today(ServerLevel level) {
		return Days.today(level);
	}

	public static double points(Villager villager, UUID player) {
		return bond(villager, player).points();
	}

	public static AffinityMath.Band band(Villager villager, UUID player) {
		return ConfigManager.get().affinity.math().band(points(villager, player));
	}

	/**
	 * Sets a player's points with a villager, within 0 and the cap, as if gained today and never higher: for the debug
	 * command and tests.
	 */
	public static void setPoints(Villager villager, UUID player, double points) {
		AffinityMath.Bond old = saved(villager, player);
		double set = Math.clamp(points, 0.0, ConfigManager.get().affinity.cap);
		long last = villager.level() instanceof ServerLevel level ? today(level) : old.last();
		save(villager, player, new AffinityMath.Bond(set, old.day(), old.today(), set, last));
	}

	/** Makes the bond's last gain so many days older, so it cools as if that long had passed: for the debug command and tests. */
	public static void age(Villager villager, UUID player, int days) {
		AffinityMath.Bond old = saved(villager, player);
		if (old.points() > 0.0 && old.last() != AffinityMath.Bond.UNDATED) {
			save(villager, player, new AffinityMath.Bond(old.points(), old.day(), old.today(), old.peak(), old.last() - days));
		}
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
		TraderAssessment found = assessed(villager, level, assessment);
		if (!mistreatment(villager, level, found).isEmpty()) {
			return AffinityMath.Conditions.MISTREATED;
		}

		return found.atShop() ? AffinityMath.Conditions.DECENT : AffinityMath.Conditions.OFF_SHOP;
	}

	private static TraderAssessment assessed(Villager villager, ServerLevel level, @Nullable TraderAssessment assessment) {
		FairTradeConfig config = ConfigManager.get();
		return assessment != null ? assessment : StateResolver.resolve(TraderInspector.inspect(villager, level, config, false).facts(), config.pricingSettings());
	}

	/**
	 * Why the villager counts as mistreated, in words for the player: the keys after fairtrade.affinity.reason. Empty if
	 * it is not.
	 */
	public static List<String> mistreatment(Villager villager, ServerLevel level, @Nullable TraderAssessment assessment) {
		FairTradeConfig config = ConfigManager.get();
		TraderAssessment found = assessed(villager, level, assessment);
		List<String> reasons = new ArrayList<>();
		if (found.penalties().contains(TraderState.CONFINED)) {
			reasons.add("confined");
		}

		if (found.penalties().contains(TraderState.IN_VEHICLE)) {
			reasons.add("in_vehicle");
		}

		FatigueMath.Level fatigue = Laws.level(villager);
		if (fatigue != FatigueMath.Level.RESTED) {
			reasons.add(fatigue.key());
		}

		if (Union.overworked(villager, level, config)) {
			reasons.add("overworked");
		}

		if (Union.striking(villager, level)) {
			reasons.add("striking");
		}

		if (Contracts.isHired(villager)) {
			reasons.add("hired");
		}

		return reasons;
	}

	/** {@link #mistreatment} as one line for the player. */
	public static Component mistreatmentText(List<String> reasons) {
		MutableComponent text = Component.empty();
		for (int i = 0; i < reasons.size(); i++) {
			text.append(i == 0 ? "" : ", ").append(ServerText.tr("fairtrade.affinity.reason." + reasons.get(i)));
		}

		return text;
	}
	/**
	 * The discount the villager gives this player for their bond, in tenths of a percent: in proportion to the points,
	 * max_discount_percent at the cap. None while the villager is mistreated, whatever the bond: a friend in a cell
	 * sells no cheaper.
	 *
	 * @param assessment  how the villager was found when a trade opened; null to look now
	 */
	public static int discountTenths(Villager villager, ServerLevel level, Player player, @Nullable TraderAssessment assessment) {
		if (!enabled() || villager.isBaby()) {
			return 0;
		}

		int tenths = ConfigManager.get().affinity.math().discountTenths(points(villager, player.getUUID()));
		return tenths > 0 && conditions(villager, level, assessment) != AffinityMath.Conditions.MISTREATED ? tenths : 0;
	}

	/**
	 * What the bond does to this villager's prices for this player: 1.0 for no change, 0.97 for 3% off. A part of the
	 * mod's change, so it stays within min_multiplier and max_multiplier and the price floor still holds.
	 */
	public static double priceMultiplier(Villager villager, ServerLevel level, Player player, @Nullable TraderAssessment assessment) {
		return 1.0 - discountTenths(villager, level, player, assessment) / 1000.0;
	}

	private static void gain(Villager villager, ServerLevel level, ServerPlayer player, AffinityMath.Source source, @Nullable TraderAssessment assessment) {
		if (!enabled() || villager.isBaby() || !villager.isAlive() || player.isSpectator()) {
			return;
		}

		// An outcast's village warms to them no more; one taken back warms slower, as off its shop, for the scar's days.
		if (Outcasts.outcast(villager, level, player)) {
			return;
		}

		AffinityMath math = ConfigManager.get().affinity.math();
		long today = today(level);
		AffinityMath.Bond saved = saved(villager, player.getUUID());
		AffinityMath.Conditions conditions = conditions(villager, level, assessment);
		if (conditions == AffinityMath.Conditions.DECENT && Outcasts.scarred(villager, level, player.getUUID())) {
			conditions = AffinityMath.Conditions.OFF_SHOP;
		}

		AffinityMath.Bond bond = math.gain(saved, today, source, conditions);
		if (bond == saved) {
			return;
		}

		save(villager, player.getUUID(), bond);
		AffinityMath.Band band = math.band(bond.points());
		if (band.ordinal() > math.band(math.cooled(saved, today).points()).ordinal()) {
			// A step closer: the villager shows it, no words needed; a friend is gladder than an acquaintance.
			villager.makeSound(band.ordinal() >= AffinityMath.Band.FRIEND.ordinal() ? SoundEvents.VILLAGER_CELEBRATE : SoundEvents.VILLAGER_YES);
			level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 2 + band.ordinal(), 0.3, 0.2, 0.3, 0.0);
			player.sendOverlayMessage(ServerText.tr("fairtrade.affinity.now." + band.key(), villager.getDisplayName()).withStyle(ChatFormatting.GREEN));
		}

		if (band.ordinal() >= AffinityMath.Band.FRIEND.ordinal()) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.FIRST_FRIEND);
		}

		if (bond.points() >= ConfigManager.get().affinity.cap) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.CLOSE_FRIEND);
		}
	}

	private static void save(Villager villager, UUID player, AffinityMath.Bond bond) {
		Map<UUID, AffinityMath.Bond> bonds = AffinityMath.with(BONDS.getOrElse(villager, Map.of()), player, bond);
		BONDS.set(villager, bonds.isEmpty() ? null : Map.copyOf(bonds));
		// The village this villager belongs to counts the player again.
		VillageTrust.onBond(villager, player);
	}

	/**
	 * What a villager tells the player who looks at it (Jade): how it treats that player, never anybody else, the
	 * discount that brings now, and the points if the viewer is in creative mode. Nothing while there is no bond.
	 *
	 * @param assessment  how the villager is found now; null to look
	 */
	public static void describe(CompoundTag data, Villager villager, @Nullable Player viewer, @Nullable TraderAssessment assessment) {
		if (!enabled() || viewer == null) {
			return;
		}

		double points = points(villager, viewer.getUUID());
		if (points <= 0.0) {
			return;
		}

		data.putString(BAND, ConfigManager.get().affinity.math().band(points).key());
		if (villager.level() instanceof ServerLevel level) {
			int discount = discountTenths(villager, level, viewer, assessment);
			if (discount > 0) {
				data.putInt(DISCOUNT, discount);
			} else {
				List<String> reasons = mistreatment(villager, level, assessment);
				if (!reasons.isEmpty() && ConfigManager.get().affinity.math().discountTenths(points) > 0) {
					data.putString(REASONS, String.join(",", reasons));
				}
			}
		}

		if (viewer.isCreative()) {
			data.putInt(POINTS, (int) Math.floor(points));
		}
	}
}
