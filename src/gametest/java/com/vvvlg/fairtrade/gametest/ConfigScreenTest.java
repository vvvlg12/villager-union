package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.config.ConfigValues;
import com.vvvlg.fairtrade.laws.SchedulePermission;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * The settings screen (what Mod Menu's Configure button opens): every setting is there, a switch, a choice and
 * a number are changed, Done puts them in force and writes them to config/fairtrade.json; a bad number keeps the
 * screen open and changes nothing. /fairtrade config typed in chat opens it too.
 */
public class ConfigScreenTest implements FabricClientGameTest {
	@Override
	@SuppressWarnings("unchecked")
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig original = ConfigManager.copy();
		try {
			context.runOnClient(mc -> mc.gui.setScreen(new ConfigScreen(null)));
			context.waitTicks(5);
			context.takeScreenshot("fairtrade_config_screen");
			for (String key : new String[] {"enabled", "pricing.multipliers.confined", "laws.death_enabled", "laws.schedule_without_owner",
				"contract.signing_bonus", "effects.sign_click", "laws.explosion_proof_owned_bells"}) {
				require(context.computeOnClient(mc -> ((ConfigScreen) mc.gui.screen()).widget(key) != null), "the settings screen has no " + key);
			}

			// The search finds settings by a few letters, a whole section by its title, and nothing for nonsense.
			int all = context.computeOnClient(mc -> ((ConfigScreen) mc.gui.screen()).shownSettings());
			context.runOnClient(mc -> ((ConfigScreen) mc.gui.screen()).search("wrk rt"));
			int found = context.computeOnClient(mc -> ((ConfigScreen) mc.gui.screen()).shownSettings());
			require(found >= 1 && found < all, "\"wrk rt\" shows " + found + " of " + all + " settings");
			context.takeScreenshot("fairtrade_config_search");
			context.runOnClient(mc -> ((ConfigScreen) mc.gui.screen()).search("qqqzzz"));
			require(context.computeOnClient(mc -> ((ConfigScreen) mc.gui.screen()).shownSettings()) == 0, "nonsense finds settings");
			context.runOnClient(mc -> ((ConfigScreen) mc.gui.screen()).search(""));
			require(context.computeOnClient(mc -> ((ConfigScreen) mc.gui.screen()).shownSettings()) == all, "an empty search hides settings");

			// A number that isn't one: Done keeps the screen open and changes nothing.
			context.runOnClient(mc -> {
				ConfigScreen screen = (ConfigScreen) mc.gui.screen();
				((EditBox) widget(screen, "laws.sick_leave_hours")).setValue("twelve");
				screen.pressDone();
			});
			context.waitTicks(2);
			require(context.computeOnClient(mc -> mc.gui.screen() instanceof ConfigScreen), "Done closed the screen with a bad number");
			require(ConfigManager.get().laws.sickLeaveHours == original.laws.sickLeaveHours, "a bad number changed the setting");

			context.runOnClient(mc -> {
				ConfigScreen screen = (ConfigScreen) mc.gui.screen();
				((CycleButton<Boolean>) widget(screen, "effects.sign_click")).setValue(false);
				((CycleButton<Object>) widget(screen, "laws.schedule_without_owner")).setValue(SchedulePermission.OPERATORS);
				((EditBox) widget(screen, "laws.sick_leave_hours")).setValue("12,5");
				((EditBox) widget(screen, "contract.signing_bonus")).setValue("2, 3, 4, 5, 6");
				screen.pressDone();
			});
			context.waitTicks(2);
			require(context.computeOnClient(mc -> !(mc.gui.screen() instanceof ConfigScreen)), "Done did not close the screen");
			FairTradeConfig applied = ConfigManager.get();
			require(!applied.effects.signClick, "the switch was not applied");
			require(applied.laws.scheduleWithoutOwner == SchedulePermission.OPERATORS, "the choice was not applied");
			require(applied.laws.sickLeaveHours == 12.5, "the number was not applied: " + applied.laws.sickLeaveHours);
			require(applied.contract.bonusFor(1) == 2 && applied.contract.bonusFor(5) == 6, "the list was not applied: " + applied.contract.signingBonus);
			String file = Files.readString(ConfigManager.path(), StandardCharsets.UTF_8);
			require(file.contains("\"sign_click\": false") && file.contains("\"schedule_without_owner\": \"OPERATORS\""), "the file was not written:\n" + file);

			// Price changes read as percent, a preset fills them in, Reset all brings the defaults back.
			context.runOnClient(mc -> mc.gui.setScreen(new ConfigScreen(null)));
			context.waitTicks(2);
			require(context.computeOnClient(mc -> ((EditBox) widget((ConfigScreen) mc.gui.screen(), "pricing.multipliers.away")).getValue()).equals("+25%"),
				"the away markup is not shown as +25%");
			require(context.computeOnClient(mc -> ((EditBox) widget((ConfigScreen) mc.gui.screen(), "laws.death_chance")).getValue()).equals("25%"),
				"the death chance is not shown as 25%");
			context.runOnClient(mc -> {
				ConfigScreen screen = (ConfigScreen) mc.gui.screen();
				((EditBox) widget(screen, "laws.sick_leave_hours")).setValue("30");
				screen.pressPreset(ConfigValues.Preset.STRICT);
			});
			context.waitTicks(2);
			require(context.computeOnClient(mc -> ((EditBox) widget((ConfigScreen) mc.gui.screen(), "pricing.multipliers.confined")).getValue()).equals("+200%"),
				"the strict preset did not fill in its markups");
			require(context.computeOnClient(mc -> ((EditBox) widget((ConfigScreen) mc.gui.screen(), "laws.sick_leave_hours")).getValue()).equals("30"),
				"a preset threw away what was typed elsewhere");
			context.takeScreenshot("fairtrade_config_strict");
			context.runOnClient(mc -> {
				ConfigScreen screen = (ConfigScreen) mc.gui.screen();
				((EditBox) widget(screen, "pricing.multipliers.away")).setValue("+40%");
				screen.pressDone();
			});
			context.waitTicks(2);
			require(ConfigManager.get().pricing.multipliers.confined == 3.0 && Math.abs(ConfigManager.get().pricing.multipliers.away - 1.4) < 1.0E-9,
				"the preset and the typed percent were not saved");
			require(ConfigManager.get().laws.sickLeaveHours == 30.0, "the typed hours were lost");

			// Reset all asks for a second click, then everything is back to the defaults.
			context.runOnClient(mc -> mc.gui.setScreen(new ConfigScreen(null)));
			context.waitTicks(2);
			context.runOnClient(mc -> ((ConfigScreen) mc.gui.screen()).pressReset());
			require(context.computeOnClient(mc -> ((EditBox) widget((ConfigScreen) mc.gui.screen(), "pricing.multipliers.confined")).getValue()).equals("+200%"),
				"one click on Reset all already reset");
			context.runOnClient(mc -> {
				ConfigScreen screen = (ConfigScreen) mc.gui.screen();
				screen.pressReset();
				screen.pressDone();
			});
			context.waitTicks(2);
			FairTradeConfig defaults = new FairTradeConfig();
			require(ConfigManager.get().pricing.multipliers.confined == defaults.pricing.multipliers.confined
				&& ConfigManager.get().laws.sickLeaveHours == defaults.laws.sickLeaveHours && ConfigManager.get().effects.signClick,
				"Reset all did not bring the defaults back");

			// Without Mod Menu: /fairtrade config typed in chat opens the same screen, in one's own world without the server note.
			try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
				context.waitTicks(20);
				typeCommand(context, "/fairtrade config");
				require(context.computeOnClient(mc -> mc.gui.screen() instanceof ConfigScreen screen && !screen.onRemoteServer()),
					"/fairtrade config did not open the settings screen");
				context.runOnClient(mc -> mc.gui.setScreen(null));
				context.waitTicks(2);
			}
		} catch (IOException e) {
			throw new AssertionError(e);
		} finally {
			ConfigManager.apply(original);
		}
	}

	/** Types a command into the chat and presses Enter, the way a player does; the chat closes on its own. */
	static void typeCommand(ClientGameTestContext context, String command) {
		context.runOnClient(mc -> mc.gui.setScreen(new ChatScreen(command, false)));
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(10);
	}

	private static AbstractWidget widget(ConfigScreen screen, String key) {
		AbstractWidget widget = screen.widget(key);
		require(widget != null, "no widget for " + key);
		return widget;
	}
}
