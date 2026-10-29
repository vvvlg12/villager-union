package com.vvvlg.fairtrade.blueprint;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.network.SelectionFramePayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import org.jspecify.annotations.Nullable;

/**
 * Picking a building to save as a blueprint with a stick: right-click one corner block, then the opposite one, and
 * /fairtrade blueprint save &lt;name&gt; saves what lies between. Only for players who may save blueprints (operators,
 * or single player with cheats): for anyone else a stick stays a stick. For them the click doesn't reach the block, so
 * a corner can be a door or a bell. Kept on the server per player and never saved; the player's client is sent the
 * area to draw a frame round it, green when it fits a blueprint, red when it is too big.
 */
public final class BlueprintSelection {
	private static final Map<UUID, Selection> SELECTIONS = new HashMap<>();
	private static final int FITS_COLOR = 0xFF55FF55;
	private static final int TOO_BIG_COLOR = 0xFFFF5555;

	private BlueprintSelection() {
	}

	/** @param second  null while only the first corner is picked */
	public record Selection(ResourceKey<Level> dimension, BlockPos first, @Nullable BlockPos second) {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.blueprints.enabled && config.blueprints.stickSelection;
	}

	/** Whoever may save blueprints, the same as /fairtrade blueprint. */
	public static boolean mayUse(Player player) {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/** The blocks each way between two corners, both included. */
	public static Vec3i size(BlockPos from, BlockPos to) {
		return new Vec3i(Math.abs(to.getX() - from.getX()) + 1, Math.abs(to.getY() - from.getY()) + 1, Math.abs(to.getZ() - from.getZ()) + 1);
	}

	/** Whether an area of this size can be a blueprint: at most {@code limit} blocks each way. */
	public static boolean fits(Vec3i size, int limit) {
		return size.getX() <= limit && size.getY() <= limit && size.getZ() <= limit;
	}

	/** A colour typed as #RRGGBB, or the fallback when it isn't one. */
	public static int color(@Nullable String text, int fallback) {
		if (text == null) {
			return fallback;
		}

		String hex = text.trim().toLowerCase(Locale.ROOT);
		hex = hex.startsWith("#") ? hex.substring(1) : hex;
		if (!hex.matches("[0-9a-f]{6}")) {
			return fallback;
		}

		return 0xFF000000 | Integer.parseInt(hex, 16);
	}

	/**
	 * A right-click on a block, on either side, before the block reacts: with a stick, it picks a corner.
	 *
	 * @return PASS to let the game go on
	 */
	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.getMainHandItem().is(Items.STICK) || !enabled() || !mayUse(player)) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			pick(serverPlayer, serverLevel, hit.getBlockPos());
		}

		return InteractionResult.SUCCESS;
	}

	/** The next corner: the second after the first, then a new first. */
	public static void pick(ServerPlayer player, ServerLevel level, BlockPos pos) {
		Selection old = SELECTIONS.get(player.getUUID());
		boolean sameLevel = old != null && old.dimension().equals(level.dimension());
		// Holding the button down clicks the same block again and again: that changes nothing.
		if (sameLevel && pos.equals(old.second() != null ? old.second() : old.first())) {
			return;
		}

		Selection now = sameLevel && old.second() == null
			? new Selection(level.dimension(), old.first(), pos.immutable())
			: new Selection(level.dimension(), pos.immutable(), null);
		SELECTIONS.put(player.getUUID(), now);
		if (now.second() == null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.selection.first", pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.YELLOW));
		} else {
			Vec3i size = size(now.first(), now.second());
			int limit = ConfigManager.get().blueprints.maxSize;
			player.sendOverlayMessage(fits(size, limit)
				? ServerText.tr("fairtrade.selection.second", pos.getX(), pos.getY(), pos.getZ(), size.getX(), size.getY(), size.getZ())
					.withStyle(ChatFormatting.GREEN)
				: ServerText.tr("fairtrade.selection.too_big", size.getX(), size.getY(), size.getZ(), limit).withStyle(ChatFormatting.RED));
		}

		sendFrame(player, now);
	}

	/** Both corners, if the player picked them. */
	public static Optional<Selection> area(ServerPlayer player) {
		return Optional.ofNullable(SELECTIONS.get(player.getUUID())).filter(selection -> selection.second() != null);
	}

	/** Forgets the player's corners and takes the frame away; false if there were none. */
	public static boolean clear(ServerPlayer player) {
		if (SELECTIONS.remove(player.getUUID()) == null) {
			return false;
		}

		if (Platform.INSTANCE.canSend(player, SelectionFramePayload.TYPE)) {
			Platform.INSTANCE.send(player, SelectionFramePayload.HIDDEN);
		}

		return true;
	}

	public static void left(UUID player) {
		SELECTIONS.remove(player);
	}

	public static void clear() {
		SELECTIONS.clear();
	}

	private static void sendFrame(ServerPlayer player, Selection selection) {
		if (!Platform.INSTANCE.canSend(player, SelectionFramePayload.TYPE)) {
			return;
		}

		FairTradeConfig.Blueprints config = ConfigManager.get().blueprints;
		BlockPos second = selection.second() != null ? selection.second() : selection.first();
		int color = fits(size(selection.first(), second), config.maxSize)
			? color(config.selectionColor, FITS_COLOR)
			: color(config.selectionTooBigColor, TOO_BIG_COLOR);
		Platform.INSTANCE.send(player, new SelectionFramePayload(true, selection.dimension().identifier(), selection.first(), second, color));
	}
}
