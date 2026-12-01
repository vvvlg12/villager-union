package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.laws.BellLocks;
import com.vvvlg.fairtrade.laws.CrackedBell;
import com.vvvlg.fairtrade.laws.KeptBell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * A bell remembers being cracked (see {@link CrackedBell}): saved with it, and sent to the clients when the chunk
 * loads and when it changes. 1.21.1's block entities save to a tag rather than to a value output.
 */
@Mixin(BellBlockEntity.class)
public abstract class BellCrackMixin extends BlockEntity implements CrackedBell, KeptBell {
	@Unique
	private boolean fairtrade$cracked;
	@Unique
	private String fairtrade$keepers = "";

	@Override
	public String fairtrade$keepers() {
		return this.fairtrade$keepers;
	}

	private BellCrackMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@Override
	public boolean fairtrade$cracked() {
		return this.fairtrade$cracked;
	}

	@Override
	public void fairtrade$setCracked(boolean cracked) {
		this.fairtrade$cracked = cracked;
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.fairtrade$cracked = tag.getBoolean(CrackedBell.KEY);
		this.fairtrade$keepers = tag.getString(BellLocks.KEY);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (this.fairtrade$cracked) {
			tag.putBoolean(CrackedBell.KEY, true);
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		if (this.fairtrade$cracked) {
			tag.putBoolean(CrackedBell.KEY, true);
		}

		// Always there, empty for a free bell: a client hears of a bell given up too.
		if (this.level instanceof ServerLevel server) {
			tag.putString(BellLocks.KEY, BellLocks.lock(server, this.worldPosition));
		}

		return tag;
	}
}
