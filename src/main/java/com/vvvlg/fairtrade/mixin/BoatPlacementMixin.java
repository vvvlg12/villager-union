package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.vvvlg.fairtrade.union.Union;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A boat put down remembers who did it, in case a child of a village is found shut in it (see {@link Union#blame}). */
@Mixin(BoatItem.class)
public abstract class BoatPlacementMixin {
	@WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean fairtrade$rememberPlacer(Level level, Entity boat, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
		Union.placedVehicle(boat, player);
		return original.call(level, boat);
	}
}
