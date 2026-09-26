package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.vvvlg.fairtrade.FairTrade;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A set of blocks written as a single string or a list: block ids and "#tag" references, mixed freely.
 * Unknown block ids are skipped with a warning so rules can mention blocks from optional mods.
 */
public final class BlockMatcher {
	public static final Codec<BlockMatcher> CODEC = Codec.withAlternative(Codec.STRING.listOf(1, 256), Codec.STRING, List::of)
		.comapFlatMap(BlockMatcher::parse, BlockMatcher::entries);

	private final List<String> entries;
	private final List<TagKey<Block>> tags;
	private final Set<Block> blocks;

	private BlockMatcher(List<String> entries, List<TagKey<Block>> tags, Set<Block> blocks) {
		this.entries = List.copyOf(entries);
		this.tags = List.copyOf(tags);
		this.blocks = Set.copyOf(blocks);
	}

	static DataResult<BlockMatcher> parse(List<String> entries) {
		List<TagKey<Block>> tags = new ArrayList<>();
		Set<Block> blocks = new HashSet<>();
		for (String entry : entries) {
			boolean isTag = entry.startsWith("#");
			Identifier id = Identifier.tryParse(isTag ? entry.substring(1) : entry);
			if (id == null) {
				return DataResult.error(() -> "Invalid block or tag id '" + entry + "'");
			}

			if (isTag) {
				tags.add(TagKey.create(Registries.BLOCK, id));
			} else if (BuiltInRegistries.BLOCK.containsKey(id)) {
				blocks.add(BuiltInRegistries.BLOCK.getValue(id));
			} else {
				FairTrade.LOGGER.warn("Shop rule mentions unknown block '{}', ignoring it", id);
			}
		}

		return DataResult.success(new BlockMatcher(entries, tags, blocks));
	}

	public boolean matches(BlockState state) {
		if (this.blocks.contains(state.getBlock())) {
			return true;
		}

		for (TagKey<Block> tag : this.tags) {
			if (state.is(tag)) {
				return true;
			}
		}

		return false;
	}

	public List<String> entries() {
		return this.entries;
	}

	public Component describe() {
		return Component.literal(String.join(", ", this.entries));
	}
}
