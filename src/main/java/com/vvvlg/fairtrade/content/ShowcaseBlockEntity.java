package com.vvvlg.fairtrade.content;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;

/**
 * What a showcase shows: copies of the first goods its shopkeeper sells, for the clients to draw. Not a container and
 * not saved with the world (the server works them out again): nothing can be taken out or dropped.
 */
public class ShowcaseBlockEntity extends BlockEntity {
	public static final int SLOTS = 3;
	private final NonNullList<ItemStack> shown = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
	/** The goods are out: the shopkeeper laid them out at the start of its working day. */
	boolean open;
	/** Whether open was set since the showcase was placed or loaded (then at once, without an errand). */
	boolean settled;
	/** The game time the shopkeeper was sent to lay out or pack the goods, -1 if it wasn't. */
	long errandSince = -1;

	public ShowcaseBlockEntity(BlockPos pos, BlockState state) {
		super(FairTradeContent.showcaseEntity(), pos, state);
	}

	public NonNullList<ItemStack> shown() {
		return this.shown;
	}

	/** Puts these goods on show; whether anything changed. */
	boolean show(List<ItemStack> goods) {
		boolean changed = false;
		for (int i = 0; i < SLOTS; i++) {
			ItemStack next = i < goods.size() ? goods.get(i) : ItemStack.EMPTY;
			if (!ItemStack.matches(this.shown.get(i), next)) {
				this.shown.set(i, next.copy());
				changed = true;
			}
		}

		return changed;
	}

	/** Only the update a client gets brings goods in; a world saved without them works them out again. */
	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.shown.clear();
		ContainerHelper.loadAllItems(input, this.shown);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this.problemPath(), com.mojang.logging.LogUtils.getLogger())) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			ContainerHelper.saveAllItems(output, this.shown, true);
			return output.buildResult();
		}
	}
}
