package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The shop stands on a built floor (planks, stone bricks, tiles...), not on grass, dirt or sand: at least
 * {@code min_fraction} of the ground within {@code radius} of the anchor. A carpet on top counts as floor too.
 */
public record FloorCondition(int radius, double minFraction, BlockMatcher natural) implements ShopCondition {
	public static final String TYPE = "floor";
	private static final BlockMatcher NATURAL_GROUND = BlockMatcher.parse(List.of("#fairtrade:natural_ground")).getOrThrow();

	public static final MapCodec<FloorCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.intRange(1, BlockCountCondition.MAX_RADIUS).optionalFieldOf("radius", 3).forGetter(FloorCondition::radius),
		Codec.doubleRange(0.0, 1.0).optionalFieldOf("min_fraction", 0.7).forGetter(FloorCondition::minFraction),
		BlockMatcher.CODEC.optionalFieldOf("natural", NATURAL_GROUND).forGetter(FloorCondition::natural)
	).apply(i, FloorCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		ServerLevel level = context.level();
		BlockPos anchor = context.anchor();
		int ground = 0;
		int built = 0;
		for (int dx = -this.radius; dx <= this.radius; dx++) {
			for (int dz = -this.radius; dz <= this.radius; dz++) {
				if (dx * dx + dz * dz > this.radius * this.radius) {
					continue;
				}

				BlockPos below = anchor.offset(dx, -1, dz);
				BlockState floor = level.getBlockState(below);
				// Holes and water are no ground to judge.
				if (floor.isAir() || !floor.getFluidState().isEmpty()) {
					continue;
				}

				ground++;
				if (!this.natural.matches(floor) || level.getBlockState(below.above()).is(BlockTags.WOOL_CARPETS)) {
					built++;
				}
			}
		}

		boolean passed = ground > 0 && built >= Math.ceil(this.minFraction * ground);
		int percent = ground > 0 ? Math.round(100.0F * built / ground) : 0;
		return new ConditionResult(passed, ServerText.tr("fairtrade.detail.floor", percent + "%", Math.round(this.minFraction * 100) + "%"), List.of());
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.floor", this.radius);
	}
}
