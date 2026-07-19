package ing.meowdd.ahsniper.integration;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import ing.meowdd.ahsniper.ui.AhSniperConfigScreen;

public final class AhSniperModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return AhSniperConfigScreen::new;
	}
}
