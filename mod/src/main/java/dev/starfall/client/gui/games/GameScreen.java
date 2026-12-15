package dev.starfall.client.gui.games;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Base for the mini-games: Starfall window, best scores, Minecraft item icons as tiles. */
public abstract class GameScreen extends StarfallWindow {
	private static final Map<String, Integer> BEST = new HashMap<>();
	private final String id;

	protected GameScreen(@Nullable Screen parent, String id, String title) {
		super(parent, title);
		this.id = id;
	}

	@Override
	protected int prefWidth() {
		return 440;
	}

	@Override
	protected int prefHeight() {
		return 300;
	}

	public static int best(String id) {
		return BEST.getOrDefault(id, 0);
	}

	protected int best() {
		return best(id);
	}

	/** Records a score; higher is better unless lowerIsBetter. */
	protected void submit(int score, boolean lowerIsBetter) {
		Integer b = BEST.get(id);
		if (b == null || (lowerIsBetter ? score < b : score > b)) BEST.put(id, score);
		dev.starfall.client.Config.save();
	}

	/** Draws an item icon scaled to size×size pixels. */
	protected static void icon(DrawContext ctx, ItemStack stack, int x, int y, int size) {
		if (size == 16) {
			ctx.drawItem(stack, x, y);
			return;
		}
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(size / 16f, size / 16f);
		ctx.drawItem(stack, 0, 0);
		m.popMatrix();
	}

	protected void stat(DrawContext ctx, String label, String value, int x, int y, float a) {
		ctx.drawText(textRenderer, label, x, y, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, value, x, y + 10, Render.mulAlpha(Theme.TEXT, a), false);
	}

	protected void overlay(DrawContext ctx, int x, int y, int w, int h, String title, String sub, float a) {
		Render.round(ctx, x, y, w, h, Render.mulAlpha(0xB0000000, a), 3);
		ctx.drawCenteredTextWithShadow(textRenderer, title, x + w / 2, y + h / 2 - 12, Render.mulAlpha(Theme.accent, a));
		ctx.drawCenteredTextWithShadow(textRenderer, sub, x + w / 2, y + h / 2 + 2, Render.mulAlpha(Theme.SUBTEXT, a));
	}

	protected boolean button(DrawContext ctx, String label, int x, int y, int w, int mx, int my, float a) {
		return Panels.labeledButton(ctx, textRenderer, label, x, y, w, 16, mx, my, a);
	}

	public static JsonObject scoresJson() {
		JsonObject o = new JsonObject();
		BEST.forEach(o::addProperty);
		return o;
	}

	public static void loadScores(JsonElement e) {
		BEST.clear();
		if (e == null || !e.isJsonObject()) return;
		for (var entry : e.getAsJsonObject().entrySet()) BEST.put(entry.getKey(), entry.getValue().getAsInt());
	}
}
