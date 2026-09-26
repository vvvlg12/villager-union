package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/** A point of interest of the given type exists within the radius. Uses the POI index, never scans blocks. */
public record PoiNearbyCondition(Identifier poi, int radius) implements ShopCondition {
	public static final String TYPE = "poi_nearby";
	public static final int DEFAULT_RADIUS = 80;
	public static final Identifier MEETING = Identifier.withDefaultNamespace("meeting");

	public static final MapCodec<PoiNearbyCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Identifier.CODEC.optionalFieldOf("poi", MEETING).forGetter(PoiNearbyCondition::poi),
		Codec.intRange(1, 256).optionalFieldOf("radius", DEFAULT_RADIUS).forGetter(PoiNearbyCondition::radius)
	).apply(i, PoiNearbyCondition::new));

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		ResourceKey<PoiType> key = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, this.poi);
		BlockPos anchor = context.anchor();
		Optional<BlockPos> found = context.level().getPoiManager()
			.findClosest(type -> type.is(key), anchor, this.radius, PoiManager.Occupancy.ANY);
		if (found.isEmpty()) {
			return new ConditionResult(false, ServerText.tr("fairtrade.detail.poi.not_found"));
		}

		int distance = (int) Math.round(Math.sqrt(found.get().distSqr(anchor)));
		return new ConditionResult(true, ServerText.tr("fairtrade.detail.poi.found", distance), List.of(found.get()));
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.poi_nearby", poiName(this.poi), this.radius);
	}

	static Component poiName(Identifier id) {
		String key = "fairtrade.poi." + id.getNamespace() + "." + id.getPath();
		String fallback = ServerText.fallback(key);
		return Component.translatableWithFallback(key, fallback != null ? fallback : id.toString());
	}
}
