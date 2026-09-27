package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Walls around the counter: looking out from the workstation at head height, in at least {@code min} of the 8
 * directions something solid (a wall, a window, a door) stands within {@code radius}. An open front is fine.
 */
public record EnclosureCondition(int radius, int min) implements ShopCondition {
	public static final String TYPE = "enclosure";
	private static final int DIRECTIONS = 8;

	public static final MapCodec<EnclosureCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.intRange(1, BlockCountCondition.MAX_RADIUS).optionalFieldOf("radius", 5).forGetter(EnclosureCondition::radius),
		Codec.intRange(1, DIRECTIONS).optionalFieldOf("min", 5).forGetter(EnclosureCondition::min)
	).apply(i, EnclosureCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		ServerLevel level = context.level();
		BlockPos eye = context.anchor().above();
		int walled = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if ((dx != 0 || dz != 0) && this.solidWithin(level, eye, dx, dz)) {
					walled++;
				}
			}
		}

		return new ConditionResult(walled >= this.min, ServerText.tr("fairtrade.detail.sides", walled, this.min), List.of());
	}

	private boolean solidWithin(ServerLevel level, BlockPos from, int dx, int dz) {
		for (int step = 1; step <= this.radius; step++) {
			BlockPos pos = from.offset(dx * step, 0, dz * step);
			BlockState state = level.getBlockState(pos);
			// A neighbour's workstation is no wall: a row of lecterns doesn't make a room.
			if (!state.getCollisionShape(level, pos).isEmpty() && !JobSites.isWorkstation(state)) {
				return true;
			}
		}

		return false;
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.enclosure", this.radius);
	}
}
