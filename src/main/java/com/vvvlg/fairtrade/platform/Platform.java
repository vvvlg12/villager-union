package com.vvvlg.fairtrade.platform;

import com.mojang.serialization.Codec;

import java.nio.file.Path;
import java.util.ServiceLoader;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.gamerules.GameRules;

import org.jspecify.annotations.Nullable;

/**
 * What the mod needs from the mod loader. The Fabric and the NeoForge part of the mod each provide one (found with
 * {@link ServiceLoader}, see META-INF/services), so the rest of the code never touches a loader's API.
 */
public interface Platform {
	Platform INSTANCE = load(Platform.class);

	static <T> T load(Class<T> type) {
		return ServiceLoader.load(type, type.getClassLoader()).findFirst()
			.orElseThrow(() -> new IllegalStateException("No " + type.getSimpleName() + " for this mod loader"));
	}

	/** "Fabric" or "NeoForge", for logs. */
	String name();

	Path configDir();

	boolean isModLoaded(String modId);

	/**
	 * Whether this mob may break blocks here: the mobGriefing game rule, and on NeoForge whatever other mods say through
	 * its grief event (claims, protections).
	 */
	default boolean mobMayGrief(ServerLevel level, Entity entity) {
		return level.getGameRules().get(GameRules.MOB_GRIEFING);
	}

	/**
	 * Data the mod keeps on entities, block entities or levels. NeoForge takes these only while the game starts: each
	 * class holding one is loaded from {@code FairTrade.init}.
	 *
	 * @param codec  how the data is saved, or null for data that lives only in memory
	 */
	<T> Attachment<T> attachment(Identifier id, @Nullable Codec<T> codec);

	/** The player's client has the mod and takes payloads of this type. */
	boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type);

	void send(ServerPlayer player, CustomPacketPayload payload);
}
