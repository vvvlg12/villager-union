package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.BlueprintSummary;
import com.vvvlg.fairtrade.ledger.ProfessionInfo;
import com.vvvlg.fairtrade.ledger.VillageInfo;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the ledger book.
 *
 * @param professions  every profession with its trades and shop rule
 * @param tierPrices   price change at a stall, a shop and a store, in percent
 * @param tierXp       experience change at a stall, a shop and a store, in percent
 * @param village      the village around the player
 * @param blueprints   buildings to copy; their blocks come when the player opens one
 * @param open         the page to open: "" for the one read last, a profession id, or "villager:<entity id>"
 */
public record LedgerBookPayload(List<ProfessionInfo> professions, List<Integer> tierPrices, List<Integer> tierXp, VillageInfo village,
	List<BlueprintSummary> blueprints, String open) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<LedgerBookPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("ledger_book"));

	public static final StreamCodec<RegistryFriendlyByteBuf, LedgerBookPayload> CODEC = StreamCodec.composite(
		ProfessionInfo.STREAM_CODEC.apply(ByteBufCodecs.list()), LedgerBookPayload::professions,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), LedgerBookPayload::tierPrices,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), LedgerBookPayload::tierXp,
		VillageInfo.STREAM_CODEC, LedgerBookPayload::village,
		BlueprintSummary.STREAM_CODEC.apply(ByteBufCodecs.list()), LedgerBookPayload::blueprints,
		ByteBufCodecs.STRING_UTF8, LedgerBookPayload::open,
		LedgerBookPayload::new
	);

	/** The "open" value for a villager's page in the village tab. */
	public static String villagerPage(int entityId) {
		return "villager:" + entityId;
	}

	@Override
	public CustomPacketPayload.Type<LedgerBookPayload> type() {
		return TYPE;
	}
}
