package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.vvvlg.fairtrade.union.Union;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.context.UseOnContext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A minecart put down remembers who did it, in case a child of a village is found shut in it (see {@link Union#blame}). */
@Mixin(MinecartItem.class)
public abstract class MinecartPlacementMixin {
	@WrapOperation(method = "useOn", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean fairtrade$rememberPlacer(ServerLevel level, Entity cart, Operation<Boolean> original, @Local(argsOnly = true) UseOnContext context) {
		Union.placedVehicle(cart, context.getPlayer());
		return original.call(level, cart);
	}
}
