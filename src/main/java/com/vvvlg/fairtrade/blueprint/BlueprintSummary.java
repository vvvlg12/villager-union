package com.vvvlg.fairtrade.blueprint;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * What the ledger book lists of a blueprint; its blocks come separately, when the player opens it.
 *
 * @param name         a language key works too
 * @param icon         the profession's workstation, or paper
 * @param blocks       blocks that aren't air
 * @param workstation  where the workstation stands in it
 */
public record BlueprintSummary(Identifier id, String name, String author, Optional<Identifier> profession, ItemStack icon, int tier, Vec3i size,
	int blocks, List<BlueprintMaterials.Material> materials, boolean own, Optional<BlockPos> workstation) {

	public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintSummary> STREAM_CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, BlueprintSummary::id,
		ByteBufCodecs.STRING_UTF8, BlueprintSummary::name,
		ByteBufCodecs.STRING_UTF8, BlueprintSummary::author,
		ByteBufCodecs.optional(Identifier.STREAM_CODEC), BlueprintSummary::profession,
		ItemStack.STREAM_CODEC, BlueprintSummary::icon,
		ByteBufCodecs.VAR_INT, BlueprintSummary::tier,
		Vec3i.STREAM_CODEC, BlueprintSummary::size,
		ByteBufCodecs.VAR_INT, BlueprintSummary::blocks,
		BlueprintMaterials.Material.STREAM_CODEC.apply(ByteBufCodecs.list()), BlueprintSummary::materials,
		ByteBufCodecs.BOOL, BlueprintSummary::own,
		ByteBufCodecs.optional(BlockPos.STREAM_CODEC), BlueprintSummary::workstation,
		BlueprintSummary::new
	);
}
