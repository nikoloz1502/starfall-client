package dev.starfall.client.module.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.gui.SkinsScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.skins.TotemSkin;
import dev.starfall.client.skins.WeaponSkins.Kind;
import net.minecraft.client.MinecraftClient;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/** Skins for weapons, tools, armor, wings and the totem (see dev.starfall.client.skins.WeaponSkins). */
public class SkinsModule extends Module {
	/** "kind:material" -> skin id; "kind:*" applies to every material; "" means no skin. */
	private final Map<String, String> choices = new LinkedHashMap<>();

	private final ActionSetting pick = add(new ActionSetting("pick", "Выбрать скины", "Открыть", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new SkinsScreen(mc.currentScreen));
	}));
	private final ActionSetting paintShield = add(new ActionSetting("paint_shield", "Нарисовать свой щит (пиксели)", "Редактор щита", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new dev.starfall.client.gui.ShieldPainterScreen(mc.currentScreen));
	}));
	private final BoolSetting hit = add(new BoolSetting("hit", "Эффекты при ударе", true));
	private final BoolSetting aura = add(new BoolSetting("aura", "Аура брони", true));
	private final BoolSetting trail = add(new BoolSetting("trail", "След от крыльев", true));
	public final BoolSetting tintEnabled = add(new BoolSetting("tint_enabled", "Свой оттенок скинов", false));
	public final ColorSetting tintColor = add(new ColorSetting("tint_color", "Цвет оттенка скинов", 0xFF7AA8FF))
		.visibleWhen(() -> tintEnabled.on());
	public final SliderSetting tintStrength = add(new SliderSetting("tint_strength", "Сила оттенка скинов", 10, 100, 5, 65, "%"))
		.visibleWhen(() -> tintEnabled.on());
	public final BoolSetting shareSkins = add(new BoolSetting("share_skins", "Показывать мои скины друзьям", true));
	public final BoolSetting showOthers = add(new BoolSetting("show_others", "Видеть скины друзей", true));
	private final ChoicesSetting store = add(new ChoicesSetting());

	public SkinsModule() {
		super("skins", "Скины оружия и брони", "Свой вид для оружия, инструментов, брони, крыльев и тотема — синхронизируется с друзьями!", Category.VISUAL, true);
	}

	public int applyTint(int argb) {
		if (!isEnabled() || !tintEnabled.on()) return argb;
		float k = tintStrength.getFloat() / 100f;
		int tc = tintColor.argb();
		int a = argb >>> 24;
		int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
		int tr = tc >> 16 & 255, tg = tc >> 8 & 255, tb = tc & 255;
		int nr = Math.min(255, Math.round(r * (1f - k + k * (tr / 255f) * 1.15f)));
		int ng = Math.min(255, Math.round(g * (1f - k + k * (tg / 255f) * 1.15f)));
		int nb = Math.min(255, Math.round(b * (1f - k + k * (tb / 255f) * 1.15f)));
		return (a << 24) | (nr << 16) | (ng << 8) | nb;
	}

	public float[] tintRgbMul() {
		float k = tintStrength.getFloat() / 100f;
		int tc = tintColor.argb();
		float tr = (tc >> 16 & 255) / 255f;
		float tg = (tc >> 8 & 255) / 255f;
		float tb = (tc & 255) / 255f;
		return new float[]{
			Math.min(1f, 1f - k + k * tr),
			Math.min(1f, 1f - k + k * tg),
			Math.min(1f, 1f - k + k * tb)
		};
	}

	public boolean hitEffects() {
		return isEnabled() && hit.on();
	}

	public boolean armorAura() {
		return isEnabled() && aura.on();
	}

	public boolean wingTrail() {
		return isEnabled() && trail.on();
	}

	/** Skin for a kind and material: the material's own choice, else the "all materials" choice. */
	@Nullable
	public String choice(Kind kind, String material) {
		String own = choices.get(kind.id + ":" + material);
		return own != null ? own : choices.get(kind.id + ":*");
	}

	/** The choice stored exactly for this material ("*" = all), without falling back. */
	@Nullable
	public String exact(Kind kind, String material) {
		return choices.get(kind.id + ":" + material);
	}

	/** Sets a skin ("" = none). material "*" sets it for all materials and clears the separate ones. */
	public void choose(Kind kind, String material, String skin) {
		if (material.equals("*")) choices.keySet().removeIf(k -> k.startsWith(kind.id + ":"));
		choices.put(kind.id + ":" + material, skin);
		if (kind == Kind.TOTEM) TotemSkin.refresh();
		if (kind == Kind.SHIELD) dev.starfall.client.skins.CustomShieldSkin.refresh();
		dev.starfall.client.social.Presence.notifyEmoteChanged();
	}

	/** Compact MQTT representation of all equipped weapon/armor/elytra skins: "kind:mat=skin;..." */
	public String encodeLocal() {
		if (!isEnabled() || !shareSkins.on() || choices.isEmpty()) return "";
		StringBuilder sb = new StringBuilder();
		for (var e : choices.entrySet()) {
			String v = e.getValue();
			if (v == null || v.isEmpty()) continue;
			if (sb.length() > 0) sb.append(';');
			sb.append(e.getKey()).append('=').append(v);
			if (sb.length() > 500) break;
		}
		return sb.toString();
	}

	private final class ChoicesSetting extends Setting<Integer> {
		ChoicesSetting() {
			super("choices", "Скины", 0);
			visibleWhen(() -> false);
		}

		@Override
		public JsonElement toJson() {
			JsonObject o = new JsonObject();
			choices.forEach(o::addProperty);
			return o;
		}

		@Override
		public void fromJson(JsonElement element) {
			choices.clear();
			if (element == null || !element.isJsonObject()) return;
			for (var e : element.getAsJsonObject().entrySet())
				if (e.getValue().isJsonPrimitive()) choices.put(e.getKey(), e.getValue().getAsString());
		}
	}
}
