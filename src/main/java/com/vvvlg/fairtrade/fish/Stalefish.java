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
import java.util.Iterator;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariants;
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
 * Games live only while the server runs, one a player. A ginger cat that comes up to the board takes the game over:
 * it plays the player's moves, better than the fish, and its win counts as the cat's, not the player's.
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
		/** The ginger cat playing for the player, if one is at the board. */
		@Nullable UUID cat;
		Component catName = Component.empty();
		/** What the cat said last; empty with no cat. */
		Component catLine = Component.empty();
		/** The cat made a move in this game: a win is the cat's then. */
		boolean catPlayed;
		long catNext;
		/** The chess table the game is played at; its board shows the game to everyone around. */
		@Nullable BlockPos table;
		/** When the fish answers white's last move (it takes a moment to think); 0 when it is not to move. */
		long replyAt;
		/** The player has the chess screen open: updates go to it. Closing the screen stops them, so it doesn't pop up again. */
		boolean watching = true;
		/** When the player last did something in this game: an idle game doesn't keep the table from others. */
		long active;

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

		BlockPos table = table(player.level(), pos);
		if (table == null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.need_table"));
			return;
		}

		start(player, pos, table);
	}

	/** A click on a chess table: the game against the Stalefish near it. */
	public static void openAtTable(ServerPlayer player, BlockPos table) {
		if (!enabled()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.off"));
			return;
		}

		if (!Platform.INSTANCE.canSend(player, ChessPayload.TYPE)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.no_screen"));
			return;
		}

		BlockPos fish = near(player.level(), table, StalefishBlock.class);
		if (fish == null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.chess_table.no_fish"));
			return;
		}

		start(player, fish, table);
	}

	private static void start(ServerPlayer player, BlockPos pos, BlockPos table) {
		ServerLevel level = player.level();
		// One game at a table: someone else's going on there keeps it.
		for (Map.Entry<UUID, Game> entry : GAMES.entrySet()) {
			Game other = entry.getValue();
			ServerPlayer rival = level.getServer().getPlayerList().getPlayer(entry.getKey());
			if (!entry.getKey().equals(player.getUUID()) && other.result == ChessPayload.PLAYING && table.equals(other.table) && rival != null
				&& rival.level() == level && near(rival, other.fish.pos()) && level.getGameTime() - other.active < ConfigManager.get().fish.chessTableHoldSeconds * 20L) {
				player.sendOverlayMessage(ServerText.tr("fairtrade.chess_table.busy", rival.getDisplayName()));
				return;
			}
		}

		GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
		Game game = GAMES.get(player.getUUID());
		if (game == null || !game.fish.equals(at) || game.result != ChessPayload.PLAYING) {
			if (game != null) {
				letCatGo(level.getServer().getLevel(game.fish.dimension()), game);
			}

			game = new Game(at, level.getGameTime() ^ player.getUUID().getLeastSignificantBits());
			GAMES.put(player.getUUID(), game);
		}

		game.table = table.immutable();
		game.watching = true;
		game.active = level.getGameTime();
		level.playSound(null, table, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.7F, 0.8F);
		send(player, game, pos);
	}

	/** The chess table nearest the fish, within {@code chess_table_reach}; null with none. */
	public static @Nullable BlockPos table(ServerLevel level, BlockPos fish) {
		return near(level, fish, ChessTableBlock.class);
	}

	/** The nearest block of that kind within {@code chess_table_reach} of a place; null with none. */
	private static @Nullable BlockPos near(ServerLevel level, BlockPos from, Class<? extends Block> kind) {
		int reach = (int) Math.ceil(ConfigManager.get().fish.chessTableReach);
		BlockPos best = null;
		for (BlockPos at : BlockPos.betweenClosed(from.offset(-reach, -reach, -reach), from.offset(reach, reach, reach))) {
			if (kind.isInstance(level.getBlockState(at).getBlock()) && at.distSqr(from) <= reach * reach && (best == null || at.distSqr(from) < best.distSqr(from))) {
				best = at.immutable();
			}
		}

		return best;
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

		game.table = table(player.level(), pos);
		GAMES.put(player.getUUID(), game);
		send(player, game, pos);
	}

	/** The player's move, or giving up, or asking for a new game: checked against the game the server keeps. */
	public static void move(ServerPlayer player, ChessMovePayload payload) {
		Game game = GAMES.get(player.getUUID());
		ServerLevel level = player.level();
		BlockPos pos = payload.fish();
		if (game == null || !game.fish.equals(GlobalPos.of(level.dimension(), pos))) {
			return;
		}

		if (payload.move() == ChessMovePayload.CLOSED) {
			game.watching = false;
			return;
		}

		game.watching = true;
		if (!enabled() || !near(player, pos)) {
			player.sendOverlayMessage(ServerText.tr(enabled() ? "fairtrade.stalefish.too_far" : "fairtrade.stalefish.off"));
			send(player, game, pos);
			return;
		}

		game.active = level.getGameTime();
		if (payload.move() == ChessMovePayload.NEW_GAME) {
			if (game.result == ChessPayload.PLAYING) {
				send(player, game, pos);
				return;
			}

			// The new game is at the same table, if it still stands.
			BlockPos table = game.table != null && level.getBlockState(game.table).getBlock() instanceof ChessTableBlock ? game.table : table(level, pos);
			if (table == null) {
				player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.need_table"));
				return;
			}

			start(player, pos, table);
			return;
		}

		if (game.result != ChessPayload.PLAYING) {
			return;
		}

		if (payload.move() == ChessMovePayload.RESIGN) {
			end(player, level, pos, game, ChessPayload.LOST, "resign");
			return;
		}

		if (payload.move() == ChessMovePayload.OFFER_DRAW) {
			offer(player, level, pos, game);
			return;
		}

		if (game.cat != null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.stalefish.cat.busy", game.catName));
			send(player, game, pos);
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

		reply(player, level, pos, game);
	}

	/**
	 * A draw offered: the fish agrees only when it stands worse by {@code chess_draw_accept} or more (by its own last look
	 * at the board); otherwise it says no and the game goes on.
	 */
	private static void offer(ServerPlayer player, ServerLevel level, BlockPos pos, Game game) {
		if (!game.board.whiteToMove() || game.replyAt > 0) {
			send(player, game, pos);
			return;
		}

		if (game.eval >= ConfigManager.get().fish.chessDrawAccept) {
			end(player, level, pos, game, ChessPayload.DRAWN, "agreed");
			return;
		}

		game.line = ServerText.tr("fairtrade.stalefish.say.no_draw." + game.random.nextInt(3));
		bubbles(level, pos);
		send(player, game, pos);
	}

	/** The fish will answer white's move after {@code chess_reply_ticks}; the move is shown meanwhile. */
	private static void reply(ServerPlayer player, ServerLevel level, BlockPos pos, Game game) {
		int ticks = ConfigManager.get().fish.chessReplyTicks;
		if (ticks <= 0) {
			answer(player, level, pos, game);
			return;
		}

		game.replyAt = level.getGameTime() + ticks;
		send(player, game, pos);
	}

	/** The fish's move after white's, and what it says. */
	private static void answer(ServerPlayer player, ServerLevel level, BlockPos pos, Game game) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		ChessEngine.Choice choice = ChessEngine.choose(game.board, config.chessDepth, config.chessSloppiness, game.random);
		if (choice.move() < 0) {
			over(player, level, pos, game, true);
			return;
		}

		boolean took = game.board.captures(choice.move());
		play(game, choice.move());
		bubbles(level, pos);
		level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 0.9F);
		if (over(player, level, pos, game, false)) {
			return;
		}

		// The fish's score is for itself (black); the screen's is for white.
		game.eval = -choice.score();
		game.line = game.cat != null && game.random.nextInt(3) > 0 ? ServerText.tr("fairtrade.stalefish.say.cat." + game.random.nextInt(4))
			: talk(game, choice.score(), took);
		send(player, game, pos);
	}

	// ---- The ginger cat ---------------------------------------------------------------------------------------------------

	/**
	 * Every half second: a ginger cat near the board of a game going on takes the player's side (and a name, if it had
	 * none); it holds still, looks at the board and plays white's moves one by one; when it walks off, the player plays again.
	 */
	public static void serverTick(MinecraftServer server) {
		if (GAMES.isEmpty()) {
			return;
		}

		boolean catTime = server.getTickCount() % 10 == 0;

		FairTradeConfig.Fish config = ConfigManager.get().fish;
		for (Iterator<Map.Entry<UUID, Game>> it = GAMES.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<UUID, Game> entry = it.next();
			Game game = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			ServerLevel level = server.getLevel(game.fish.dimension());
			if (game.result != ChessPayload.PLAYING) {
				if (player == null) {
					// A finished game of a player who left: nothing to come back to.
					it.remove();
				}

				continue;
			}

			if (level == null) {
				continue;
			}

			BlockPos pos = game.fish.pos();
			if (level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof StalefishBlock)) {
				// The fish was taken down: the game is off, and the screen says so instead of waiting for an answer.
				letCatGo(level, game);
				game.result = ChessPayload.GONE;
				game.replyAt = 0;
				if (player != null && player.level() == level) {
					send(player, game, pos);
				}

				continue;
			}

			if (player == null || player.level() != level || !enabled() || !level.isLoaded(pos)) {
				// The player is away: the cat doesn't sit at the board for nobody.
				letCatGo(level, game);
				continue;
			}

			if (game.replyAt > 0) {
				if (level.getGameTime() >= game.replyAt) {
					game.replyAt = 0;
					if (!game.board.whiteToMove()) {
						answer(player, level, pos, game);
					}
				}

				continue;
			}

			if (!catTime) {
				continue;
			}

			Cat cat = config.chessCat ? cat(level, game.table != null ? game.table : pos, game, config.chessCatReach) : null;
			if (cat == null) {
				if (game.cat != null) {
					standUp(level, game);
					game.cat = null;
					game.catLine = Component.empty();
					game.line = ServerText.tr("fairtrade.stalefish.say.cat_gone." + game.random.nextInt(2));
					send(player, game, pos);
				}

				continue;
			}

			long now = level.getGameTime();
			Vec3 at = Vec3.atCenterOf(pos);
			cat.getNavigation().stop();
			cat.setInSittingPose(true);
			Vec3 board = game.table != null ? Vec3.atCenterOf(game.table) : at;
			cat.getLookControl().setLookAt(board.x, board.y, board.z);
			if (game.cat == null || !game.cat.equals(cat.getUUID())) {
				if (!cat.hasCustomName()) {
					cat.setCustomName(ServerText.tr("fairtrade.stalefish.cat.name"));
				}

				game.cat = cat.getUUID();
				seat(level, game, cat);
				game.catName = cat.getDisplayName();
				game.catLine = catSays(game, "fairtrade.stalefish.cat.came." + game.random.nextInt(3));
				game.line = ServerText.tr("fairtrade.stalefish.say.cat.0");
				game.catNext = now + config.chessCatThinkTicks;
				player.sendSystemMessage(ServerText.tr("fairtrade.stalefish.cat.takes", game.catName));
				cat.playAmbientSound();
				send(player, game, pos);
				continue;
			}

			if (!game.board.whiteToMove() || now < game.catNext) {
				continue;
			}

			ChessEngine.Choice choice = ChessEngine.choose(game.board, config.chessCatDepth, 0, game.random);
			if (choice.move() < 0) {
				continue;
			}

			game.catPlayed = true;
			game.catNext = now + config.chessCatThinkTicks;
			play(game, choice.move());
			level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.5F, 1.3F);
			cat.playAmbientSound();
			game.catLine = catSays(game, "fairtrade.stalefish.cat.say." + game.random.nextInt(6));
			if (!over(player, level, pos, game, true)) {
				reply(player, level, pos, game);
			}
		}
	}

	/** A line of the cat's, its name first. */
	private static Component catSays(Game game, String key) {
		return Component.empty().append(game.catName.copy().withStyle(net.minecraft.ChatFormatting.GOLD)).append(": ").append(ServerText.tr(key));
	}

	/** Puts the cat on white's side of the table, facing the board, if there is room to sit there. */
	private static void seat(ServerLevel level, Game game, Cat cat) {
		if (game.table == null || !(level.getBlockState(game.table).getBlock() instanceof ChessTableBlock)) {
			return;
		}

		net.minecraft.core.Direction side = level.getBlockState(game.table).getValue(ChessTableBlock.FACING);
		BlockPos seat = game.table.relative(side);
		if (level.getBlockState(seat).getCollisionShape(level, seat).isEmpty() && !level.getBlockState(seat.below()).getCollisionShape(level, seat.below()).isEmpty()) {
			cat.teleportTo(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5);
			float yaw = side.getOpposite().toYRot();
			cat.setYRot(yaw);
			cat.setYHeadRot(yaw);
		}

		cat.setInSittingPose(true);
	}

	/** The game's cat, if any, gets up and is no longer the player's. */
	private static void letCatGo(@Nullable ServerLevel level, Game game) {
		if (game.cat == null) {
			return;
		}

		if (level != null) {
			standUp(level, game);
		}

		game.cat = null;
		game.catLine = Component.empty();
	}

	/** The cat playing a game gets up (unless its owner told it to sit). */
	private static void standUp(ServerLevel level, Game game) {
		if (game.cat != null && level.getEntity(game.cat) instanceof Cat cat && !cat.isOrderedToSit()) {
			cat.setInSittingPose(false);
		}
	}

	/** A player near the cat holds something it likes: it goes after it, and the board can wait. */
	private static boolean lured(ServerLevel level, Cat cat) {
		for (ServerPlayer player : level.getPlayers(p -> p.distanceToSqr(cat) < 36.0)) {
			if (cat.isFood(player.getMainHandItem()) || cat.isFood(player.getOffhandItem())) {
				return true;
			}
		}

		return false;
	}

	/** The cat plays another game already. */
	private static boolean busy(Cat cat, Game game) {
		for (Game other : GAMES.values()) {
			if (other != game && other.result == ChessPayload.PLAYING && cat.getUUID().equals(other.cat)) {
				return true;
			}
		}

		return false;
	}

	/** The cat playing this game if it is still near, or else the nearest ginger cat to the board; null with none. */
	private static @Nullable Cat cat(ServerLevel level, BlockPos pos, Game game, double reach) {
		Vec3 at = Vec3.atCenterOf(pos);
		if (game.cat != null && level.getEntity(game.cat) instanceof Cat playing && playing.isAlive() && playing.distanceToSqr(at) <= reach * reach && !lured(level, playing)) {
			return playing;
		}

		Cat nearest = null;
		for (Cat cat : level.getEntitiesOfClass(Cat.class, new AABB(pos).inflate(reach), c -> c.isAlive() && c.getVariant().is(CatVariants.RED) && !lured(level, c) && !busy(c, game))) {
			if (cat.distanceToSqr(at) <= reach * reach && (nearest == null || cat.distanceToSqr(at) < nearest.distanceToSqr(at))) {
				nearest = cat;
			}
		}

		return nearest;
	}


	/** A few bubbles from the fish's mouth: it is talking. */
	private static void bubbles(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof StalefishBlock)) {
			return;
		}

		net.minecraft.core.Direction facing = state.getValue(StalefishBlock.FACING);
		Vec3 at = Vec3.atCenterOf(pos).add(facing.getStepX() * 0.35, 0.1, facing.getStepZ() * 0.35);
		level.sendParticles(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, 5, 0.08, 0.08, 0.08, 0.02);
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
		game.replyAt = 0;
		standUp(level, game);
		boolean cat = result == ChessPayload.WON && game.catPlayed;
		game.line = ServerText.tr("fairtrade.stalefish.say." + (cat ? "cat_won" : how) + "." + game.random.nextInt(3));
		boolean sweep = game.cat != null && result == ChessPayload.LOST && game.table != null && ConfigManager.get().fish.chessCatSweeps;
		if (game.cat != null) {
			game.catLine = catSays(game, "fairtrade.stalefish.cat." + (sweep ? "swept" : result == ChessPayload.WON ? "won" : result == ChessPayload.LOST ? "lost" : "drew"));
		}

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

			if (cat) {
				// A win the cat played is the cat's: a joke advancement, not the grandmaster's.
				FairTradeAdvancements.award(player, FairTradeAdvancements.STALEFISH_CAT);
				news(level, at, ServerText.tr("fairtrade.stalefish.news.cat_won", game.catName, player.getDisplayName()));
			} else {
				FairTradeAdvancements.award(player, FairTradeAdvancements.STALEFISH_WIN);
				news(level, at, ServerText.tr("fairtrade.stalefish.news.won", player.getDisplayName()));
			}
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
		if (sweep) {
			sweep(level, game);
		}
	}

	/** The cat lost and swipes the pieces off the table, as cats do with things on tables. The kings it leaves: it likes kings. */
	private static void sweep(ServerLevel level, Game game) {
		if (!(level.getBlockEntity(game.table) instanceof ChessTableBlockEntity table)) {
			return;
		}

		StringBuilder fen = new StringBuilder();
		for (int rank = 7; rank >= 0; rank--) {
			int empty = 0;
			for (int file = 0; file < 8; file++) {
				int piece = game.board.at(rank * 8 + file);
				if (Math.abs(piece) == ChessBoard.KING) {
					if (empty > 0) {
						fen.append(empty);
						empty = 0;
					}

					fen.append(piece > 0 ? 'K' : 'k');
				} else {
					empty++;
				}
			}

			if (empty > 0) {
				fen.append(empty);
			}

			if (rank > 0) {
				fen.append('/');
			}
		}

		if (table.show(fen + " w - - 0 1", -1, level.getGameTime())) {
			BlockState state = level.getBlockState(game.table);
			level.sendBlockUpdated(game.table, state, state, 3);
		}

		Vec3 top = Vec3.atCenterOf(game.table).add(0.0, 0.3, 0.0);
		level.sendParticles(ParticleTypes.POOF, top.x, top.y, top.z, 10, 0.35, 0.05, 0.35, 0.02);
		for (int i = 0; i < 4; i++) {
			level.playSound(null, game.table, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 0.8F + 0.25F * i);
		}

		if (level.getEntity(game.cat) instanceof Cat cat) {
			cat.playAmbientSound();
		}

		news(level, top, ServerText.tr("fairtrade.stalefish.news.swept", game.catName));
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
		if (game.watching) {
			Platform.INSTANCE.send(player, new ChessPayload(pos, game.board.fen(), game.lastMove, game.result, game.line, game.eval, game.catLine));
		}

		ServerLevel level = player.level();
		if (game.table != null && level.getBlockEntity(game.table) instanceof ChessTableBlockEntity table && table.show(game.board.fen(), game.lastMove, level.getGameTime())) {
			BlockState state = level.getBlockState(game.table);
			level.sendBlockUpdated(game.table, state, state, 3);
		}
	}

	/** The player's game, as the client sees it, for tests; null with none. */
	public static @Nullable String fen(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game == null ? null : game.board.fen();
	}

	/** The table the player's game is played at; null with none. For tests. */
	public static @Nullable BlockPos table(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game == null ? null : game.table;
	}

	/** Whether the player's screen gets the game's updates; for tests. */
	public static boolean watching(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game != null && game.watching;
	}

	/** Whether a cat plays the player's game now; for tests. */
	public static boolean catPlays(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game != null && game.cat != null;
	}

	/** The result of the player's game ({@link ChessPayload#PLAYING} and the rest), -1 with none; for tests. */
	public static int result(ServerPlayer player) {
		Game game = GAMES.get(player.getUUID());
		return game == null ? -1 : game.result;
	}
}
