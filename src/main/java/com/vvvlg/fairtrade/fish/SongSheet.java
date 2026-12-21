package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.content.FairTradeContent;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jspecify.annotations.Nullable;

/**
 * A sheet of music: one song (a "sheet" song of the fish's, see {@link FishSong#sheet}) that a deluxe fish learns from it.
 * The song's id and its title's key ride in the stack's custom data, so a client names the sheet without the songs.
 */
public class SongSheet extends Item {
	/** In the stack's custom data: the song's id, and its title's translation key. */
	static final String SONG = "fairtrade_song";
	static final String TITLE = "fairtrade_song_title";

	public SongSheet(Properties properties) {
		super(properties);
	}

	/** A sheet of the song; empty without the item or the song. */
	public static ItemStack of(FishSongs.@Nullable Entry entry) {
		Item item = FairTradeContent.songSheet();
		if (item == null || entry == null) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = new ItemStack(item);
		CompoundTag tag = new CompoundTag();
		tag.putString(SONG, entry.id().toString());
		tag.putString(TITLE, entry.song().title());
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return stack;
	}

	/** A sheet of a song picked at random from the songs only sheets teach (the anthem left to the union); empty if none. */
	public static ItemStack random(RandomSource random, String anthem) {
		List<FishSongs.Entry> sheets = new ArrayList<>();
		for (FishSongs.Entry entry : FishSongs.INSTANCE.all()) {
			if (entry.song().sheet() && !entry.id().toString().equals(anthem)) {
				sheets.add(entry);
			}
		}

		return sheets.isEmpty() ? ItemStack.EMPTY : of(sheets.get(random.nextInt(sheets.size())));
	}

	/** The song a sheet teaches, by its id; "" for a blank one. */
	public static String song(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? "" : data.copyTag().getStringOr(SONG, "");
	}

	@Override
	public Component getName(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		String title = data == null ? "" : data.copyTag().getStringOr(TITLE, "");
		return title.isEmpty() ? super.getName(stack) : Component.translatable("item.fairtrade.song_sheet.named", Component.translatable(title));
	}
}
