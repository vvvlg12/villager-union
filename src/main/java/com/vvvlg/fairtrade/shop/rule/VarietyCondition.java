package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

/**
 * At least {@code min} different kinds of blocks around the anchor, nature not counted: rewards a shop built with
 * care without saying what to build it from.
 */
public record VarietyCondition(int radius, int height, int min, BlockMatcher ignored) implements ShopCondition {
	public static final String TYPE = "variety";
	private static final BlockMatcher NOT_DECORATION = BlockMatcher.parse(List.of("#fairtrade:not_decoration")).getOrThrow();

	public static final MapCodec<VarietyCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.intRange(1, BlockCountCondition.MAX_RADIUS).optionalFieldOf("radius", 5).forGetter(VarietyCondition::radius),
		Codec.intRange(0, BlockCountCondition.MAX_HEIGHT).optionalFieldOf("height", 3).forGetter(VarietyCondition::height),
		Codec.intRange(1, 256).optionalFieldOf("min", 8).forGetter(VarietyCondition::min),
		BlockMatcher.CODEC.optionalFieldOf("ignored", NOT_DECORATION).forGetter(VarietyCondition::ignored)
	).apply(i, VarietyCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		Set<Block> kinds = new HashSet<>();
		for (ShopContext.ScannedBlock scanned : context.scan()) {
			if (scanned.within(this.radius, this.height) && !this.ignored.matches(scanned.state())
				&& context.ownsDecoration(scanned.pos(context.anchor()))) {
				kinds.add(scanned.state().getBlock());
			}
		}

		return new ConditionResult(kinds.size() >= this.min, ServerText.tr("fairtrade.detail.kinds", kinds.size(), this.min), List.of());
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.variety", this.radius);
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
