package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.ElderSlatePayload;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import org.jspecify.annotations.Nullable;

/**
 * The elder's slate: sneak and right-click the elder with an empty hand. It "shows" it: no words spoken. "The village":
 * what its market lacks today and what is in demand, who keeps its laws. "You": the player's step, the bar to the next
 * one, and what moves it (friends, deeds, what is held against them). Without the mod on the client the same as lines
 * in the chat.
 */
public final class ElderSlate {
	/** The slate opens twice a second at most: each opening looks over the village. */
	private static final PlayerCooldown OPENED = new PlayerCooldown(10L);

	private ElderSlate() {
	}

	/**
	 * Sneak + right-click on the elder: with an empty main hand the slate opens; an outcast holding goods of the penance
	 * gives them; anyone else holding a good the village needs today gives a parcel of it ({@link ElderGifts}).
	 */
	public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || player.isSpectator() || !(entity instanceof Villager villager)
			|| !(level instanceof ServerLevel serverLevel) || !Elders.isElder(villager, serverLevel)) {
			return InteractionResult.PASS;
		}

		ItemStack held = player.getMainHandItem();
		if (!held.isEmpty()) {
			BlockPos bell = Laws.bellOf(villager, serverLevel);
			if (bell == null || !(player instanceof ServerPlayer serverPlayer)) {
				return InteractionResult.PASS;
			}

			if (Outcasts.penance(serverLevel, bell, player) != null) {
				Outcasts.give(serverPlayer, serverLevel, villager, held);
				return InteractionResult.SUCCESS;
			}

			return ElderGifts.give(serverPlayer, serverLevel, villager, bell, held) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			open(serverPlayer, serverLevel, villager);
		}

		return InteractionResult.SUCCESS;
	}

	/** Shows the player the slate of this village's elder: its screen with the mod on the client, else lines in the chat. */
	public static void open(ServerPlayer player, ServerLevel level, Villager elder) {
		BlockPos bell = Laws.bellOf(elder, level);
		if (bell == null || OPENED.busy(player)) {
			return;
		}

		elder.getLookControl().setLookAt(player);
		ElderSlatePayload slate = slate(level, bell, elder, player);
		if (Platform.INSTANCE.canSend(player, ElderSlatePayload.TYPE)) {
			Platform.INSTANCE.send(player, slate);
			return;
		}

		lines(slate).forEach(player::sendSystemMessage);
	}

	/** What the slate shows this player about the village of this bell. */
	public static ElderSlatePayload slate(ServerLevel level, BlockPos bell, Villager elder, ServerPlayer player) {
		FairTradeConfig config = ConfigManager.get();
		boolean exact = player.isCreative();
		MarketView market = Markets.viewAt(level, bell, config);
		int gifts = ElderGifts.left(level, bell, player);
		// While the village takes parcels, each need comes as many as a parcel of it holds; else one of each.
		List<ItemStack> needs = new ArrayList<>();
		if (market != null) {
			market.needs().forEach(good -> needs.add(good.item().copyWithCount(gifts > 0 ? Math.max(1, ElderGifts.parcel(level, bell, good.item())) : 1)));
		}

		VillageLaws laws = Ownership.isSolo(level.getServer()) ? null : Ownership.current(level, bell);
		Component keeper = laws != null && laws.owner().isPresent() ? Component.literal(laws.ownerName()) : Component.empty();
		TrustMath.Penance penance = Outcasts.penance(level, bell, player);
		return new ElderSlatePayload(ServerText.tr("fairtrade.tablet.village", bell.getX(), bell.getZ()), Elders.title(elder), exact, keeper, needs,
			market != null ? market.demand() : List.of(), you(level, bell, player, exact, config), penance != null ? Outcasts.missing(penance) : List.of(),
			(int) Outcasts.scarDaysLeft(level, bell, player.getUUID()), gifts);
	}

	private static ElderSlatePayload.You you(ServerLevel level, BlockPos bell, ServerPlayer player, boolean exact, FairTradeConfig config) {
		VillageTrust.View view = VillageTrust.view(level, bell, player);
		TrustMath math = config.trust.math();
		int friends = 0;
		int adults = 0;
		for (Villager villager : Union.villagersOf(level, bell)) {
			if (villager.isBaby()) {
				continue;
			}

			adults++;
			if (Affinity.enabled() && Affinity.band(villager, player.getUUID()).ordinal() >= AffinityMath.Band.FRIEND.ordinal()) {
				friends++;
			}
		}

		int of = Math.clamp(adults, config.trust.friendsMin, Math.max(config.trust.friendsMin, config.trust.friendsMax));
		if (view == null) {
			return new ElderSlatePayload.You("", 0, 0, 0, friends, of, 0, (int) config.trust.deedsCap, 0, config.rallies.threshold, false);
		}

		boolean top = view.step() == TrustMath.Step.KEEPER;
		return new ElderSlatePayload.You(view.step().key(), (int) Math.round(view.progress() * 100.0), exact ? (int) Math.floor(view.trust()) : 0,
			exact && !top ? (int) Math.ceil(math.threshold(view.step().next())) : 0, friends, of, (int) Math.round(view.standing().deeds()),
			(int) config.trust.deedsCap, view.grievance(), config.rallies.threshold, view.standing().floor() >= 1.0);
	}

	/** How much the deeds are, in a word: none, a little, some, a lot (a share of deeds_cap); bad ones below nothing. */
	public static String deedsWord(int deeds, int cap) {
		if (deeds < 0) {
			return "bad";
		}

		double share = cap <= 0 ? 0.0 : deeds / (double) cap;
		return deeds == 0 ? "none" : share < 0.25 ? "little" : share < 0.6 ? "some" : "lot";
	}

	/** What is held against the player, in a word: nothing, a little, a lot (from half the rally threshold). */
	public static String grievanceWord(int points, int threshold) {
		return points <= 0 ? "nothing" : points * 2 < threshold ? "little" : "lot";
	}

	/** The slate as chat lines, for a client without the mod. */
	static List<Component> lines(ElderSlatePayload slate) {
		List<Component> lines = new ArrayList<>();
		lines.add(ServerText.tr("fairtrade.elder.slate.chat", slate.elder(), slate.where()).withStyle(ChatFormatting.GOLD));
		if (!slate.keeper().getString().isEmpty()) {
			lines.add(ServerText.tr("fairtrade.elder.slate.keeper", slate.keeper()));
		}

		MutableComponent needs = ServerText.tr("fairtrade.elder.slate.needs");
		if (slate.needs().isEmpty()) {
			needs.append(ServerText.tr("fairtrade.elder.slate.needs.none"));
		}

		for (int i = 0; i < slate.needs().size(); i++) {
			needs.append(i == 0 ? Component.empty() : Component.literal(", ")).append(slate.needs().get(i).getHoverName());
		}

		lines.add(needs);
		if (!slate.needs().isEmpty() && slate.gifts() > 0) {
			MutableComponent parcels = ServerText.tr("fairtrade.elder.slate.gifts", slate.gifts());
			for (int i = 0; i < slate.needs().size(); i++) {
				ItemStack good = slate.needs().get(i);
				parcels.append(i == 0 ? Component.literal(" ") : Component.literal(", ")).append(good.getCount() + " ").append(good.getHoverName());
			}

			lines.add(parcels.withStyle(ChatFormatting.GRAY));
		} else if (!slate.needs().isEmpty() && slate.gifts() != ElderGifts.NOT_TAKEN) {
			lines.add(ServerText.tr(slate.gifts() == ElderGifts.FULL ? "fairtrade.gift.full" : "fairtrade.gift.day_done").withStyle(ChatFormatting.GRAY));
		}
		ElderSlatePayload.You you = slate.you();
		if (!you.step().isEmpty()) {
			lines.add(ServerText.tr("fairtrade.elder.slate.you", ServerText.tr("fairtrade.trust.step." + you.step()), you.progress() + "%").withStyle(ChatFormatting.AQUA));
			lines.add(ServerText.tr("fairtrade.elder.slate.friends", you.friends(), you.of()));
			lines.add(ServerText.tr("fairtrade.elder.slate.deeds", ServerText.tr("fairtrade.elder.slate.deeds." + deedsWord(you.deeds(), you.deedsCap()))));
			lines.add(ServerText.tr("fairtrade.elder.slate.grievance",
				ServerText.tr("fairtrade.elder.slate.grievance." + grievanceWord(you.grievance(), you.threshold()))));
			if (you.remembered()) {
				lines.add(ServerText.tr("fairtrade.elder.slate.remembered"));
			}
		}

		if (!slate.penance().isEmpty()) {
			MutableComponent penance = ServerText.tr("fairtrade.elder.slate.penance");
			for (int i = 0; i < slate.penance().size(); i++) {
				ItemStack good = slate.penance().get(i);
				penance.append(i == 0 ? Component.literal(" ") : Component.literal(", ")).append(good.getCount() + " ").append(good.getHoverName());
			}

			lines.add(penance.withStyle(ChatFormatting.RED));
		}

		if (slate.scarDays() > 0) {
			lines.add(ServerText.tr("fairtrade.elder.slate.scar", slate.scarDays()).withStyle(ChatFormatting.GRAY));
		}

		return lines;
	}
}
