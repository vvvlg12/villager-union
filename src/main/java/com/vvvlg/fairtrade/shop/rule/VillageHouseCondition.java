package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;

/**
 * The workstation stands in a house of a generated village (one of its "houses" pieces, not a street) and the roof
 * over it is still there, or on one of its farms. Meant with {@code "grants_tier": 2}: a weaponsmith's house as the
 * village built it is a shop, though it has no sign or chest of the kind a player would add. Torn down, or a
 * workstation put out in the open, and it is judged like any other.
 */
public record VillageHouseCondition() implements ShopCondition {
	public static final String TYPE = "village_house";
	public static final VillageHouseCondition INSTANCE = new VillageHouseCondition();
	public static final MapCodec<VillageHouseCondition> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		BlockPos anchor = context.anchor();
		StructureStart village = context.level().structureManager().getStructureWithPieceAt(anchor, StructureTags.VILLAGE);
		if (!village.isValid()) {
			return ConditionResult.of(false);
		}

		for (StructurePiece piece : village.getPieces()) {
			if (piece.getBoundingBox().isInside(anchor) && piece instanceof PoolElementStructurePiece pooled
				&& pooled.getElement() instanceof SinglePoolElement single) {
				String path = single.getTemplateLocation().getPath();
				// A farm is a farmer's place of work as the village made it, under the open sky; a house needs its roof.
				if (path.contains("/houses/") && (path.contains("farm") || !context.level().canSeeSky(anchor.above()))) {
					return ConditionResult.of(true);
				}
			}
		}

		return ConditionResult.of(false);
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.village_house");
	}
}
