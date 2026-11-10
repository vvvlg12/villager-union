package com.vvvlg.fairtrade.client.compat;

import com.vvvlg.fairtrade.compat.JadeBellData;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.trust.VillageTrust;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Jade tooltip lines for a village's bell, from what {@link JadeBellData} sent. Nothing without the server part. */
public final class JadeBellTooltip implements IBlockComponentProvider {
	public static final JadeBellTooltip INSTANCE = new JadeBellTooltip();
	/** How many marks the bar to the next step is drawn with. */
	private static final int BAR = 10;

	private JadeBellTooltip() {
	}

	@Override
	public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
		CompoundTag data = accessor.getServerData();
		String key = data.getStringOr(VillageTrust.STEP, "");
		if (key.isEmpty()) {
			return;
		}

		// What the village thinks of the player who looks; the server sends the number in creative mode only.
		TrustMath.Step step = TrustMath.Step.byKey(key);
		Component name = Component.translatable("fairtrade.trust.step." + step.key());
		int trust = data.getIntOr(VillageTrust.TRUST, Integer.MIN_VALUE);
		tooltip.add((trust == Integer.MIN_VALUE ? Component.translatable("fairtrade.jade.trust", name) : Component.translatable("fairtrade.jade.trust.points", name, trust))
			.withStyle(step == TrustMath.Step.OUTCAST ? ChatFormatting.RED : ChatFormatting.AQUA));
		if (step != TrustMath.Step.KEEPER) {
			int filled = Math.clamp(Math.round(data.getIntOr(VillageTrust.PROGRESS, 0) * BAR / 100.0F), 0, BAR);
			tooltip.add(Component.translatable("fairtrade.jade.trust.next", Component.translatable("fairtrade.trust.step." + step.next().key()),
				Component.literal("|".repeat(filled)).withStyle(ChatFormatting.GREEN).append(Component.literal("|".repeat(BAR - filled)).withStyle(ChatFormatting.DARK_GRAY)))
				.withStyle(ChatFormatting.GRAY));
		}
	}

	@Override
	public Identifier getUid() {
		return JadeBellData.UID;
	}
}
