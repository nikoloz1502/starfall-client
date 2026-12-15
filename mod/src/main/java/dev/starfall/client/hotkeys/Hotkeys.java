package dev.starfall.client.hotkeys;

import dev.starfall.client.util.L;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.gui.games.GamesScreen;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.replay.Replay;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** User-defined hotkeys: a key that sends a chat message/command, toggles a module or opens a Starfall screen. */
public final class Hotkeys {
	public static final String[] ACTIONS = {"Сообщение / команда", "Вкл/выкл модуль", "Меню Starfall", "Мини-игры", "Сохранить повтор", "Смена вида (F5)", "Пиксели / плавно"};

	public static final class Hotkey {
		public int key = -1;
		public int action;
		public String value = "";
		transient boolean wasDown;

		public String describe() {
			return switch (action) {
				case 0 -> value.isEmpty() ? L.t("(пусто)") : value;
				case 1 -> {
					Module m = moduleById(value);
					yield m == null ? L.t("(выберите модуль)") : m.label();
				}
				default -> L.t(ACTIONS[action]);
			};
		}
	}

	private static final List<Hotkey> LIST = new ArrayList<>();

	private Hotkeys() {
	}

	public static List<Hotkey> all() {
		return LIST;
	}

	public static Hotkey add() {
		Hotkey h = new Hotkey();
		LIST.add(h);
		return h;
	}

	public static Module moduleById(String id) {
		for (Module m : ModuleManager.all()) if (m.id.equals(id)) return m;
		return null;
	}

	public static String keyName(int key) {
		return key < 0 ? "—" : InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
	}

	public static void tick(MinecraftClient mc) {
		boolean canFire = mc.currentScreen == null && mc.player != null;
		for (Hotkey h : LIST) {
			if (h.key < 0) continue;
			boolean down = InputUtil.isKeyPressed(mc.getWindow(), h.key);
			if (down && !h.wasDown && canFire) run(mc, h);
			h.wasDown = down;
		}
	}

	private static void run(MinecraftClient mc, Hotkey h) {
		switch (h.action) {
			case 0 -> {
				String v = h.value.trim();
				if (v.isEmpty() || mc.getNetworkHandler() == null) return;
				if (v.startsWith("/")) mc.getNetworkHandler().sendChatCommand(v.substring(1));
				else mc.getNetworkHandler().sendChatMessage(v);
			}
			case 1 -> {
				Module m = moduleById(h.value);
				if (m != null && m.isToggleable()) {
					m.toggle();
					mc.inGameHud.setOverlayMessage(Text.literal("✦ " + m.label() + ": " + (m.isEnabled() ? L.t("§aвключён") : L.t("§cвыключен"))), false);
				}
			}
			case 2 -> mc.setScreen(new StarfallScreen(null));
			case 3 -> mc.setScreen(new GamesScreen(null));
			case 4 -> Replay.saveClip(mc);
			case 5 -> mc.options.setPerspective(mc.options.getPerspective().next());
			case 6 -> {
				var s = ModuleManager.INTERFACE.smoothShapes;
				s.set(!s.on());
				dev.starfall.client.util.Theme.update();
				mc.inGameHud.setOverlayMessage(Text.literal(L.t("✦ Оформление: ") + (s.on() ? L.t("плавное") : L.t("пиксельное"))), false);
				dev.starfall.client.Config.save();
			}
			default -> {
			}
		}
	}

	public static JsonArray toJson() {
		JsonArray arr = new JsonArray();
		for (Hotkey h : LIST) {
			JsonObject o = new JsonObject();
			o.addProperty("key", h.key);
			o.addProperty("action", h.action);
			o.addProperty("value", h.value);
			arr.add(o);
		}
		return arr;
	}

	public static void fromJson(JsonElement e) {
		LIST.clear();
		if (e == null || !e.isJsonArray()) return;
		for (JsonElement el : e.getAsJsonArray()) {
			JsonObject o = el.getAsJsonObject();
			Hotkey h = new Hotkey();
			h.key = o.has("key") ? o.get("key").getAsInt() : -1;
			h.action = o.has("action") ? Math.max(0, Math.min(ACTIONS.length - 1, o.get("action").getAsInt())) : 0;
			h.value = o.has("value") ? o.get("value").getAsString() : "";
			LIST.add(h);
		}
	}
}
