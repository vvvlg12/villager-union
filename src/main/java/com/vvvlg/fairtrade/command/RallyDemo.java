package com.vvvlg.fairtrade.command;

import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionMath;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * A rally to look at, for {@code /fairtrade rally demo}: a bell on a flat floor, a grown-up and a child locked in glass
 * cells, seven villagers each with its own placard picture (every one there is) and three children with flags; the
 * village rallies against the player at once, for every reason, and goes on till stopped.
 */
final class RallyDemo {
	static final int RADIUS = 9;
	static final int HEIGHT = 5;
	private static final String ENTITY_TAG = "fairtrade_rally_demo";
	private static final BlockPos CELL = new BlockPos(-3, 0, -4);
	private static final BlockPos NURSERY = new BlockPos(3, 0, -4);
	private static final List<String> PICTURES = List.of("prisoners", "children", "overwork", "killing", UnionMath.SLOGANS.get(0),
		UnionMath.SLOGANS.get(1), UnionMath.CULPRIT_PICTURE);
	private static final List<ResourceKey<VillagerProfession>> PROFESSIONS = List.of(VillagerProfession.LIBRARIAN, VillagerProfession.ARMORER,
		VillagerProfession.FARMER, VillagerProfession.CLERIC, VillagerProfession.FLETCHER, VillagerProfession.MASON, VillagerProfession.CARTOGRAPHER);
	private static final int CHILDREN = 3;

	private RallyDemo() {
	}

	/** Blocks in the way (the floor below is replaced as it is). */
	static int obstructions(ServerLevel level, BlockPos origin) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-RADIUS, 0, -RADIUS), origin.offset(RADIUS, HEIGHT, RADIUS))) {
			BlockState state = level.getBlockState(pos);
			if (level.getBlockEntity(pos) != null || !state.canBeReplaced()) {
				count++;
			}
		}

		return count;
	}

	/** Builds it round the bell at the origin (removing a demo built there before) and starts the rally. */
	static boolean build(ServerLevel level, BlockPos origin, ServerPlayer culprit) {
		AABB area = AABB.encapsulatingFullBlocks(origin.offset(-RADIUS, -1, -RADIUS), origin.offset(RADIUS, HEIGHT, RADIUS));
		for (Entity entity : level.getEntitiesOfClass(Entity.class, area, entity -> entity.entityTags().contains(ENTITY_TAG))) {
			entity.discard();
		}

		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				for (int y = 0; y <= HEIGHT; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}

		level.setBlockAndUpdate(origin, Blocks.BELL.defaultBlockState());
		cage(level, origin.offset(CELL));
		cage(level, origin.offset(NURSERY));
		villager(level, origin, origin.offset(CELL), VillagerProfession.WEAPONSMITH, false);
		villager(level, origin, origin.offset(NURSERY), null, true);
		for (int i = 0; i < PICTURES.size(); i++) {
			// In a row south of the bell, between it and the player: they make for their rally places from there.
			Villager villager = villager(level, origin, origin.offset(i - PICTURES.size() / 2, 0, 3), PROFESSIONS.get(i), false);
			Union.PLACARD_PICTURE.set(villager, PICTURES.get(i));
		}

		for (int i = 0; i < CHILDREN; i++) {
			villager(level, origin, origin.offset(2 * i - CHILDREN + 1, 0, 5), null, true);
		}

		return Union.startDemo(level, origin, culprit);
	}

	/** A 1x1 glass cell round the spot. */
	private static void cage(ServerLevel level, BlockPos at) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			level.setBlockAndUpdate(at.relative(side), Blocks.GLASS.defaultBlockState());
			level.setBlockAndUpdate(at.relative(side).above(), Blocks.GLASS.defaultBlockState());
		}

		level.setBlockAndUpdate(at.above(2), Blocks.GLASS.defaultBlockState());
	}

	/** A villager of the bell's village: a grown-up of the profession, or a child just born. */
	private static Villager villager(ServerLevel level, BlockPos bell, BlockPos pos, @Nullable ResourceKey<VillagerProfession> profession, boolean child) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (villager == null) {
			throw new IllegalStateException("could not create a villager");
		}

		villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180.0F, 0.0F);
		if (child) {
			villager.setAge(AgeableMob.BABY_START_AGE);
		} else if (profession != null) {
			// Some experience, so it keeps its profession without a workstation.
			villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), profession).withLevel(1));
			villager.setVillagerXp(1);
		}

		villager.addTag(ENTITY_TAG);
		level.addFreshEntity(villager);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), bell));
		return villager;
	}
}
