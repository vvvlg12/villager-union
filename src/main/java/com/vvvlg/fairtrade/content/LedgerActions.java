package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.jobsite.LedgerBinding;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.network.LedgerBookPayload;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.platform.Platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

import org.jspecify.annotations.Nullable;

/**
 * Right-clicking a villager or a workstation with the ledger shows the same report as /fairtrade inspect and
 * highlights the shop area. Shift+right-click a workstation, then a villager, to send the villager to work there
 * (LedgerBinding). Handled through the loader's use events because they run before the villager opens its trading
 * screen and before workstations open their own menus.
 */
public final class LedgerActions {
	/** Each ledger click does its work twice a second at most: a looked-over shop is costly, a client may click every tick. */
	private static final long COOLDOWN_TICKS = 10L;
	private static final PlayerCooldown ENTITY = new PlayerCooldown(COOLDOWN_TICKS);
	private static final PlayerCooldown BLOCK = new PlayerCooldown(COOLDOWN_TICKS);
	private static final PlayerCooldown BOOK = new PlayerCooldown(COOLDOWN_TICKS);

	private LedgerActions() {
	}

	public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		if (!isUsable(player, hand) || !(entity instanceof AbstractVillager)) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && !ENTITY.busy(serverPlayer)) {
			if (player.isShiftKeyDown() && entity instanceof Villager villager && LedgerBinding.enabled()) {
				LedgerBinding.bind(serverPlayer, villager);
			} else if (entity instanceof Villager villager && Platform.INSTANCE.canSend(serverPlayer, LedgerBookPayload.TYPE)) {
				// With the mod on the client the book opens at the villager's page; the shop area lights up all the same.
				InspectService.Result result = InspectService.inspectEntity(villager, false);
				Platform.INSTANCE.send(serverPlayer, LedgerCatalog.book(serverPlayer, LedgerBookPayload.villagerPage(villager.getId())));
				if (result.shop() != null) {
					ShopHighlights.start(serverPlayer, result.shop());
				}

				level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
			} else {
				show(serverPlayer, InspectService.inspectEntity(entity, false));
			}
		}

		return InteractionResult.SUCCESS;
	}

	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (!isUsable(player, hand)) {
			return InteractionResult.PASS;
		}

		// The block -> POI mapping is static, so the client can tell a workstation apart as well.
		boolean workstation = PoiTypes.forState(level.getBlockState(hit.getBlockPos()))
			.map(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE))
			.orElse(false);
		if (!workstation) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel && !BLOCK.busy(serverPlayer)) {
			if (player.isShiftKeyDown() && LedgerBinding.enabled()) {
				LedgerBinding.select(serverPlayer, serverLevel, hit.getBlockPos());
			} else {
				show(serverPlayer, InspectService.inspectBlock(serverLevel, hit.getBlockPos()));
			}
		}

		return InteractionResult.SUCCESS;
	}

	/** Right-click in the air: the ledger opens as a book, for players with the mod. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		if (!isUsable(player, hand)) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			if (!Platform.INSTANCE.canSend(serverPlayer, LedgerBookPayload.TYPE)) {
				return InteractionResult.PASS;
			}

			if (BOOK.busy(serverPlayer)) {
				return InteractionResult.SUCCESS;
			}

			Platform.INSTANCE.send(serverPlayer, LedgerCatalog.book(serverPlayer, ""));
			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
		}

		return InteractionResult.SUCCESS;
	}

	private static boolean isUsable(Player player, InteractionHand hand) {
		return !player.isSpectator() && ConfigManager.get().features.ledger && FairTradeContent.isLedger(player.getItemInHand(hand));
	}

	private static void show(ServerPlayer player, InspectService.Result result) {
		result.lines().forEach(player::sendSystemMessage);
		if (result.shop() != null) {
			ShopHighlights.start(player, result.shop());
		}

		player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
	}
}
