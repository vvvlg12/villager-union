package com.vvvlg.fairtrade.contract;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import org.jspecify.annotations.Nullable;

/** Right-clicking a villager with a labor contract hires it, or cancels the contract if it already works for you. */
public final class ContractActions {
	private ContractActions() {
	}

	public static void register() {
		UseEntityCallback.EVENT.register(ContractActions::onUseEntity);
	}

	// Runs before Villager#mobInteract, so the trading screen doesn't open.
	private static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		if (player.isSpectator() || !(entity instanceof Villager villager) || !FairTradeContent.isLaborContract(player.getItemInHand(hand))) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			if (!ConfigManager.get().features.contract) {
				return InteractionResult.PASS;
			}

			Contracts.use(serverPlayer, villager, player.getItemInHand(hand));
		}

		return InteractionResult.SUCCESS;
	}
}
