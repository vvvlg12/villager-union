package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.ChessBoard;
import com.vvvlg.fairtrade.core.ChessEngine;
import com.vvvlg.fairtrade.core.FishFame;
import com.vvvlg.fairtrade.network.ChessMovePayload;
import com.vvvlg.fairtrade.network.ChessPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The Stalefish: a singing fish of rank {@code chess_rank} or more that hangs over a lit campfire dries in
 * {@code chess_dry_seconds} into a fish that plays chess ({@link StalefishBlock}). A player who clicks it plays white
 * against it, on the server: every move of the player's is checked, and the fish answers with {@link ChessEngine}.
 * Games live only while the server runs, one a player.
 */
public final class Stalefish {
	/** Players this close hear the end of a game; villagers this close cheer the player's win. */
	private static final double NEWS = 16.0;
	private static final Map<UUID, Game> GAMES = new ConcurrentHashMap<>();

	private Stalefish() {
	}

	/** A game going on: where, the position, the positions so far (for repetitions), and the fish's dice. */
	private static final class Game {
		final GlobalPos fish;
		ChessBoard board = ChessBoard.start();
		final List<String> keys = new ArrayList<>();
		final Random random;
		int lastMove = -1;
		int result = ChessPayload.PLAYING;
		Component line;
		int eval;

		Game(GlobalPos fish, long seed) {
			this.fish = fish;
			this.random = new Random(seed);
			this.keys.add(this.board.key());
			this.line = ServerText.tr("fairtrade.stalefish.say.start." + this.random.nextInt(3));
		}
	}

	public static void clear() {
		GAMES.clear();
	}

	public static boolean enabled() {
		return SingingFish.enabled() && ConfigManager.get().fish.chess;
	}

	// ---- Drying ----------------------------------------------------------------------------------------------------------

	/** Once a second, from a singing fish: a legend over a lit campfire dries a second more, and once dry turns. */
	static void dry(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		Block stalefish = FairTradeContent.stalefish();
		if (!enabled() || stalefish == null || FishFame.rank(fish.memory.fame, config.fameStep) < config.chessRank || !overFire(level, pos)) {
			return;
		}

		fish.memory.dried++;
		fish.setChanged();
		Vec3 at = Vec3.atCenterOf(pos);
		if (fish.memory.dried % 5 == 0) {
			level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.3, at.z, 2, 0.2, 0.1, 0.2, 0.01);
		}

		if (fish.memory.dried < config.chessDrySeconds) {
			return;
		}

		turn(level, pos, state);
	}

	/** Turns a singing fish into the Stalefish, facing the same way. */
	public static void turn(ServerLevel level, BlockPos pos, BlockState state) {
		Block stalefish = FairTradeContent.stalefish();
		if (stalefish == null) {
			return;
		}

		level.setBlockAndUpdate(pos, stalefish.defaultBlockState().setValue(StalefishBlock.FACING, state.getValue(SingingFishBlock.FACING)));
		Vec3 at = Vec3.atCenterOf(pos);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.3, at.z, 6, 0.2, 0.2, 0.2, 0.02);
		level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.4F);
		for (ServerPlayer near : level.getPlayers(p -> p.distanceToSqr(at) < NEWS * NEWS)) {
			near.sendSystemMessage(ServerText.tr("fairtrade.stalefish.dried"));
			FairTradeAdvancements.award(near, FairTradeAdvancements.STALEFISH);
		}
	}

	/** A lit campfire right below, up to three blocks down with only air between. */
	private static boolean overFire(ServerLevel level, BlockPos pos) {
		for (int down = 1; down <= 3; down++) {
			BlockState below = level.getBlockState(pos.below(down));
			if (CampfireBlock.isLitCampfire(below)) {
				return true;
			}

			if (!below.isAir()) {
				return false;
			}
		}

		return false;
	}

	// ---- Games -----------------------------------------------------------------------------------------------------------

	/** A click on the Stalefish: the player's game there goes on, or a new one starts. */
	public static void open(ServerPlayer player, BlockPos pos) {
		if (!enabled()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.off"));
			return;
		}

		if (!Platform.INSTANCE.canSend(player, ChessPayload.TYPE)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.no_screen"));
			return;
		}

		GlobalPos at = GlobalPos.of(player.level().dimension(), pos.immutable());
		Game game = GAMES.get(player.getUUID());
		if (game == null || !game.fish.equals(at) || game.result != ChessPayload.PLAYING) {
			game = new Game(at, player.level().getGameTime() ^ player.getUUID().getLeastSignificantBits());
			GAMES.put(player.getUUID(), game);
		}

		player.level().playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.7F, 0.8F);
		send(player, game, pos);
	}

	/** Starts a game from a position, for tests: the player is white whatever side is to move. */
	public static void openAt(ServerPlayer player, BlockPos pos, String fen) {
		Game game = new Game(GlobalPos.of(player.level().dimension(), pos.immutable()), 1L);
		ChessBoard board = ChessBoard.parse(fen);
		if (board != null) {
			game.board = board;
			game.keys.clear();
			game.keys.add(board.key());
		}

		GAMES.put(player.getUUID(), game);
		send(player, game, pos);
	}

	/** The player's move, or giving up, or asking for a new game: checked against the game the server keeps. */
	public static void move(ServerPlayer player, ChessMovePayload payload) {
		Game game = GAMES.get(player.getUUID());
		ServerLevel level = player.level();
		BlockPos pos = payload.fish();
		if (!enabled() || game == null || !game.fish.equals(GlobalPos.of(level.dimension(), pos)) || !near(player, pos)) {
			return;
		}

		if (payload.move() == ChessMovePayload.NEW_GAME) {
			if (game.result != ChessPayload.PLAYING) {
				GAMES.remove(player.getUUID());
				open(player, pos);
			}

			return;
		}

		if (game.result != ChessPayload.PLAYING) {
			return;
		}

		if (payload.move() == ChessMovePayload.RESIGN) {
			end(player, level, pos, game, ChessPayload.LOST, "resign");
			return;
		}

		if (!game.board.whiteToMove() || !game.board.legalMoves().contains(payload.move())) {
			// Out of step, or a move the rules don't allow: the client gets the game as it is.
			send(player, game, pos);
			return;
		}

		play(game, payload.move());
		level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.5F, 1.3F);
		if (over(player, level, pos, game, true)) {
			return;
		}

		FairTradeConfig.Fish config = ConfigManager.get().fish;
		ChessEngine.Choice choice = ChessEngine.choose(game.board, config.chessDepth, config.chessSloppiness, game.random);
		if (choice.move() < 0) {
			over(player, level, pos, game, true);
			return;
		}

		boolean took = game.board.captures(choice.move());
		play(game, choice.move());
		level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 0.9F);
		if (over(player, level, pos, game, false)) {
			return;
		}

		// The fish's score is for itself (black); the screen's is for white.
		game.eval = -choice.score();
		game.line = talk(game, choice.score(), took);
		send(player, game, pos);
	}

	private static void play(Game game, int move) {
		game.board = game.board.play(move);
		game.lastMove = move;
		game.keys.add(game.board.key());
	}

	/** What the fish says after its move, by how it sees the position (its own score) and whether it took a piece. */
	private static Component talk(Game game, int score, boolean took) {
		String eval = String.format(Locale.ROOT, "%+.1f", score / 100.0);
		if (game.board.inCheck()) {
			return ServerText.tr("fairtrade.stalefish.say.check." + game.random.nextInt(3), eval);
		}

		String mood = score >= ChessEngine.MATE - 100 ? "mating" : score > 300 ? "winning" : score > 80 ? "better" : score >= -80 ? "even" : score >= -300 ? "worse" : "losing";
		if (took && score >= -80 && game.random.nextBoolean()) {
			mood = "took";
		}

		return ServerText.tr("fairtrade.stalefish.say." + mood + "." + game.random.nextInt(3), eval);
	}

	/** Whether the game ended with the last move; if so it is settled. {@code byPlayer}: the player made it. */
	private static boolean over(ServerPlayer player, ServerLevel level, BlockPos pos, Game game, boolean byPlayer) {
		ChessBoard.Status status = game.board.status();
		boolean repeated = game.keys.stream().filter(game.board.key()::equals).count() >= 3;
		if (status == ChessBoard.Status.CHECKMATE) {
			end(player, level, pos, game, byPlayer ? ChessPayload.WON : ChessPayload.LOST, byPlayer ? "won" : "mated");
			return true;
		}

		if (status.over() || repeated) {
			end(player, level, pos, game, ChessPayload.DRAWN, "draw");
			return true;
		}

		return false;
	}

	private static void end(ServerPlayer player, ServerLevel level, BlockPos pos, Game game, int result, String how) {
		game.result = result;
		game.line = ServerText.tr("fairtrade.stalefish.say." + how + "." + game.random.nextInt(3));
		game.eval = result == ChessPayload.WON ? ChessEngine.MATE : result == ChessPayload.LOST ? -ChessEngine.MATE : 0;
		Vec3 at = Vec3.atCenterOf(pos);
		if (result == ChessPayload.WON) {
			// The fish crumbles a little; the villagers around cheer the player.
			level.playSound(null, pos, SoundEvents.TURTLE_EGG_CRACK, SoundSource.BLOCKS, 0.8F, 0.7F);
			level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.01);
			for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(NEWS), v -> v.isAlive() && !v.isSleeping())) {
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 5, 0.3, 0.3, 0.3, 0.0);
				level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 0.8F, 1.0F);
			}

			FairTradeAdvancements.award(player, FairTradeAdvancements.STALEFISH_WIN);
			news(level, at, ServerText.tr("fairtrade.stalefish.news.won", player.getDisplayName()));
		} else if (result == ChessPayload.LOST) {
			// A dried fish can't sing, but it can still play a little fanfare on its board.
			int[] notes = {12, 16, 19, 24};
			for (int i = 0; i < notes.length; i++) {
				level.playSound(null, pos, NoteBlockInstrument.BELL.getSoundEvent().value(), SoundSource.RECORDS, 0.7F, com.vvvlg.fairtrade.core.FishScore.pitch(notes[i]));
			}

			level.sendParticles(ParticleTypes.NOTE, at.x, at.y + 0.4, at.z, 4, 0.3, 0.2, 0.3, 1.0);
			news(level, at, ServerText.tr("fairtrade.stalefish.news.lost", player.getDisplayName()));
		} else {
			news(level, at, ServerText.tr("fairtrade.stalefish.news.draw", player.getDisplayName()));
		}

		send(player, game, pos);
	}

	private static void news(ServerLevel level, Vec3 at, Component line) {
		for (ServerPlayer near : level.getPlayers(p -> p.distanceToSqr(at) < NEWS * NEWS)) {
			near.sendOverlayMessage(line);
		}
	}

	private static boolean near(ServerPlayer player, BlockPos pos) {
		double reach = ConfigManager.get().fish.chessReach;
		return player.distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach && player.level().getBlockState(pos).getBlock() instanceof StalefishBlock;
	}

	private static void send(ServerPlayer player, Game game, BlockPos pos) {
		Platform.INSTANCE.send(player, new ChessPayload(pos, game.board.fen(), game.lastMove, game.result, game.line, game.eval));
	}

	/** The player's game, as the client sees it, for tests; null with none. */
	public static @Nullable String fen(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game == null ? null : game.board.fen();
	}

	/** The result of the player's game ({@link ChessPayload#PLAYING} and the rest), -1 with none; for tests. */
	public static int result(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game == null ? -1 : game.result;
	}
}
