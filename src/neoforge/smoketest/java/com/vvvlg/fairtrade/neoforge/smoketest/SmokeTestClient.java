package com.vvvlg.fairtrade.neoforge.smoketest;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.ShowcaseBlock;
import com.vvvlg.fairtrade.content.ShowcaseBlockEntity;
import com.vvvlg.fairtrade.content.Showcases;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.platform.Platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * The client half of the smoke test (`runClient -Pfairtrade.smoke=client`, in a copy of the world the server half
 * made): the client mixins apply, a trade brings the status badge over the trading screen, a showcase gets the
 * librarian's goods, the market board and the settings screen open from the server's payloads. Takes screenshots,
 * prints "SMOKE PASSED" or "SMOKE FAILED" and quits.
 */
@Mod(value = "fairtrade_smoketest", dist = Dist.CLIENT)
public final class SmokeTestClient {
	private static final Logger LOG = LoggerFactory.getLogger("fairtrade-smoke");
	private static final BlockPos BASE = new BlockPos(0, 250, 0);
	private static final BlockPos BOARD = BASE.offset(-3, 0, -3);
	/** In front of the villager, to the player's left. */
	private static final BlockPos SHOWCASE = BASE.offset(-1, 0, -1);

	private final List<String> failures = new ArrayList<>();
	private int ticksInWorld;
	private boolean done;

	public SmokeTestClient() {
		if ("client".equals(System.getProperty("fairtrade.smoke"))) {
			NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> this.tick(Minecraft.getInstance()));
		}
	}

	private void tick(Minecraft minecraft) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (this.done || minecraft.player == null || server == null) {
			return;
		}

		try {
			switch (++this.ticksInWorld) {
				case 30 -> server.execute(() -> {
					// Working hours, and a showcase in front of the librarian: it shows what the librarian sells.
					ServerLevel level = server.overworld();
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set 5000");
					BlockState counter = FairTradeContent.showcase().defaultBlockState().setValue(ShowcaseBlock.FACING, Direction.NORTH);
					level.setBlockAndUpdate(SHOWCASE, counter);
					if (level.getBlockEntity(SHOWCASE) instanceof ShowcaseBlockEntity showcase) {
						Showcases.update(level, SHOWCASE, counter, showcase, ConfigManager.get());
					}
				});
				case 40 -> {
					MixinEnvironment.getCurrentEnvironment().audit();
					server.execute(() -> {
						ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
						ServerLevel level = server.overworld();
						player.teleportTo(level, BASE.getX() + 0.5, BASE.getY(), BASE.getZ() - 2.5, Set.of(), 0.0F, 20.0F, true);
						Villager villager = level.getEntitiesOfClass(Villager.class, new AABB(BASE).inflate(8)).getFirst();
						villager.mobInteract(player, InteractionHand.MAIN_HAND);
					});
				}
				case 80 -> {
					TraderStatusPayload badge = TradeStatusBadge.current();
					this.check(minecraft.gui.screen() instanceof MerchantScreen, "the trading screen opened: " + minecraft.gui.screen());
					this.check(badge != null, "the status badge arrived: " + badge);
					this.screenshot(minecraft, "smoke_trade");
					minecraft.gui.setScreen(null);
				}
				case 85 -> {
					this.check(minecraft.level != null && minecraft.level.getBlockEntity(SHOWCASE) instanceof ShowcaseBlockEntity showcase
						&& !showcase.shown().getFirst().isEmpty(), "the showcase came to the client with the librarian's goods");
					this.screenshot(minecraft, "smoke_showcase");
				}
				case 90 -> {
					minecraft.gui.setScreen(null);
					server.execute(() -> {
						ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
						server.overworld().setBlockAndUpdate(BOARD, BuiltInRegistries.BLOCK.getValue(FairTrade.id("market_board")).defaultBlockState());
						MarketBoard.open(player, BOARD);
					});
				}
				case 130 -> {
					this.check(minecraft.gui.screen() instanceof MarketBoardScreen board && board.market().isPresent(),
						"the market board opened with the warehouse: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_board");
					minecraft.gui.setScreen(null);
					server.execute(() -> server.getCommands().performPrefixedCommand(
						server.getPlayerList().getPlayers().getFirst().createCommandSourceStack(), "fairtrade config"));
				}
				case 170 -> {
					this.check(minecraft.gui.screen() instanceof ConfigScreen, "/fairtrade config opened the settings: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_config");
				}
				case 180 -> {
					minecraft.gui.setScreen(null);
					server.execute(() -> {
						ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
						Platform.INSTANCE.send(player, LedgerCatalog.book(player, ""));
					});
				}
				case 210 -> {
					this.check(minecraft.gui.screen() instanceof LedgerBookScreen, "the ledger book opened: " + minecraft.gui.screen());
					this.screenshot(minecraft, "smoke_ledger");
					if (minecraft.gui.screen() instanceof LedgerBookScreen book) {
						book.openProfession(Identifier.withDefaultNamespace("librarian"));
					}
				}
				case 225 -> {
					this.screenshot(minecraft, "smoke_ledger_librarian");
					// The blueprint's blocks come back from the server: both ways of the network work.
					if (minecraft.gui.screen() instanceof LedgerBookScreen book) {
						book.openBlueprint(FairTrade.id("demo_library"));
					}
				}
				case 255 -> {
					this.check(minecraft.gui.screen() instanceof LedgerBookScreen book && book.plan(FairTrade.id("demo_library")) != null,
						"the demo library blueprint's blocks came to the book");
					this.screenshot(minecraft, "smoke_ledger_blueprint");
					// The ghost in the world, drawn through NeoForge's custom geometry event.
					if (minecraft.gui.screen() instanceof LedgerBookScreen book && book.showInWorld() && minecraft.player != null) {
						// In front of the player, beyond the villager.
						BlockPos ahead = minecraft.player.blockPosition().relative(minecraft.player.getDirection(), 9);
						BlueprintGhost.current().placeAt(ahead.offset(-3, 0, -3), Rotation.NONE);
					}
				}
				case 270 -> {
					BlueprintGhost ghost = BlueprintGhost.current();
					this.check(ghost != null && ghost.total() > 100 && !ghost.following(), "the blueprint's ghost stands in the world: "
						+ (ghost != null ? ghost.done() + " of " + ghost.total() : "none"));
					this.screenshot(minecraft, "smoke_ghost");
					BlueprintGhost.hide();
				}
				case 285 -> this.finish(minecraft);
				default -> {
				}
			}
		} catch (Throwable t) {
			LOG.error("SMOKE client step failed", t);
			this.failures.add("exception: " + t);
			this.finish(minecraft);
		}
	}

	private void screenshot(Minecraft minecraft, String name) {
		Screenshot.grab(minecraft.gameDirectory, name + ".png", minecraft.gameRenderer.mainRenderTarget(), 1, message -> {
		});
	}

	private void check(boolean condition, String what) {
		if (condition) {
			LOG.info("SMOKE ok: {}", what);
		} else {
			LOG.error("SMOKE not ok: {}", what);
			this.failures.add(what);
		}
	}

	private void finish(Minecraft minecraft) {
		this.done = true;
		if (this.failures.isEmpty()) {
			LOG.info("SMOKE PASSED (client)");
		} else {
			LOG.error("SMOKE FAILED (client): {}", this.failures);
		}

		minecraft.stop();
	}
}
