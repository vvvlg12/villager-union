package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the union tablet. The server writes every line (in words in survival, in numbers in creative),
 * so the screen only shows them.
 *
 * @param village    which village: the bell it is about
 * @param affairs    "My affairs": what the village holds against the player, and what is coming
 * @param villagers  "Villagers": one line per villager of the village
 * @param exact      the lines carry the numbers (creative), else words
 */
public record UnionTabletPayload(Component village, List<Component> affairs, List<Component> villagers, boolean exact) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UnionTabletPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("union_tablet"));
	/** Lines of each list at most. */
	public static final int MAX_LINES = 64;

	public static final StreamCodec<RegistryFriendlyByteBuf, UnionTabletPayload> CODEC = StreamCodec.composite(
		ComponentSerialization.TRUSTED_STREAM_CODEC, UnionTabletPayload::village,
		ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LINES)), UnionTabletPayload::affairs,
		ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LINES)), UnionTabletPayload::villagers,
		ByteBufCodecs.BOOL, UnionTabletPayload::exact,
		UnionTabletPayload::new
	);

	public UnionTabletPayload {
		affairs = List.copyOf(affairs.size() > MAX_LINES ? affairs.subList(0, MAX_LINES) : affairs);
		villagers = List.copyOf(villagers.size() > MAX_LINES ? villagers.subList(0, MAX_LINES) : villagers);
	}

	@Override
	public CustomPacketPayload.Type<UnionTabletPayload> type() {
		return TYPE;
	}
}
