package com.vvvlg.fairtrade.gametest;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/** Helpers for building test areas high above the terrain and placing villagers in them. */
final class Arena {
	private Arena() {
	}

	/** Stone floor at base.y - 1 with empty air above; optionally a two-block glass fence around the edge. */
	static void build(ServerLevel level, BlockPos base, int half, boolean fence) {
		for (int x = -half; x <= half; x++) {
			for (int z = -half; z <= half; z++) {
				level.setBlockAndUpdate(base.offset(x, -1, z), Blocks.STONE.defaultBlockState());
				boolean edge = Math.abs(x) == half || Math.abs(z) == half;
				for (int y = 0; y <= 6; y++) {
					boolean glass = fence && edge && y <= 1;
					level.setBlockAndUpdate(base.offset(x, y, z), glass ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
	}

	/**
	 * A villager of the given profession that has already claimed {@code jobSite}.
	 * Level 2 with some experience, so vanilla never resets its profession.
	 */
	static Villager spawnVillager(ServerLevel level, double x, double y, double z, ResourceKey<VillagerProfession> profession,
		BlockPos jobSite, ResourceKey<PoiType> poiType, boolean noAi) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		require(villager != null, "villager not created");
		villager.snapTo(x, y, z);
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), profession).withLevel(1));
		villager.setVillagerXp(1);
		villager.setNoAi(noAi);
		level.addFreshEntity(villager);
		villager.refreshBrain(level);
		villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), jobSite));
		require(level.getPoiManager().take(type -> type.is(poiType), (type, pos) -> pos.equals(jobSite), jobSite, 1).isPresent(),
			"could not claim " + jobSite);
		require(!villager.getOffers().isEmpty(), "villager has no offers");
		return villager;
	}

	static Villager villager(MinecraftServer server, UUID id) {
		if (server.overworld().getEntity(id) instanceof Villager villager) {
			return villager;
		}

		throw new AssertionError("test villager " + id + " is gone");
	}

	static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	/**
	 * Whether a part of a big test runs: always, unless -Pfairtrade.parts=a,b names parts (verify.sh quick LawsTest:a+b).
	 * Parts of a test build on each other, so name the ones that stand alone or the ones before them as well.
	 */
	static boolean runs(String part) {
		String only = System.getProperty("fairtrade.parts", "");
		return only.isBlank() || java.util.Arrays.asList(only.split(",")).contains(part);
	}

	static void require(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	/** A left click (or a drag or release of it) at a GUI point. */
	static MouseButtonEvent click(int x, int y) {
		return new MouseButtonEvent(x + 0.5, y + 0.5, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
	}

	/** Clicks the button with this text on the open screen. */
	static void press(ClientGameTestContext context, String key) {
		context.runOnClient(mc -> {
			Screen screen = mc.gui.screen();
			require(screen != null, "no screen to press " + key + " on");
			Button button = screen.children().stream().filter(child -> child instanceof Button b && b.getMessage().equals(Component.translatable(key)))
				.map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("no button " + key));
			require(button.active, "the button " + key + " is off");
			screen.mouseClicked(click(button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2), false);
		});
	}

	/** Signs with the mouse on the signature line whose top left is at x, y of the open screen: a scribble of two strokes. */
	static void sign(Screen screen, int x, int y) {
		int[][] pen = {{8, 22}, {16, 6}, {22, 26}, {30, 8}, {38, 24}, {46, 10}, {60, 20}, {76, 14}, {96, 18}, {120, 12}};
		screen.mouseClicked(click(x + pen[0][0], y + pen[0][1]), false);
		for (int i = 1; i < pen.length; i++) {
			screen.mouseDragged(click(x + pen[i][0], y + pen[i][1]), 0.0, 0.0);
		}

		screen.mouseReleased(click(x + 120, y + 12));
		screen.mouseClicked(click(x + 30, y + 28), false);
		screen.mouseDragged(click(x + 90, y + 30), 0.0, 0.0);
		screen.mouseReleased(click(x + 90, y + 30));
	}
}
