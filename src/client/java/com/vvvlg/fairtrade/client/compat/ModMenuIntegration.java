package com.vvvlg.fairtrade.client.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.vvvlg.fairtrade.client.config.ConfigScreen;

/** Mod Menu's "Configure" button opens the settings screen. Loaded by Mod Menu only when it is installed. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return ConfigScreen::new;
	}
}
