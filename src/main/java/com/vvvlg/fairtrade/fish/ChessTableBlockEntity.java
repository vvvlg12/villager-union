package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.ChessBoard;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What a chess table shows: the position of the game played at it, the last move and when it was made (so the clients
 * can slide the piece there). Saved with the world, so a table keeps its last position.
 */
public class ChessTableBlockEntity extends BlockEntity {
	static final int FORMAT = 1;
	private String fen = ChessBoard.START;
	private int lastMove = -1;
	private long movedAt = -1L;
	private ChessBoard board;

	public ChessTableBlockEntity(BlockPos pos, BlockState state) {
		super(FairTradeContent.chessTableEntity(), pos, state);
	}

	public ChessBoard board() {
		if (this.board == null) {
			ChessBoard parsed = ChessBoard.parse(this.fen);
			this.board = parsed != null ? parsed : ChessBoard.start();
		}

		return this.board;
	}

	public int lastMove() {
		return this.lastMove;
	}

	public long movedAt() {
		return this.movedAt;
	}

	/** Shows a position; whether anything changed. A new position counts as a move made now. */
	boolean show(String fen, int lastMove, long now) {
		if (fen.equals(this.fen) && lastMove == this.lastMove) {
			return false;
		}

		this.fen = fen;
		this.lastMove = lastMove;
		this.movedAt = now;
		this.board = null;
		this.setChanged();
		return true;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.fen = input.getStringOr("fen", ChessBoard.START);
		this.lastMove = input.getIntOr("last_move", -1);
		this.movedAt = input.getLongOr("moved_at", -1L);
		this.board = null;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("format", FORMAT);
		output.putString("fen", this.fen);
		output.putInt("last_move", this.lastMove);
		output.putLong("moved_at", this.movedAt);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), com.mojang.logging.LogUtils.getLogger())) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			this.saveAdditional(output);
			return output.buildResult();
		}
	}
}
