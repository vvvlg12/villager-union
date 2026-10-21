package com.vvvlg.fairtrade.client.blueprint;

import com.vvvlg.fairtrade.blueprint.BlueprintShape;

import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The blueprint ghost on 1.21.1: not drawn in the world yet (the shared one renders through 26.x's
 * SubmitNodeCollector), so no ghost is ever shown and the ledger's "show in the world" answers with a line in the
 * chat. The ledger's calls are here so it compiles from the shared code; while {@link #of} and {@link #current} find
 * nothing, the ledger never reaches the instance methods.
 */
public final class BlueprintGhost {
	private BlueprintGhost() {
	}

	public static void show(ResourceLocation id, Component name, BlueprintShape shape) {
		Minecraft.getInstance().gui.getChat()
			.addMessage(Component.literal("The blueprint in the world is not available in the 1.21.1 build yet."));
	}

	public static BlueprintGhost current() {
		return null;
	}

	public static Optional<BlueprintGhost> of(ResourceLocation id) {
		return Optional.empty();
	}

	public static void hide() {
	}

	public boolean following() {
		return false;
	}

	public void move() {
	}

	public int done() {
		return 0;
	}

	public int total() {
		return 0;
	}

	public int wrong() {
		return 0;
	}

	public int layer() {
		return 0;
	}

	public void setLayer(int layer) {
	}

	public void nextLayers() {
	}

	public Component layersText() {
		return Component.empty();
	}

	public void buildNow() {
	}
}
