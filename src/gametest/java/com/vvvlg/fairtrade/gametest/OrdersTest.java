package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.client.OrderFormScreen;
import com.vvvlg.fairtrade.client.SpecialOrderButton;
import com.vvvlg.fairtrade.command.Workshops;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.network.OrderFormPayload;
import com.vvvlg.fairtrade.network.OrderQuotePayload;
import com.vvvlg.fairtrade.network.Signature;
import com.vvvlg.fairtrade.order.OrderForm;
import com.vvvlg.fairtrade.order.OrderState;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.order.Quality;
import com.vvvlg.fairtrade.trader.TradeController;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;

/**
 * A special order from a master weaponsmith in the demo's weaponsmith workshop: quoted when a trade opens (the trading
 * screen's Special order button opens its form), signed with the mouse on the form for a ticket, the villager sells
 * nothing while it works on it (going round its stations); the ticket reads as the form with the days left. Handed to the
 * master with the rest of the price once ready, the form opens again to sign for it; signed, the master holds up an
 * enchanted diamond weapon better than any trade for a moment, then hands it over, and the ticket stays, stamped DONE
 * with both signatures. Then a second weaponsmith shares the forge: the two never work at the same station at once.
 * Last, a villager that dies with an order drops the deposit. Screenshots: the form, the ticket and the receipt.
 */
public class OrdersTest implements FabricClientGameTest {
	private static final BlockPos ORIGIN = new BlockPos(0, 200, 900);
	private static final BlockPos BELL = ORIGIN.offset(0, 0, -6);
	/** The cartographer's workshop, beside the weaponsmith's. */
	private static final BlockPos MAPS = ORIGIN.offset(24, 0, 0);
	/** The second weaponsmith's grindstone, in the counter beside the first one's. */
	private static final BlockPos SECOND = ORIGIN.offset(-2, 0, 0);

	/** A signature as the client would send it. */
	private static final List<Integer> SIGNATURE = List.of(Signature.point(4, 20, true), Signature.point(30, 6, false), Signature.point(60, 24, false));

	private UUID master;
	private UUID second;
	/** The first order's ticket, as the player got it. */
	private ItemStack ticket = ItemStack.EMPTY;
	/** The open ticket of the order the stalled master holds, taken out of the inventory. */
	private ItemStack open = ItemStack.EMPTY;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a " + (ORIGIN.getX() + 0.5) + " 205 " + (ORIGIN.getZ() - 4.5) + " 0 10");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Workshops.build(level, new Workshops.Frame(ORIGIN, Rotation.NONE), Workshops.ALL.getFirst());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				// Where the player watches from, in front of the workshop: not over the void.
				for (BlockPos pos : BlockPos.betweenClosed(ORIGIN.offset(-1, -1, -5), ORIGIN.offset(1, -1, -3))) {
					level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				}
			});
			server.runCommand("tp @a " + (ORIGIN.getX() + 0.5) + " 200 " + (ORIGIN.getZ() - 4.5) + " 0 10");
			context.waitTicks(5);
			server.runOnServer(s -> {
				BlockPos counter = ORIGIN.offset(Workshops.COUNTER);
				Villager villager = this.spawn(s.overworld(), counter, ORIGIN);
				villager.setVillagerData(villager.getVillagerData().withLevel(5));
				this.master = villager.getUUID();
			});
			context.waitTicks(20);

			ItemStack ticket = this.order(context, server);
			this.ticket = ticket.copy();
			this.collect(context, server, ticket);
			this.sharedForge(context, server);
			this.deposit(context, server);
			this.mapsOnlyAtTheHandOver(context, server);
		}
	}

	private Villager spawn(ServerLevel level, BlockPos at, BlockPos workstation) {
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, VillagerProfession.WEAPONSMITH, workstation,
			PoiTypes.WEAPONSMITH, false);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager;
	}

	/**
	 * A trade with the master quotes an order (the button, not an offer row, for a client with the mod). Unsigned or
	 * without the deposit it isn't taken; signed on its form, the player gets the ticket with their signature, and the
	 * master works on it and won't trade. The ticket reads as the form, with the days left.
	 */
	private ItemStack order(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			require(!TradeController.onVillagerTradeStart(villager, player), "the master refused to trade");
			require(villager.getOffers().stream().noneMatch(Orders::isOrderOffer), "the order is an offer row for a client with the mod");
			player.getInventory().clearContent();
			Orders.accept(player, villager, SIGNATURE);
			require(Orders.STATE.get(villager) == null, "the order was taken without the deposit");
			player.getInventory().add(new ItemStack(Items.EMERALD, 64));
			Orders.accept(player, villager, List.of());
			Orders.accept(player, villager, List.of(Signature.point(Signature.WIDTH + 5, 0, true)));
			require(Orders.STATE.get(villager) == null, "the order was taken without a signature");
			Orders.sendQuote(villager, player, 0);
		});

		// The form, from the quote the trading screen's button opens it with: signed with the mouse, then Sign.
		for (int waited = 0; context.computeOnClient(mc -> SpecialOrderButton.current() == null); waited += 2) {
			require(waited < 100, "no quote for the Special order button");
			context.waitTicks(2);
		}

		context.runOnClient(mc -> {
			OrderQuotePayload quote = SpecialOrderButton.current();
			require(quote.available(), "the master can't take an order: " + quote.reason().getString());
			mc.gui.setScreen(new OrderFormScreen(OrderFormPayload.draft(quote)));
		});
		context.waitTicks(2);
		context.runOnClient(mc -> {
			OrderFormScreen form = (OrderFormScreen) mc.gui.screen();
			require(form.mode() == OrderForm.Mode.SIGN_ORDER, "the form isn't to sign: " + form.mode());
			Arena.sign(form, form.customerX(), form.customerY());
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_order_form");
		Arena.press(context, "fairtrade.petition.sign");
		for (int waited = 0; !server.computeOnServer(s -> Orders.inProgress(Arena.villager(s, this.master)) != null); waited += 2) {
			require(waited < 100, "signing the form didn't place the order");
			context.waitTicks(2);
		}

		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the form stayed open after signing");
		ItemStack ticket = server.computeOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			require(count(player.getInventory(), new ItemStack(Items.EMERALD)) == 64 - Orders.STATE.get(villager).deposit(), "the deposit was not taken right");
			require(Crafting.jobs(villager).isEmpty(), "the order was taken for something to make again");
			ItemStack taken = ItemStack.EMPTY;
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				if (Orders.isTicket(player.getInventory().getItem(slot))) {
					taken = player.getInventory().getItem(slot).copy();
				}
			}

			require(!taken.isEmpty(), "no ticket for the order");
			require(!Orders.signatures(taken).getFirst().isEmpty(), "the ticket doesn't keep the signature");
			AdvancementsTest.require(player, FairTradeAdvancements.SPECIAL_ORDER);
			require(TradeController.onVillagerTradeStart(villager, player), "the master trades while working on the order");
			return taken;
		});

		// Right-click with the ticket: the form to read, the days left on it.
		server.runOnServer(s -> {
			ServerPlayer player = Arena.player(s);
			player.setItemInHand(InteractionHand.MAIN_HAND, ticket.copy());
			require(GameEvents.useItem(player, s.overworld(), InteractionHand.MAIN_HAND).consumesAction(), "using the ticket did nothing");
		});
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof OrderFormScreen); waited += 2) {
			require(waited < 100, "the ticket's form didn't open");
			context.waitTicks(2);
		}

		require(context.computeOnClient(mc -> ((OrderFormScreen) mc.gui.screen()).mode() == OrderForm.Mode.READ), "the ticket's form isn't only to read");
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_order_ticket");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		return ticket;
	}

	/**
	 * The last half minute of the work: the master goes round its stations meanwhile. A ticket without the rest of the
	 * price gets nothing; with it, the form to sign for the order, and nothing without the signature. Signed for, an
	 * enchanted diamond weapon, and the ticket stays stamped DONE with both signatures.
	 */
	private void collect(ClientGameTestContext context, TestServerContext server, ItemStack ticket) {
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			OrderState order = Orders.STATE.get(villager);
			Orders.STATE.set(villager, new OrderState(order.id(), order.orderer(), order.deposit(), order.remainder(), order.duration() - 600,
				order.duration(), 0, 0, 0, List.of(), 0L, -1L, 0L));
		});

		boolean atWork = false;
		boolean ready = false;
		for (int waited = 0; waited < 1200 && !ready; waited += 10) {
			// The order offer is gone within a second of the trade.
			if (waited >= 30) {
				server.runOnServer(s -> require(!Arena.villager(s, this.master).getOffers().stream().anyMatch(Orders::isOrderOffer),
					"the order offer stayed after the trade"));
			}
			atWork |= server.computeOnServer(s -> WorkRoutine.atWork(Arena.villager(s, this.master)));
			ready = server.computeOnServer(s -> Orders.STATE.get(Arena.villager(s, this.master)).ready());
			context.waitTicks(10);
		}

		require(ready, "the order is not ready: " + server.computeOnServer(s -> Orders.STATE.get(Arena.villager(s, this.master))));
		require(atWork, "the master didn't go round its stations while working on the order");

		int remainder = server.computeOnServer(s -> Orders.STATE.get(Arena.villager(s, this.master)).remainder());
		int id = server.computeOnServer(s -> Orders.STATE.get(Arena.villager(s, this.master)).id());
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			ServerLevel level = s.overworld();
			player.getInventory().clearContent();
			player.setItemInHand(InteractionHand.MAIN_HAND, ticket.copy());
			require(Orders.onUseEntity(player, level, InteractionHand.MAIN_HAND, villager, null) != InteractionResult.PASS, "the ticket did nothing");
			require(Orders.STATE.get(villager) != null && Orders.isTicket(player.getMainHandItem()), "the order was given without the rest of the price");

			player.getInventory().add(new ItemStack(Items.EMERALD, remainder + 6));
			// Signed for with rubbish, or not at all: nothing.
			Orders.receive(player, villager, id, List.of());
			Orders.receive(player, villager, id, List.of(-1));
			require(!Orders.isShown(villager.getMainHandItem()) && Orders.STATE.get(villager) != null, "the order was handed over without a signature");
			// The ticket handed over: the form opens to sign for it, nothing handed over yet.
			Orders.onUseEntity(player, level, InteractionHand.MAIN_HAND, villager, null);
			require(!Orders.isShown(villager.getMainHandItem()), "the master holds the order up before it was signed for");
		});
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof OrderFormScreen form && form.mode() == OrderForm.Mode.SIGN_RECEIPT);
			waited += 2) {
			require(waited < 100, "handing the ticket over didn't open the form to sign for the order");
			context.waitTicks(2);
		}

		context.waitTicks(2);
		context.runOnClient(mc -> {
			OrderFormScreen form = (OrderFormScreen) mc.gui.screen();
			Arena.sign(form, form.receivedX(), form.receivedY());
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_order_receipt");
		Arena.press(context, "fairtrade.petition.sign");
		for (int waited = 0; !server.computeOnServer(s -> Orders.isShown(Arena.villager(s, this.master).getMainHandItem())); waited += 2) {
			require(waited < 60, "signing for the order didn't start the handing over");
			context.waitTicks(2);
		}

		// Held up for everybody to see first: nothing paid or given yet.
		require(server.computeOnServer(s -> Orders.STATE.get(Arena.villager(s, this.master)) != null), "the order was given out at once");
		context.waitTicks(70);
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			require(!Orders.isShown(villager.getMainHandItem()), "the master still holds the order up");
			require(Orders.STATE.get(villager) == null, "the order was not given out");
			require(count(player.getInventory(), new ItemStack(Items.EMERALD)) == 6, "the rest of the price was not taken right");
			ItemStack stamped = ItemStack.EMPTY;
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				if (Orders.isTicket(player.getInventory().getItem(slot))) {
					stamped = player.getInventory().getItem(slot);
				}
			}

			require(Orders.isDone(stamped), "the ticket was not kept, stamped DONE");
			require(Orders.signatures(stamped).stream().noneMatch(List::isEmpty), "the stamped ticket hasn't both signatures: " + Orders.signatures(stamped));
			ItemStack weapon = find(player.getInventory());
			require(!weapon.isEmpty(), "no diamond sword or axe was given");
			ItemEnchantments enchantments = weapon.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
			require(enchantments.size() >= 3, "the weapon has " + enchantments.size() + " enchantments, fewer than three");
			int durability = new ItemStack(weapon.getItem()).getMaxDamage();
			require(weapon.getMaxDamage() >= durability * 3 / 2, "the weapon's durability " + weapon.getMaxDamage() + " is not raised from " + durability);
			require(weapon.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().size() >= 2, "the weapon says nothing of how it came out and who made it");
			require(TradeController.onVillagerTradeStart(villager, player) == false, "the master doesn't trade after the order");
			// The stamped ticket is paper to the master now: the trade opens.
			player.setItemInHand(InteractionHand.MAIN_HAND, stamped.copy());
			require(Orders.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null) == InteractionResult.PASS,
				"the stamped ticket still works on the master");
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
	}

	/**
	 * A second weaponsmith with its grindstone in the same counter shares the forge (one lava cauldron, one anvil):
	 * both store rules count it, and the two are never at the same station at once, one waiting for the other.
	 */
	private void sharedForge(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(SECOND,
			Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR)));
		context.waitTicks(5);
		server.runOnServer(s -> {
			Villager villager = this.spawn(s.overworld(), SECOND.offset(0, 0, 1), SECOND);
			this.second = villager.getUUID();
		});
		context.waitTicks(20);

		FairTradeConfig.Crafting crafting = ConfigManager.get().crafting;
		double store = crafting.storeMinutes;
		double shop = crafting.shopMinutes;
		double stall = crafting.stallMinutes;
		crafting.storeMinutes = 0.75;
		crafting.shopMinutes = 0.75;
		crafting.stallMinutes = 0.75;
		try {
			server.runOnServer(s -> {
				for (UUID id : List.of(this.master, this.second)) {
					Villager villager = Arena.villager(s, id);
					villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.IRON_SWORD), 1, 1, 0.05F));
					MerchantOffer sword = villager.getOffers().getLast();
					villager.notifyTrade(sword);
					require(!Crafting.jobs(villager).isEmpty(), "weaponsmith " + id + " doesn't make the sword: "
						+ Crafting.lacks(s.overworld(), villager, Items.IRON_SWORD));
				}
			});

			List<String> clashes = new ArrayList<>();
			int waited = 0;
			int bothAtWork = 0;
			int firstAtWork = 0;
			int secondAtWork = 0;
			for (int tick = 0; tick < 900; tick++) {
				context.waitTicks(1);
				Pair pair = server.computeOnServer(s -> new Pair(WorkRoutine.atWorkOf(Arena.villager(s, this.master)),
					WorkRoutine.atWorkOf(Arena.villager(s, this.second))));
				if (pair.first() != null) {
					firstAtWork++;
				}

				if (pair.second() != null) {
					secondAtWork++;
				}

				if (pair.first() == null || pair.second() == null) {
					continue;
				}

				bothAtWork++;
				if (pair.first().station() != null && pair.first().station().equals(pair.second().station())) {
					clashes.add("tick " + tick + " at " + pair.first().station());
				}

				if (pair.first().target() == null && pair.second().station() != null || pair.second().target() == null && pair.first().station() != null) {
					waited++;
				}
			}

			require(bothAtWork > 100, "the two weaponsmiths weren't at work together: " + firstAtWork + " and " + secondAtWork + " ticks at work");
			require(clashes.isEmpty(), "two weaponsmiths at one station: " + clashes);
			// More than the moment between two steps: one waited while the other worked.
			require(waited > 20, "neither weaponsmith waited for the other: " + waited + " ticks");
		} finally {
			crafting.storeMinutes = store;
			crafting.shopMinutes = shop;
			crafting.stallMinutes = stall;
		}
	}

	private record Pair(WorkRoutine.AtWork first, WorkRoutine.AtWork second) {
	}

	/**
	 * Found in the 0.4.2 review: a master away from its shop can't go on with the order, so it trades as on a break, but
	 * its order's tick closed the trade a second later as if the break were over. Opened the way a right-click does,
	 * the trade stays open two seconds on, with all the offers on sale.
	 */
	private void stalledTrades(ClientGameTestContext context, TestServerContext server) {
		BlockPos away = ORIGIN.offset(-30, 0, 0);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (BlockPos pos : BlockPos.betweenClosed(away.offset(-2, -1, -2), away.offset(2, -1, 2))) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			}

			Villager villager = Arena.villager(s, this.master);
			require(Orders.working(villager) != null, "the master is on a break from its second order, not at work");
			villager.teleportTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
		});
		server.runCommand("tp @a " + (away.getX() + 0.5) + " " + away.getY() + " " + (away.getZ() + 2.5) + " 180 10");
		context.waitTicks(5);
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			this.open = this.openTicket(player);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			villager.mobInteract(player, InteractionHand.MAIN_HAND);
			require(villager.getTradingPlayer() == player, "the stalled master didn't trade");

			// An order's offer row, as a player without the mod gets it, priced with every discount already: vanilla's
			// hero discount came off it a second time (found in the 0.4.2 review). Vanilla's part as at a trade's start,
			// then the mod's.
			MerchantOffer order = new MerchantOffer(new ItemCost(Items.EMERALD, 10), this.ticket.copy(), 1, 0, 0.0F);
			villager.getOffers().add(order);
			player.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 20 * 60, 0));
			order.addToSpecialPriceDiff(-PriceFloor.heroDiscount(10, 0));
			TradeController.applySession(villager, player);
			require(order.getCostA().getCount() == 10, "the hero got the order's discount twice: " + order.getCostA().getCount() + " emeralds, not 10");
			player.removeEffect(MobEffects.HERO_OF_THE_VILLAGE);
		});
		context.waitTicks(40);
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			require(villager.getTradingPlayer() == player && player.containerMenu instanceof MerchantMenu,
				"the stalled master's trade was closed: " + player.containerMenu);
			require(Orders.offersOnSale(villager) == Integer.MAX_VALUE, "the stalled master sells only some of its offers");
			player.closeContainer();

			// The ticket brought back the same day: too early to cancel, the order stays.
			player.setItemInHand(InteractionHand.MAIN_HAND, this.open);
			require(Orders.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null).consumesAction(), "the ticket did nothing");
			require(Orders.inProgress(villager) != null, "the stalled order was cancelled the day it stalled");
		});

		// A day on, standing still all the while: the ticket cancels it, the deposit comes back, the ticket is stamped.
		ConfigManager.get().orders.cancelAfterDays = 1;
		server.runCommand("time add 24000");
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			int deposit = Orders.STATE.get(villager).deposit();
			int before = count(player.getInventory(), new ItemStack(Items.EMERALD));
			require(Orders.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null).consumesAction(), "the ticket did nothing");
			require(Orders.STATE.get(villager) == null, "the order that stood still a day was not cancelled");
			require(count(player.getInventory(), new ItemStack(Items.EMERALD)) == before + deposit, "the deposit of " + deposit + " didn't come back");
			require(Orders.isCancelled(player.getMainHandItem()), "the ticket isn't stamped CANCELLED");
			villager.teleportTo(ORIGIN.getX() + 0.5 + Workshops.COUNTER.getX(), ORIGIN.getY() + Workshops.COUNTER.getY(), ORIGIN.getZ() + 0.5 + Workshops.COUNTER.getZ());
		});
		ConfigManager.get().orders.cancelAfterDays = new FairTradeConfig.Orders().cancelAfterDays;
		server.runCommand("tp @a " + (ORIGIN.getX() + 0.5) + " 200 " + (ORIGIN.getZ() - 4.5) + " 0 10");
		context.waitTicks(5);

		// A new order for the part after this one.
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			ServerPlayer player = Arena.player(s);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			require(!TradeController.onVillagerTradeStart(villager, player), "the master refused to trade after the cancelled order");
			Orders.accept(player, villager, SIGNATURE);
			require(Orders.inProgress(villager) != null, "the master took no order after the cancelled one");
		});
	}

	/** The player's ticket for an order still open (not stamped DONE or CANCELLED), taken out of the inventory. */
	private ItemStack openTicket(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (Orders.isTicket(stack) && !Orders.isDone(stack) && !Orders.isCancelled(stack)) {
				player.getInventory().setItem(slot, ItemStack.EMPTY);
				return stack;
			}
		}

		throw new AssertionError("no open order ticket in the inventory");
	}

	/** A villager that dies with an order on hand drops the deposit. */
	private void deposit(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, this.master);
			Crafting.STATE.remove(villager);
			ServerPlayer player = Arena.player(s);
			require(!TradeController.onVillagerTradeStart(villager, player), "the master refused to trade");
			player.getInventory().add(new ItemStack(Items.EMERALD, 64));
			Orders.accept(player, villager, SIGNATURE);
			require(Orders.STATE.get(villager) != null, "the master took no second order");
		});
		this.stalledTrades(context, server);
		int deposit = server.computeOnServer(s -> Orders.STATE.get(Arena.villager(s, this.master)).deposit());
		server.runOnServer(s -> Arena.villager(s, this.master).kill(s.overworld()));
		context.waitTicks(5);
		int dropped = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(ORIGIN).inflate(8),
			item -> item.getItem().is(Items.EMERALD)).stream().mapToInt(item -> item.getItem().getCount()).sum());
		require(dropped == deposit, "the dead master dropped " + dropped + " emeralds, not the deposit of " + deposit);
	}

	/**
	 * Found in the 0.3.0 review: a cartographer's maps (a search of a hundred chunks each, and a map saved in the world)
	 * were made when the master held the order up, so a hand-over that came to nothing (the player walked off) made them
	 * again the next time. It holds up a blank map; the maps are made at the hand-over only.
	 */
	private void mapsOnlyAtTheHandOver(ClientGameTestContext context, TestServerContext server) {
		UUID cartographer = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			Workshops.Workshop workshop = Workshops.ALL.stream().filter(w -> w.id().equals("cartographer")).findFirst().orElseThrow();
			Workshops.build(level, new Workshops.Frame(MAPS, Rotation.NONE), workshop);
			// Where the player stands, in front of the workshop and further off: not over the void.
			for (BlockPos pos : BlockPos.betweenClosed(MAPS.offset(-1, -1, -5), MAPS.offset(1, -1, -3))) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			}

			level.setBlockAndUpdate(MAPS.offset(0, -1, -20), Blocks.STONE.defaultBlockState());
			BlockPos counter = MAPS.offset(Workshops.COUNTER);
			Villager villager = Arena.spawnVillager(level, counter.getX() + 0.5, counter.getY(), counter.getZ() + 0.5, VillagerProfession.CARTOGRAPHER,
				MAPS, PoiTypes.CARTOGRAPHER, true);
			villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
			villager.setVillagerData(villager.getVillagerData().withLevel(5));
			return villager.getUUID();
		});
		server.runCommand("tp @a " + (MAPS.getX() + 0.5) + " " + MAPS.getY() + " " + (MAPS.getZ() - 4.5));
		context.waitTicks(20);
		int id = server.computeOnServer(s -> {
			Villager villager = Arena.villager(s, cartographer);
			ServerPlayer player = Arena.player(s);
			require(!TradeController.onVillagerTradeStart(villager, player), "the cartographer refused to trade");
			player.getInventory().clearContent();
			player.getInventory().add(new ItemStack(Items.EMERALD, 64));
			Orders.accept(player, villager, SIGNATURE);
			OrderState order = Orders.STATE.get(villager);
			require(order != null, "the cartographer took no order: " + Orders.report(s.overworld(), villager));
			Orders.STATE.set(villager, order.finished(Quality.GOOD, List.of(), 1L, 0L));
			player.getInventory().add(new ItemStack(Items.EMERALD, 64));
			return order.id();
		});
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, cartographer);
			Orders.receive(Arena.player(s), villager, id, SIGNATURE);
			ItemStack held = villager.getMainHandItem();
			require(held.is(Items.MAP) && !held.has(DataComponents.MAP_ID), "the cartographer holds up a map made already: " + held);
		});
		// The player walks off: no hand-over, and nothing was made. (The villager was made without a mind of its own, which
		// would stop the hand-over from ever ending: it has one from here on.)
		server.runOnServer(s -> Arena.villager(s, cartographer).setNoAi(false));
		server.runCommand("tp @a " + (MAPS.getX() + 0.5) + " " + MAPS.getY() + " " + (MAPS.getZ() - 19.5));
		context.waitTicks(70);
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, cartographer);
			require(Orders.STATE.get(villager) != null, "the order was handed over to a player gone off");
			require(!Orders.isShown(villager.getMainHandItem()), "the cartographer still holds the blank map up");
			require(count(Arena.player(s).getInventory(), new ItemStack(Items.FILLED_MAP)) == 0, "maps were given to a player gone off");
		});
	}

	private static int count(Inventory inventory, ItemStack kind) {
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (ItemStack.isSameItem(inventory.getItem(slot), kind)) {
				count += inventory.getItem(slot).getCount();
			}
		}

		return count;
	}

	private static ItemStack find(Inventory inventory) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.DIAMOND_SWORD) || stack.is(Items.DIAMOND_AXE)) {
				return stack;
			}
		}

		return ItemStack.EMPTY;
	}
}
