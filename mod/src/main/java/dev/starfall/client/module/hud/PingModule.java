package dev.starfall.client.module.hud;

import dev.starfall.client.util.L;
import dev.starfall.client.module.TextHudModule;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;

public class PingModule extends TextHudModule {
	public PingModule() {
		super("ping", "Пинг", "Задержка до сервера", true, 0.005f, 0.09f, 58);
	}

	@Override
	protected String text(boolean editor) {
		ClientPlayNetworkHandler handler = mc().getNetworkHandler();
		if (handler == null || mc().player == null) return L.t("42 мс");
		PlayerListEntry entry = handler.getPlayerListEntry(mc().player.getUuid());
		return (entry == null ? 0 : entry.getLatency()) + L.t(" мс");
	}
}
