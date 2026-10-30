package com.vvvlg.fairtrade.fabric;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;

import java.nio.file.Path;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import org.jspecify.annotations.Nullable;

/** The mod's needs met by Fabric Loader and Fabric API. */
public final class FabricPlatform implements Platform {
	@Override
	public String name() {
		return "Fabric";
	}

	@Override
	public Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	@Override
	public boolean isModLoaded(String modId) {
		return FabricLoader.getInstance().isModLoaded(modId);
	}

	@Override
	public <T> Attachment<T> attachment(Identifier id, @Nullable Codec<T> codec) {
		AttachmentType<T> type = codec != null ? AttachmentRegistry.create(id, builder -> builder.persistent(codec)) : AttachmentRegistry.create(id);
		return new FabricAttachment<>(type);
	}

	@Override
	public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		// Another mod's machine (a deployer, a turtle) acting as a player has no client to send to.
		return !(player instanceof FakePlayer) && ServerPlayNetworking.canSend(player, type);
	}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {
		if (!(player instanceof FakePlayer)) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** Fabric API adds {@link AttachmentTarget} to entities, block entities and levels. */
	private record FabricAttachment<T>(AttachmentType<T> type) implements Attachment<T> {
		@Override
		public @Nullable T get(Object holder) {
			return ((AttachmentTarget) holder).getAttached(this.type);
		}

		@Override
		public void set(Object holder, @Nullable T value) {
			((AttachmentTarget) holder).setAttached(this.type, value);
		}

		@Override
		public boolean has(Object holder) {
			return ((AttachmentTarget) holder).hasAttached(this.type);
		}
	}
}
