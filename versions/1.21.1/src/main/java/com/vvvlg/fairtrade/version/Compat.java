package com.vvvlg.fairtrade.version;

import io.netty.buffer.ByteBuf;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Rotation;

/**
 * Calls of the shared sources that are spelled differently in 1.21.1. The build for 1.21.1 sends them here
 * (versions/1.21.1/port.java.replace); 26.x calls the game directly.
 */
public final class Compat {
	/**
	 * The placard's pictures as 1.21.1's custom model data, a number (26.x selects the model by the picture's name): the
	 * overrides of versions/1.21.1/.../models/item/placard.json, in this order, from 1. Anything else gets the fist, as
	 * 26.x's fallback. 1.21.1's models can't draw a player's head: the culprit's face is drawn by the 1.21.1
	 * CrossedArmsItemLayerMixin.
	 */
	private static final java.util.List<String> PLACARD_PICTURES = java.util.List.of("prisoners", "overwork", "killing", "emerald", "children", "flag",
		"culprit", "fist", "fish");

	public static int placardModel(String picture) {
		int index = PLACARD_PICTURES.indexOf(picture);
		return (index >= 0 ? index : PLACARD_PICTURES.indexOf("fist")) + 1;
	}

	/** 1.21.1 has no codec for a Rotation. */
	public static final StreamCodec<ByteBuf, Rotation> ROTATION_CODEC = ByteBufCodecs.idMapper(index -> Rotation.values()[index], Rotation::ordinal);
	/** Nor for a Vec3i. */
	public static final StreamCodec<ByteBuf, Vec3i> VEC3I_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, Vec3i::getX, ByteBufCodecs.VAR_INT, Vec3i::getY, ByteBufCodecs.VAR_INT, Vec3i::getZ, Vec3i::new);

	private Compat() {
	}

	/** The profession of a villager as a holder: 26.x's VillagerData holds one, 1.21.1's holds the profession itself. */
	public static Holder<VillagerProfession> profession(Villager villager) {
		return BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(villager.getVillagerData().getProfession());
	}

	public static VillagerData withProfession(VillagerData data, ResourceKey<VillagerProfession> key) {
		return data.setProfession(BuiltInRegistries.VILLAGER_PROFESSION.get(key));
	}

	public static VillagerData withProfession(VillagerData data, Holder<VillagerProfession> profession) {
		return data.setProfession(profession.value());
	}

	public static VillagerData withType(VillagerData data, ResourceKey<VillagerType> key) {
		return data.setType(BuiltInRegistries.VILLAGER_TYPE.get(key));
	}

	/** A line above the hotbar. */
	public static void overlay(Player player, Component message) {
		player.displayClientMessage(message, true);
	}

	/** What the villager schedule asks for at the level time (26.x reads it from the environment attributes). */
	public static net.minecraft.world.entity.schedule.Activity villagerActivity(net.minecraft.server.level.ServerLevel level) {
		return net.minecraft.world.entity.schedule.Schedule.VILLAGER_DEFAULT.getActivityAt((int) (level.getDayTime() % 24000L));
	}

	/** The name of a profession, e.g. "Librarian". */
	public static Component professionName(VillagerProfession profession) {
		return Component.translatable("entity.minecraft.villager." + profession.name());
	}

	/** Who may use the operator commands (permission level 2). */
	public static Predicate<CommandSourceStack> gamemaster() {
		return source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS);
	}
}
