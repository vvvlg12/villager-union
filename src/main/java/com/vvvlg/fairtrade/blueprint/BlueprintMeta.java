package com.vvvlg.fairtrade.blueprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;

import net.minecraft.resources.Identifier;

/**
 * The optional .json next to a blueprint file, same name: what the blocks can't tell. Everything is optional; a
 * .litematic brings its own name and author, and the profession is found from the workstation in the building.
 *
 * @param name        shown in the book; a language key works too
 * @param profession  the villager the building is for, when it holds workstations of several professions
 * @param tier        the shop tier the building is made for (1 stall, 2 shop, 3 store)
 */
public record BlueprintMeta(Optional<String> name, Optional<String> author, Optional<Identifier> profession, int tier) {
	public static final BlueprintMeta NONE = new BlueprintMeta(Optional.empty(), Optional.empty(), Optional.empty(), 3);

	public static final Codec<BlueprintMeta> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.optionalFieldOf("name").forGetter(BlueprintMeta::name),
		Codec.STRING.optionalFieldOf("author").forGetter(BlueprintMeta::author),
		Identifier.CODEC.optionalFieldOf("profession").forGetter(BlueprintMeta::profession),
		Codec.intRange(1, 3).optionalFieldOf("tier", 3).forGetter(BlueprintMeta::tier)
	).apply(instance, BlueprintMeta::new));
}
