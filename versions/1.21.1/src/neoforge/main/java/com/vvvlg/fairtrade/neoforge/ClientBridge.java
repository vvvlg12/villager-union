package com.vvvlg.fairtrade.neoforge;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Where the client side hands its payload receivers over. 26.x registers the client handlers in a client-only event;
 * NeoForge for 1.21.1 takes the handler together with the payload type, in the event both sides get, so what the
 * handler runs is looked up here, filled by the client class (a dedicated server never fills it, nor calls it).
 */
public final class ClientBridge {
	private static final Map<CustomPacketPayload.Type<?>, Consumer<Object>> HANDLERS = new HashMap<>();

	private ClientBridge() {
	}

	/** The client class: what to do with a payload of this type. */
	@SuppressWarnings("unchecked")
	public static <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		HANDLERS.put(type, (Consumer<Object>) (Consumer<?>) handler);
	}

	/** A payload for the client arrived (on the client thread). */
	public static void handle(CustomPacketPayload.Type<?> type, Object payload) {
		Consumer<Object> handler = HANDLERS.get(type);
		if (handler != null) {
			handler.accept(payload);
		}
	}
}
