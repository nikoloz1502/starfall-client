package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.social.DiscordRpc;
import dev.starfall.client.util.L;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/** Shows "Starfall Client" status, current server / world & session timer in Discord Rich Presence. */
public class DiscordRpcModule extends Module {
	public final BoolSetting showServer = add(new BoolSetting("show_server", "Показывать адрес сервера в Discord", true));
	public final BoolSetting showVersion = add(new BoolSetting("show_version", "Показывать версию Starfall и MC", true));
	public final BoolSetting showTime = add(new BoolSetting("show_time", "Показывать время игры", true));
	private final ActionSetting pasteId = add(new ActionSetting("paste_id", "Свой Discord App ID (чтобы писалось «Starfall Client»)", "Вставить ID из буфера", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		String clip = mc.keyboard.getClipboard();
		if (DiscordRpc.setCustomAppId(clip)) {
			UiSounds.notification();
			SystemToast.show(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
				Text.literal("Starfall · Discord RPC"),
				Text.literal(L.t("App ID сохранён: ") + clip.trim()));
		} else {
			SystemToast.show(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
				Text.literal("Starfall · Discord RPC"),
				Text.literal(L.t("Скопируйте 17–20 цифр Application ID из Discord Developer Portal")));
		}
	}));
	private final ActionSetting openPortal = add(new ActionSetting("open_portal", "Создать свой Discord App ID (30 сек)", "Открыть Discord Portal", () -> {
		Util.getOperatingSystem().open("https://discord.com/developers/applications");
	}));
	private final ActionSetting resetId = add(new ActionSetting("reset_id", "Сбросить Discord App ID на стандартный", "Сбросить", () -> {
		DiscordRpc.setCustomAppId("");
		UiSounds.click(true);
	}));

	public DiscordRpcModule() {
		super("discord_rpc", "Discord статус (RPC)", "Показывает в Discord, что ты играешь со Starfall Client (сервер, время и версия)", Category.CLIENT, true);
	}
}
