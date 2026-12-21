package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.CustomSong;
import com.vvvlg.fairtrade.network.OpenComposerPayload;
import com.vvvlg.fairtrade.network.SaveSongPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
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
	/** In the stack's custom data: a song a player wrote (see {@link CustomSong#encode}). */
	static final String CUSTOM = "fairtrade_song_custom";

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

	/** A sheet with a song a player wrote on it; empty without the item. */
	public static ItemStack written(CustomSong song) {
		Item item = FairTradeContent.songSheet();
		if (item == null) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = new ItemStack(item);
		CompoundTag tag = new CompoundTag();
		tag.putString(CUSTOM, song.encode());
		tag.putString(TITLE, song.title());
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return stack;
	}

	/** The song a player wrote on a sheet; null for any other (or one no longer good). */
	public static @Nullable CustomSong custom(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		String line = data == null ? "" : data.copyTag().getStringOr(CUSTOM, "");
		return line.isEmpty() ? null : CustomSong.parse(line, ConfigManager.get().fish.composeSteps);
	}

	/** Whether nothing is written on a sheet: a blank one, which the composer writes on. */
	public static boolean blank(ItemStack stack) {
		Item sheet = FairTradeContent.songSheet();
		if (sheet == null || !stack.is(sheet)) {
			return false;
		}

		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null || data.copyTag().getStringOr(SONG, "").isEmpty() && data.copyTag().getStringOr(CUSTOM, "").isEmpty();
	}

	/** A right-click in the air with a blank sheet: the composer opens (on the client's side the click is only taken). */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		if (!SingingFish.enabled() || !config.compose || player.isSpectator() || !blank(player.getItemInHand(hand))) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			if (Platform.INSTANCE.canSend(serverPlayer, OpenComposerPayload.TYPE)) {
				Platform.INSTANCE.send(serverPlayer, new OpenComposerPayload(config.composeSteps));
			} else {
				serverPlayer.sendOverlayMessage(ServerText.tr("fairtrade.fish.compose.no_screen"));
			}
		}

		return InteractionResult.SUCCESS;
	}

	/** The player saved the composer: the song goes on the blank sheet in their hand, checked here as if nothing was checked before. */
	public static void save(ServerPlayer player, SaveSongPayload payload) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		if (!SingingFish.enabled() || !config.compose || player.isSpectator()) {
			return;
		}

		ItemStack held = blank(player.getMainHandItem()) ? player.getMainHandItem() : blank(player.getOffhandItem()) ? player.getOffhandItem() : ItemStack.EMPTY;
		if (held.isEmpty()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.fish.compose.no_sheet"));
			return;
		}

		CustomSong song = CustomSong.parse(payload.step() + "|" + payload.voice().strip() + "|" + payload.title(), config.composeSteps);
		if (song == null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.fish.compose.bad"));
			return;
		}

		ItemStack written = written(song);
		if (written.isEmpty()) {
			return;
		}

		if (!player.getAbilities().instabuild) {
			held.shrink(1);
		}

		com.vvvlg.fairtrade.order.Orders.give(player, (net.minecraft.server.level.ServerLevel) player.level(), written);
		player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
		player.sendOverlayMessage(ServerText.tr("fairtrade.fish.compose.saved", net.minecraft.network.chat.Component.literal(song.title()).withStyle(net.minecraft.ChatFormatting.YELLOW)));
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
