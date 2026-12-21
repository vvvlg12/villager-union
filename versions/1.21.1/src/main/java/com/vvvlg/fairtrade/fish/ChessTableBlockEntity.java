package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.ChessBoard;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a chess table shows (1.21.1: saved as a compound tag, without value input and output). See the shared class.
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
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.fen = tag.contains("fen") ? tag.getString("fen") : ChessBoard.START;
		this.lastMove = tag.contains("last_move") ? tag.getInt("last_move") : -1;
		this.movedAt = tag.contains("moved_at") ? tag.getLong("moved_at") : -1L;
		this.board = null;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putInt("format", FORMAT);
		tag.putString("fen", this.fen);
		tag.putInt("last_move", this.lastMove);
		tag.putLong("moved_at", this.movedAt);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		this.saveAdditional(tag, registries);
		return tag;
	}
}
