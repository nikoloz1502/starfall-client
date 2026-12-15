package dev.starfall.core.module;

import com.google.gson.JsonObject;
import dev.starfall.core.gfx.G;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ColorSetting;
import dev.starfall.core.setting.SliderSetting;
import dev.starfall.core.util.Render;
import dev.starfall.core.util.Smooth;
import dev.starfall.core.util.Theme;

/** A module that draws a movable, scalable element on the HUD. */
public abstract class HudModule extends Module {
	public final SliderSetting scale = add(new SliderSetting("scale", "Размер", 0.5, 2.0, 0.05, 1.0, "x"));
	public final BoolSetting background = add(new BoolSetting("background", "Фон", true));
	public final SliderSetting bgOpacity = add(new SliderSetting("bg_opacity", "Прозрачность фона", 0, 100, 5, 45, "%"))
		.visibleWhen(new dev.starfall.core.setting.Setting.Visible() {
			public boolean get() {
				return background.on();
			}
		});
	public final BoolSetting shadow = add(new BoolSetting("shadow", "Тень текста", true));
	public final ColorSetting color = add(new ColorSetting("color", "Цвет текста", 0xFFFFFFFF));
	public final BoolSetting chroma = add(new BoolSetting("chroma", "Радужный текст", false));

	public float x, y;
	private final float defaultX, defaultY;

	protected HudModule(String id, String name, String description, Category category, boolean enabled, float defaultX, float defaultY) {
		super(id, name, description, category, enabled);
		this.x = this.defaultX = defaultX;
		this.y = this.defaultY = defaultY;
	}

	protected HudModule(String id, String name, String description, boolean enabled, float defaultX, float defaultY) {
		this(id, name, description, Category.HUD, enabled, defaultX, defaultY);
	}

	protected static int width(String s) {
		return G.width(s);
	}

	public abstract int getWidth(boolean editor);

	public abstract int getHeight(boolean editor);

	public boolean shouldRender() {
		return true;
	}

	public abstract void draw(G ctx, boolean editor);

	public int screenX(int screenWidth, boolean editor) {
		float w = getWidth(editor) * scale.getFloat();
		return Math.round(Math.max(0, Math.min(screenWidth - w, x * screenWidth)));
	}

	public int screenY(int screenHeight, boolean editor) {
		float h = getHeight(editor) * scale.getFloat();
		return Math.round(Math.max(0, Math.min(screenHeight - h, y * screenHeight)));
	}

	public void renderAt(G ctx, boolean editor) {
		int sw = ctx.width(), sh = ctx.height();
		int px = screenX(sw, editor), py = screenY(sh, editor);
		float s = scale.getFloat();
		ctx.push();
		ctx.translate(px, py);
		ctx.scale(s, s);
		draw(ctx, editor);
		ctx.pop();
	}

	public void resetPosition() {
		x = defaultX;
		y = defaultY;
	}

	protected static boolean themed() {
		return ModuleManager.INTERFACE.hudTheme.on();
	}

	protected int textColor(float offset) {
		if (chroma.on()) return Render.chroma(offset);
		if (themed() && color.argb() == 0xFFFFFFFF) return Theme.TEXT;
		return color.argb();
	}

	protected int bgColor() {
		int alpha = (int) Math.round(bgOpacity.get() * 2.55);
		if (themed()) {
			if (Theme.glass) return Render.withAlpha(0xFFFFFF, alpha / 3);
			return Render.withAlpha(Theme.CARD, Math.min(255, alpha + 40));
		}
		return Render.withAlpha(0x000000, alpha);
	}

	protected void drawBackground(G ctx, int w, int h) {
		if (!background.on()) return;
		if (themed() && Theme.glass && Theme.smooth) {
			Smooth.liquidGlass(ctx, 0, 0, w, h, Math.min(5, h / 2f), Math.min(1f, bgOpacity.getFloat() / 40f), Theme.accent);
			return;
		}
		if (themed()) Render.round(ctx, 0, 0, w, h, bgColor(), Theme.radius);
		else Render.round(ctx, 0, 0, w, h, bgColor());
	}

	protected void text(G ctx, String s, int x, int y, int color) {
		ctx.text(s, x, y, color, shadow.on());
	}

	@Override
	public JsonObject toJson() {
		JsonObject o = super.toJson();
		o.addProperty("x", x);
		o.addProperty("y", y);
		return o;
	}

	@Override
	public void fromJson(JsonObject o) {
		super.fromJson(o);
		if (o.has("x")) x = Math.max(0, Math.min(1, o.get("x").getAsFloat()));
		if (o.has("y")) y = Math.max(0, Math.min(1, o.get("y").getAsFloat()));
	}

	@Override
	public void resetToDefaults() {
		super.resetToDefaults();
		resetPosition();
	}
}
