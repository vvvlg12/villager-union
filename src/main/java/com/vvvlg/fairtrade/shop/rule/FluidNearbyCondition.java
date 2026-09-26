package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.Optional;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

/** At least {@code min} fluid blocks of the given tag (source, flowing or waterlogged) around the anchor. */
public record FluidNearbyCondition(TagKey<Fluid> fluid, int radius, int height, int min, Optional<String> label)
	implements ShopCondition {
	public static final String TYPE = "fluid_nearby";

	public static final MapCodec<FluidNearbyCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		TagKey.hashedCodec(Registries.FLUID).optionalFieldOf("fluid", FluidTags.WATER).forGetter(FluidNearbyCondition::fluid),
		Codec.intRange(1, BlockCountCondition.MAX_RADIUS).optionalFieldOf("radius", 4).forGetter(FluidNearbyCondition::radius),
		Codec.intRange(0, BlockCountCondition.MAX_HEIGHT).optionalFieldOf("height", 2).forGetter(FluidNearbyCondition::height),
		Codec.intRange(1, 4096).optionalFieldOf("min", 1).forGetter(FluidNearbyCondition::min),
		Codec.STRING.optionalFieldOf("label").forGetter(FluidNearbyCondition::label)
	).apply(i, FluidNearbyCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		int count = 0;
		for (ShopContext.ScannedBlock scanned : context.scan()) {
			if (scanned.within(this.radius, this.height) && scanned.state().getFluidState().is(this.fluid)) {
				count++;
			}
		}

		return new ConditionResult(count >= this.min, ServerText.tr("fairtrade.detail.count", count, this.min));
	}

	@Override
	public Component describe() {
		Component what = this.label.<Component>map(ServerText::tr).orElseGet(() -> Component.literal("#" + this.fluid.location()));
		return ServerText.tr("fairtrade.condition.fluid_nearby", what, this.radius);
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
