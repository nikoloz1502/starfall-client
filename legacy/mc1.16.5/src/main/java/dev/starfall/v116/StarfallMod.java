package dev.starfall.v116;

import dev.starfall.core.Sf;
import net.fabricmc.api.ClientModInitializer;

public class StarfallMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Sf.init(new Platform116());
	}
}
