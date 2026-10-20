package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * At least {@code min} matching blocks (and optionally {@code min_distinct} different ones) around the anchor.
 * The anchor block itself counts when it matches. A block closer to another claimed workstation doesn't, unless the
 * blocks are {@code shared} (windows and a door can serve two shops side by side).
 */
public record BlockCountCondition(BlockMatcher blocks, int radius, int height, int min, int minDistinct, Optional<String> label, boolean shared)
	implements ShopCondition {
	public static final String TYPE = "block_count";
	public static final int MAX_RADIUS = 8;
	public static final int MAX_HEIGHT = 4;

	public static final MapCodec<BlockCountCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		BlockMatcher.CODEC.fieldOf("blocks").forGetter(BlockCountCondition::blocks),
		Codec.intRange(1, MAX_RADIUS).optionalFieldOf("radius", 4).forGetter(BlockCountCondition::radius),
		Codec.intRange(0, MAX_HEIGHT).optionalFieldOf("height", 3).forGetter(BlockCountCondition::height),
		Codec.intRange(1, 4096).optionalFieldOf("min", 1).forGetter(BlockCountCondition::min),
		Codec.intRange(0, 256).optionalFieldOf("min_distinct", 0).forGetter(BlockCountCondition::minDistinct),
		Codec.STRING.optionalFieldOf("label").forGetter(BlockCountCondition::label),
		Codec.BOOL.optionalFieldOf("shared", false).forGetter(BlockCountCondition::shared)
	).apply(i, BlockCountCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		List<BlockPos> matches = new ArrayList<>();
		Set<Block> distinct = new HashSet<>();
		// The workstation counts for its own kind: an armorer's blast furnace is a furnace, a weaponsmith's
		// grindstone is a grindstone.
		BlockState own = context.level().getBlockState(context.anchor());
		if (this.blocks.matches(own)) {
			matches.add(context.anchor());
			distinct.add(own.getBlock());
		}

		for (ShopContext.ScannedBlock scanned : context.scan()) {
			if (scanned.within(this.radius, this.height) && this.blocks.matches(scanned.state())
				&& (this.shared || context.ownsDecoration(scanned.pos(context.anchor())))) {
				matches.add(scanned.pos(context.anchor()));
				distinct.add(scanned.state().getBlock());
			}
		}

		int count = matches.size();
		boolean passed = count >= this.min && distinct.size() >= this.minDistinct;
		Component detail = this.minDistinct > 0
			? ServerText.tr("fairtrade.detail.count_distinct", count, this.min, distinct.size(), this.minDistinct)
			: ServerText.tr("fairtrade.detail.count", count, this.min);
		return new ConditionResult(passed, detail, matches);
	}

	@Override
	public Component describe() {
		Component what = this.label.<Component>map(ServerText::tr).orElseGet(this.blocks::describe);
		return ServerText.tr("fairtrade.condition.block_count", what, this.radius);
	}

	@Override
	public boolean counts(int dx, int dy, int dz, BlockState state) {
		boolean anchor = dx == 0 && dy == 0 && dz == 0;
		return !anchor && new ShopContext.ScannedBlock(dx, dy, dz, state).within(this.radius, this.height) && this.blocks.matches(state);
	}

	@Override
	public int scanRadius() {
		return this.radius;
	}

	@Override
	public int scanHeight() {
		return this.height;
	}
}
