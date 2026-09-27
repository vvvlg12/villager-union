package com.vvvlg.fairtrade.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.NodeEvaluator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The mob a path is being found for, so the path finder can treat villagers' own gates as doors. */
@Mixin(NodeEvaluator.class)
public interface NodeEvaluatorAccessor {
	@Accessor("mob")
	Mob fairtrade$getMob();
}
