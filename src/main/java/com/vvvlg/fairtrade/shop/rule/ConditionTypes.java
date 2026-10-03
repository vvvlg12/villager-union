package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

import java.util.LinkedHashMap;
import java.util.Map;

/** Registry of condition types that can appear in shop rule JSON files. */
public final class ConditionTypes {
	private static final Map<String, MapCodec<? extends ShopCondition>> TYPES = new LinkedHashMap<>();

	private static final Codec<String> TYPE_CODEC = Codec.STRING.validate(
		type -> TYPES.containsKey(type)
			? DataResult.success(type)
			: DataResult.error(() -> "Unknown shop condition type '" + type + "', known: " + TYPES.keySet())
	);

	/** A condition as a standalone JSON object: {"type": "...", ...}. */
	public static final Codec<ShopCondition> CODEC = TYPE_CODEC.dispatch("type", ShopCondition::type, TYPES::get);

	/** The same, as fields that can be merged with other fields of an enclosing object. */
	public static final MapCodec<ShopCondition> MAP_CODEC = TYPE_CODEC.dispatchMap("type", ShopCondition::type, TYPES::get);

	static {
		register(WorkstationCondition.TYPE, WorkstationCondition.CODEC);
		register(PoiNearbyCondition.TYPE, PoiNearbyCondition.CODEC);
		register(BlockCountCondition.TYPE, BlockCountCondition.CODEC);
		register(FluidNearbyCondition.TYPE, FluidNearbyCondition.CODEC);
		register(CoveredCondition.TYPE, CoveredCondition.CODEC);
		register(LightCondition.TYPE, LightCondition.CODEC);
		register(FloorCondition.TYPE, FloorCondition.CODEC);
		register(VarietyCondition.TYPE, VarietyCondition.CODEC);
		register(EnclosureCondition.TYPE, EnclosureCondition.CODEC);
		register(VillageHouseCondition.TYPE, VillageHouseCondition.CODEC);
	}

	private ConditionTypes() {
	}

	public static void register(String type, MapCodec<? extends ShopCondition> codec) {
		if (TYPES.putIfAbsent(type, codec) != null) {
			throw new IllegalArgumentException("Duplicate shop condition type " + type);
		}
	}
}
