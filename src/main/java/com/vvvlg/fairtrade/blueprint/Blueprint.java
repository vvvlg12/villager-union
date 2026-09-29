package com.vvvlg.fairtrade.blueprint;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/**
 * A building to copy: a shop for one profession, from the mod, a data pack or the server's own folder.
 *
 * @param name         shown in the book; a language key works too
 * @param author       "" when nobody signed it
 * @param profession   the villager it is for, if known
 * @param tier         the shop tier it is made for
 * @param own          from config/fairtrade/blueprints on the server, not from the mod or a data pack
 * @param workstation  where the profession's workstation stands in it
 */
public record Blueprint(Identifier id, String name, String author, Optional<Identifier> profession, int tier, boolean own, BlueprintShape shape,
	Optional<BlockPos> workstation) {
}
