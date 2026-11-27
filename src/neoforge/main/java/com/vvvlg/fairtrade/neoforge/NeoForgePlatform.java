package com.vvvlg.fairtrade.neoforge;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;

import java.nio.file.Path;
import java.util.function.Supplier;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import org.jspecify.annotations.Nullable;

/** The mod's needs met by NeoForge. */
public final class NeoForgePlatform implements Platform {
	/** Registered on the mod bus by {@link FairTradeNeoForge}, after {@code FairTrade.init} has filled it. */
	static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, FairTrade.MOD_ID);

	@Override
	public String name() {
		return "NeoForge";
	}

	@Override
	public Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	@Override
	public boolean isModLoaded(String modId) {
		return ModList.get().isLoaded(modId);
	}

	@Override
	public boolean mobMayGrief(ServerLevel level, Entity entity) {
		return EventHooks.canEntityGrief(level, entity);
	}

	@Override
	public <T> Attachment<T> attachment(Identifier id, @Nullable Codec<T> codec) {
		Supplier<AttachmentType<T>> type = ATTACHMENTS.register(id.getPath(), () -> {
			// The mod never asks for a default: absent data reads as null (getExistingDataOrNull).
			AttachmentType.Builder<T> builder = AttachmentType.builder(() -> {
				throw new IllegalStateException(id + " has no default value");
			});
			if (codec != null) {
				builder.serialize(codec.fieldOf("value"));
			}

			return builder.build();
		});
		return new NeoForgeAttachment<>(type);
	}

	@Override
	public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		// Another mod's machine (a deployer, a turtle) acting as a player has no channel: on 1.21.1 asking throws.
		return !(player instanceof FakePlayer) && player.connection.hasChannel(type);
	}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {
		if (!(player instanceof FakePlayer)) {
			PacketDistributor.sendToPlayer(player, payload);
		}
	}

	/** Entities, block entities and levels are attachment holders on NeoForge. */
	private record NeoForgeAttachment<T>(Supplier<AttachmentType<T>> type) implements Attachment<T> {
		@Override
		public @Nullable T get(Object holder) {
			return ((IAttachmentHolder) holder).getExistingDataOrNull(this.type.get());
		}

		@Override
		public void set(Object holder, @Nullable T value) {
			if (value == null) {
				((IAttachmentHolder) holder).removeData(this.type.get());
			} else {
				((IAttachmentHolder) holder).setData(this.type.get(), value);
			}
		}

		@Override
		public boolean has(Object holder) {
			return ((IAttachmentHolder) holder).hasData(this.type.get());
		}
	}
}
