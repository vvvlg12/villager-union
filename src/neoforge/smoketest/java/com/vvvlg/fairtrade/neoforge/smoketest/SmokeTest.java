package com.vvvlg.fairtrade.neoforge.smoketest;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.VillageNameMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.holiday.Fair;
import com.vvvlg.fairtrade.holiday.HolidayFair;
import com.vvvlg.fairtrade.holiday.TownFairs;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.PersonalSchedule;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.market.VillageMarket;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TradeSession;
import com.vvvlg.fairtrade.union.ChildTrace;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.village.RankManager;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * A dev-only check of the mod on a real NeoForge dedicated server (`runServer -Pfairtrade.smoke=setup`, then
 * `=reload`): every mixin applies, the content, commands and shop rules are there, a trade with a villager at its
 * shop is priced by the village market, the loader's events reach the mod (the ledger stops a trade, an owned bell
 * can't be broken), and after a restart the data kept on the villager, the bell and the level is still there.
 * Prints "SMOKE PASSED" or "SMOKE FAILED" and stops the server. Never part of the released jar.
 */
@Mod("fairtrade_smoketest")
public final class SmokeTest {
	private static final Logger LOG = LoggerFactory.getLogger("fairtrade-smoke");
	private static final String PHASE = System.getProperty("fairtrade.smoke", "");
	private static final BlockPos BASE = new BlockPos(0, 250, 0);
	private static final BlockPos LECTERN = BASE.offset(0, 0, 1);
	private static final BlockPos BELL = BASE.offset(5, 0, 0);
	private static final Identifier STICK = BuiltInRegistries.ITEM.getKey(Items.STICK);
	private static final UUID SOMEONE = UUID.fromString("5a3d4c2b-1e0f-4a9b-8c7d-6e5f4a3b2c1d");
	private static final WorkSchedule SCHEDULE = new WorkSchedule(6, 9, 15, 20);
	private static final BlockPos NAMED = BASE.offset(-4, 0, -4);
	private static final BlockPos MOVED = BASE.offset(4, 0, -4);
	private static final String NAME = "Smoke by the River";
	private static final String TOWN = "fairtrade:town";
	private static final long SEEN_AT = 1_234_567L;
	private static final Path EXPECTED = Path.of("fairtrade-smoke.properties");

	private final List<String> failures = new ArrayList<>();
	private int ticks;
	private UUID villagerId;
	private boolean done;

	public SmokeTest() {
		// The client half (SmokeTestClient) runs with "client".
		if (PHASE.equals("setup") || PHASE.equals("reload")) {
			NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> this.tick(event.getServer()));
		}
	}

	private void tick(MinecraftServer server) {
		if (this.done) {
			return;
		}

		this.ticks++;
		try {
			boolean finished = PHASE.equals("reload") ? this.reload(server) : this.setup(server);
			if (finished) {
				this.finish(server);
			}
		} catch (Throwable t) {
			LOG.error("SMOKE step failed", t);
			this.failures.add("exception: " + t);
			this.finish(server);
		}
	}

	private boolean setup(MinecraftServer server) throws IOException {
		ServerLevel level = server.overworld();
		switch (this.ticks) {
			case 1 -> {
				// Loads every class a mixin targets and applies the mixins: one that no longer fits throws.
				MixinEnvironment.getCurrentEnvironment().audit();
				this.check(BuiltInRegistries.ITEM.containsKey(FairTrade.id("ledger")), "the ledger is registered");
				this.check(BuiltInRegistries.BLOCK.containsKey(FairTrade.id("market_board")), "the market board is registered");
				this.check(server.getCommands().getDispatcher().getRoot().getChild(FairTrade.MOD_ID) != null, "/fairtrade is registered");
				this.check(ShopRuleManager.INSTANCE.size() > 0, "shop rules are loaded");
				this.check(BlueprintManager.INSTANCE.find(FairTrade.id("demo_library")).map(b -> b.workstation().isPresent()).orElse(false),
					"the demo library blueprint is loaded, with its lectern");
				this.check(BuiltInRegistries.BLOCK.containsKey(FairTrade.id("singing_fish")), "the singing fish is registered");
				this.check(com.vvvlg.fairtrade.fish.FishSongs.INSTANCE.all().size() >= 7, "the singing fish's songs are loaded");
				level.setChunkForced(0, 0, true);
				for (int x = -8; x <= 8; x++) {
					for (int z = -8; z <= 8; z++) {
						level.setBlockAndUpdate(BASE.offset(x, -1, z), Blocks.STONE.defaultBlockState());
					}
				}

				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			}
			case 10 -> this.spawnVillager(level);
			case 15 -> this.trade(level);
			case 20 -> this.events(level);
			case 25 -> {
				Villager villager = this.villager(level);
				Laws.PERSONAL_SCHEDULE.set(villager, new PersonalSchedule(SCHEDULE, Optional.of(SOMEONE), "Someone"));
				Ownership.seenAt(server, SOMEONE, SEEN_AT);
				VillageMarket market = Markets.at(level, BELL);
				Properties expected = new Properties();
				expected.setProperty("villager", this.villagerId.toString());
				expected.setProperty("sticks", String.valueOf(market.goods().get(STICK).stock()));
				try (Writer writer = Files.newBufferedWriter(EXPECTED)) {
					expected.store(writer, "Written by the smoke test's setup phase, read by its reload phase");
				}

				server.saveEverything(true, true, true);
				return true;
			}
			default -> {
			}
		}

		return false;
	}

	private void spawnVillager(ServerLevel level) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		this.check(villager != null, "a villager can be made");
		villager.snapTo(BASE.getX() + 0.5, BASE.getY(), BASE.getZ() + 0.5);
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN).withLevel(1));
		villager.setVillagerXp(1);
		villager.setNoAi(true);
		level.addFreshEntity(villager);
		villager.refreshBrain(level);
		villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), LECTERN));
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		this.check(level.getPoiManager().take(type -> type.is(PoiTypes.LIBRARIAN), (type, pos) -> pos.equals(LECTERN), LECTERN, 1).isPresent(),
			"the villager claims the lectern");
		MerchantOffers offers = new MerchantOffers();
		offers.add(new MerchantOffer(new ItemCost(Items.STICK, 32), new ItemStack(Items.EMERALD), 16, 0, 0.05F));
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 1), new ItemStack(Items.ARROW, 16), 12, 0, 0.05F));
		villager.setOffers(offers);
		this.villagerId = villager.getUUID();
		// Short of sticks: the villager asks for fewer.
		Markets.setDays(level, BELL, STICK, 0.5);
	}

	/** A trade opened through the vanilla interaction, the way a player's right-click does it. */
	private void trade(ServerLevel level) {
		Villager villager = this.villager(level);
		FakePlayer player = this.player(level, ItemStack.EMPTY);
		player.interactOn(villager, InteractionHand.MAIN_HAND, villager.position());
		this.check(villager.getTradingPlayer() == player, "a right-click opens the trade");
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		this.check(session != null, "the trade has a Bellringer session");
		if (session != null) {
			this.check(session.market() != null, "the village market prices the trade");
			MerchantOffer sticks = villager.getOffers().getFirst();
			int base = sticks.getBaseCostA().getCount();
			// Half a day of sticks: a deficit, and with nothing else bought, today's need as well.
			double market = ConfigManager.get().market.math().price(0.5, Markets.at(level, BELL).needs(STICK));
			double multiplier = TradeController.totalMultiplier(session.multiplier(), market, ConfigManager.get().pricing);
			int expected = Mth.clamp(base + PriceMath.delta(base, multiplier), 1, 64);
			this.check(sticks.getCostA().getCount() == expected, "sticks cost " + sticks.getCostA().getCount() + ", expected " + expected);
			LOG.info("SMOKE trade: {} ({}), sticks {} -> {}", session.assessment().primary(), session.multiplier(), base, sticks.getCostA().getCount());
		}

		villager.setTradingPlayer(null);
		this.check(villager.getOffers().stream().allMatch(offer -> offer.getSpecialPriceDiff() == 0), "closing the trade clears its prices");
	}

	/** The loader's events reach the mod. */
	private void events(ServerLevel level) {
		Villager villager = this.villager(level);
		ItemStack ledger = new ItemStack(BuiltInRegistries.ITEM.getValue(FairTrade.id("ledger")));
		FakePlayer player = this.player(level, ledger);
		player.interactOn(villager, InteractionHand.MAIN_HAND, villager.position());
		this.check(villager.getTradingPlayer() == null, "the ledger (entity interaction event) keeps the trade from opening");
		villager.setTradingPlayer(null);

		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(LECTERN), Direction.NORTH, LECTERN, false);
		InteractionResult result = player.gameMode.useItemOn(player, level, ledger, InteractionHand.MAIN_HAND, hit);
		this.check(result.consumesAction(), "the ledger on a workstation (block interaction event) is handled: " + result);

		Laws.setVillageLaws(level, BELL, new VillageLaws(WorkSchedule.VANILLA, Optional.of(SOMEONE), "Someone"));
		boolean broken = player.gameMode.destroyBlock(BELL);
		this.check(!broken && level.getBlockState(BELL).is(Blocks.BELL), "someone else's bell (block break event) can't be broken");
		this.names(level, player);
		this.vehicles(level, player);
	}

	/** A village's name by the player's own hands: the tag on the bell, the bell taken down with a pick and put up again. */
	private void names(ServerLevel level, FakePlayer player) {
		this.check(Villages.name(level, BELL) != null, "a village has a made-up name");
		for (BlockPos spot : List.of(NAMED, MOVED)) {
			level.setBlockAndUpdate(spot.below(), Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(spot, Blocks.AIR.defaultBlockState());
		}

		level.setBlockAndUpdate(NAMED, Blocks.BELL.defaultBlockState());
		Laws.setVillageLaws(level, NAMED, new VillageLaws(WorkSchedule.VANILLA, Optional.of(player.getUUID()), "Smoke"));
		ItemStack tag = new ItemStack(Items.NAME_TAG);
		tag.set(DataComponents.CUSTOM_NAME, Component.literal(NAME));
		this.use(level, player, tag, NAMED, true);
		this.check(this.isNamed(level, NAMED) && tag.isEmpty(), "the owner's name tag renames the village: " + Villages.kept(level, NAMED) + ", tag " + tag);

		this.check(RankManager.INSTANCE.ladder().ids().equals(List.of("fairtrade:hamlet", "fairtrade:village", "fairtrade:market_village", TOWN)),
			"the ranks are loaded, the lowest first: " + RankManager.INSTANCE.ladder().ids());
		Ranks.Count count = Ranks.count(level, BELL);
		this.check(count != null && count.facts().adults() >= 1 && count.reached() == 0, "a village of one is counted as a hamlet: " + count);
		this.check(Ranks.give(level, NAMED, TOWN), "a village gets a rank");
		Fair fair = TownFairs.of(level, NAMED);
		List<HolidayFair.Offer> bad = fair == null ? List.of() : fair.offers().stream().filter(offer -> HolidayFair.offer(level, NAMED, offer) == null).toList();
		this.check(fair != null && bad.isEmpty(), "a town has a fair, and every offer of it is a trade in this version: " + bad);

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		player.gameMode.destroyBlock(NAMED);
		List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(NAMED).inflate(2), item -> item.getItem().is(Items.BELL));
		ItemStack bell = drops.isEmpty() ? ItemStack.EMPTY : drops.getFirst().getItem().copy();
		drops.forEach(ItemEntity::discard);
		this.check(bell.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().anyMatch(line -> line.getString().contains(NAME)),
			"the bell taken down tells its village: " + bell + " " + bell.get(DataComponents.LORE));
		this.use(level, player, bell, MOVED.below(), false);
		this.check(this.isNamed(level, MOVED) && Villages.kept(level, NAMED) == null, "put up again the bell brings the name: " + Villages.kept(level, MOVED));
		this.check(this.isTown(level, MOVED), "and the rank: " + Villages.kept(level, MOVED));
	}

	/** A boat and a minecart remember who put them down: the village blames them for a child shut in one. */
	private void vehicles(ServerLevel level, FakePlayer player) {
		BlockPos ground = BASE.offset(-8, -1, -8);
		for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-2, 0, -2), ground.offset(2, 0, 2))) {
			level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
		}

		player.snapTo(ground.getX() + 0.5, ground.getY() + 1.0, ground.getZ() + 0.5);
		player.setXRot(90.0F);
		ItemStack boat = new ItemStack(Items.OAK_BOAT);
		player.setItemInHand(InteractionHand.MAIN_HAND, boat);
		player.gameMode.useItem(player, level, boat, InteractionHand.MAIN_HAND);
		this.placed(level, player, ground, "a boat");
		level.setBlockAndUpdate(ground.above(), Blocks.RAIL.defaultBlockState());
		this.use(level, player, new ItemStack(Items.MINECART), ground.above(), false);
		this.placed(level, player, ground, "a minecart");
	}

	private void placed(ServerLevel level, FakePlayer player, BlockPos at, String what) {
		List<Entity> vehicles = level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(2.5), entity -> !(entity instanceof Player));
		ChildTrace placer = vehicles.size() == 1 ? Union.placerOf(vehicles.getFirst()) : null;
		this.check(placer != null && placer.player().equals(player.getUUID()), what + " remembers who put it down: " + vehicles + ", " + placer);
		vehicles.forEach(Entity::discard);
	}

	private boolean isNamed(ServerLevel level, BlockPos bell) {
		VillageNameMath.Village village = Villages.kept(level, bell);
		return village != null && village.name().text().equals(NAME);
	}

	private boolean isTown(ServerLevel level, BlockPos bell) {
		VillageNameMath.Village village = Villages.kept(level, bell);
		return village != null && village.rank().rank().equals(TOWN);
	}

	private void use(ServerLevel level, FakePlayer player, ItemStack stack, BlockPos on, boolean sneaking) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		player.setShiftKeyDown(sneaking);
		player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).add(0.0, 0.5, 0.0), Direction.UP, on, false));
		player.setShiftKeyDown(false);
	}

	private boolean reload(MinecraftServer server) throws IOException {
		ServerLevel level = server.overworld();
		if (this.ticks == 1) {
			Properties expected = new Properties();
			try (Reader reader = Files.newBufferedReader(EXPECTED)) {
				expected.load(reader);
			}

			this.villagerId = UUID.fromString(expected.getProperty("villager"));
			this.check(Ownership.lastSeen(server, SOMEONE).orElse(0L) == SEEN_AT, "the level keeps when a player was last seen");
			VillageLaws laws = Laws.villageLaws(level, BELL);
			this.check(laws != null && laws.isOwner(SOMEONE), "the bell keeps its laws: " + laws);
			this.check(this.isNamed(level, MOVED) && this.isTown(level, MOVED), "the level keeps the village's name and rank: " + Villages.kept(level, MOVED));
			VillageMarket market = Markets.at(level, BELL);
			String sticks = expected.getProperty("sticks");
			this.check(market != null && String.valueOf(market.goods().get(STICK).stock()).equals(sticks),
				"the bell keeps its warehouse: " + (market != null ? market.goods() : null) + ", expected " + sticks + " sticks");
			return false;
		}

		// Entities of a forced chunk come back a few ticks after the start.
		if (!(level.getEntity(this.villagerId) instanceof Villager villager)) {
			if (this.ticks > 200) {
				this.failures.add("the villager did not come back");
				return true;
			}

			return false;
		}

		PersonalSchedule personal = Laws.PERSONAL_SCHEDULE.get(villager);
		this.check(personal != null && personal.schedule().equals(SCHEDULE), "the villager keeps its schedule: " + personal);
		return true;
	}

	private FakePlayer player(ServerLevel level, ItemStack hand) {
		FakePlayer player = FakePlayerFactory.getMinecraft(level);
		player.snapTo(BASE.getX() + 0.5, BASE.getY(), BASE.getZ() - 2.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, hand.copy());
		return player;
	}

	private Villager villager(ServerLevel level) {
		if (level.getEntity(this.villagerId) instanceof Villager villager) {
			return villager;
		}

		throw new IllegalStateException("the test villager is gone");
	}

	private void check(boolean condition, String what) {
		if (condition) {
			LOG.info("SMOKE ok: {}", what);
		} else {
			LOG.error("SMOKE not ok: {}", what);
			this.failures.add(what);
		}
	}

	private void finish(MinecraftServer server) {
		this.done = true;
		if (this.failures.isEmpty()) {
			LOG.info("SMOKE PASSED ({} on {})", PHASE, server.getServerVersion());
		} else {
			LOG.error("SMOKE FAILED ({}): {}", PHASE, this.failures);
		}

		server.halt(false);
	}
}
