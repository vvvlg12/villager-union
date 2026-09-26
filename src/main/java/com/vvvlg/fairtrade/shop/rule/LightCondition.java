package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * Light level at the brightest open cell next to the anchor is at least {@code min}.
 * By default only block light counts, so an open-air stall doesn't score "well lit" just because it's noon.
 */
public record LightCondition(int min, Source source) implements ShopCondition {
	public static final String TYPE = "light";

	public static final MapCodec<LightCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Codec.intRange(0, 15).optionalFieldOf("min", 8).forGetter(LightCondition::min),
		Source.CODEC.optionalFieldOf("source", Source.BLOCK).forGetter(LightCondition::source)
	).apply(i, LightCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		int light = context.tradeSpotLight(this.source == Source.BLOCK);
		return new ConditionResult(light >= this.min, ServerText.tr("fairtrade.detail.light", light));
	}

	@Override
	public Component describe() {
		return ServerText.tr(this.source == Source.BLOCK ? "fairtrade.condition.light.block" : "fairtrade.condition.light.any", this.min);
	}

	public enum Source implements StringRepresentable {
		BLOCK("block"),
		ANY("any");

		public static final Codec<Source> CODEC = StringRepresentable.fromEnum(Source::values);

		private final String name;

		Source(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}
}
