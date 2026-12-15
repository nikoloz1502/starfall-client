package dev.starfall.client.gui.games;

import dev.starfall.client.util.L;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/** Hub with the mini-games. */
public class GamesScreen extends StarfallWindow {
	private record Game(String id, String name, String desc, ItemStack icon, Function<Screen, Screen> open, boolean lowerBetter) {
	}

	private final List<Game> games = List.of(
		new Game("mines", L.t("Сапёр"), L.t("Открой поле, обходя TNT"), new ItemStack(Items.TNT), MinesGame::new, true),
		new Game("flight", L.t("Полёт пера"), L.t("Лети между колоннами"), new ItemStack(Items.FEATHER), FlightGame::new, false),
		new Game("merge", L.t("Слияние руд"), L.t("Соединяй руды до звезды"), new ItemStack(Items.DIAMOND), MergeGame::new, false),
		new Game("blockfall", L.t("Блокопад"), L.t("Собирай ряды из бетона"), new ItemStack(Items.LIME_CONCRETE), BlockfallGame::new, false),
		new Game("snake", L.t("Змейка"), L.t("Собирай яблоки, расти"), new ItemStack(Items.APPLE), SnakeGame::new, false),
		new Game("battleship", L.t("Морской бой"), L.t("С ботом или с другом"), new ItemStack(Items.OAK_BOAT), p -> new BattleshipScreen(p, null), false)
	);
	private final float[] hover = new float[6];
	private final FrameTimer anim = new FrameTimer();
	private float t;

	public GamesScreen(@Nullable Screen parent) {
		super(parent, "Мини-игры");
	}

	private int tileW() {
		return (contentW() - 16) / 3;
	}

	private int tileH() {
		return (contentH() - 8) / 2;
	}

	private int tileX(int i) {
		return contentX() + (i % 3) * (tileW() + 8);
	}

	private int tileY(int i) {
		return contentY() + (i / 3) * (tileH() + 8);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		anim.tick();
		t += anim.delta();
		for (int i = 0; i < games.size(); i++) {
			Game g = games.get(i);
			float in = Render.easeOut((t - i * 0.05f) * 4f) * a;
			int x = tileX(i), y = tileY(i) + Math.round((1 - in) * 8), w = tileW(), h = tileH();
			boolean hv = Render.inside(mx, my, x, y, w, h);
			hover[i] = anim.approach(hover[i], hv ? 1f : 0f, 12f);
			if (Theme.glow && hover[i] > 0.01f) Render.glow(ctx, x, y, w, h, Theme.accent, hover[i] * 0.6f * in);
			Render.roundT(ctx, x, y, w, h, Render.mulAlpha(Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, hover[i]), in));
			var m = ctx.getMatrices();
			m.pushMatrix();
			float s = 2f + hover[i] * 0.25f;
			m.translate(x + w / 2f - 8 * s, y + 14 - hover[i] * 2);
			m.scale(s, s);
			if (in > 0.3f) ctx.drawItem(g.icon(), 0, 0);
			m.popMatrix();
			ctx.drawCenteredTextWithShadow(textRenderer, g.name(), x + w / 2, y + h - 40, Render.mulAlpha(Theme.TEXT, in));
			ctx.drawCenteredTextWithShadow(textRenderer, g.desc(), x + w / 2, y + h - 28, Render.mulAlpha(Theme.SUBTEXT, in));
			int best = GameScreen.best(g.id());
			String b = best == 0 ? L.t("Рекорда нет") : L.t("Рекорд: ") + best + (g.lowerBetter() ? L.t(" с") : "");
			ctx.drawCenteredTextWithShadow(textRenderer, b, x + w / 2, y + h - 14, Render.mulAlpha(Theme.accent, in));
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		for (int i = 0; i < games.size(); i++) {
			if (Render.inside(click.x(), click.y(), tileX(i), tileY(i), tileW(), tileH())) {
				click();
				client.setScreen(games.get(i).open().apply(this));
				return true;
			}
		}
		return false;
	}
}
