package dev.starfall.client.gui.games;

import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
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

/** Stylish Minecraft-themed hub with smooth hover animations for all 6 mini-games. */
public class GamesScreen extends StarfallWindow {
	private record Game(
		String id,
		String name,
		String desc,
		String tag,
		int accentTop,
		int accentBot,
		ItemStack icon,
		Function<Screen, Screen> open,
		boolean lowerBetter
	) {}

	private final List<Game> games = List.of(
		new Game("mines", L.t("Сапёр"), L.t("Открой поле, обходя TNT"), "TNT", 0xFF5A9C42, 0xFF2B3A26, new ItemStack(Items.TNT), MinesGame::new, true),
		new Game("flight", L.t("Полёт пера"), L.t("Лети между колоннами"), "SKY", 0xFF5FA5FF, 0xFF284870, new ItemStack(Items.FEATHER), FlightGame::new, false),
		new Game("merge", L.t("Слияние руд"), L.t("Соединяй руды до звезды"), "2048", 0xFF4BE0D0, 0xFF1F424A, new ItemStack(Items.DIAMOND), MergeGame::new, false),
		new Game("blockfall", L.t("Блокопад"), L.t("Собирай ряды из блоков"), "BLOCKS", 0xFF9E6BFF, 0xFF2F234A, new ItemStack(Items.LIME_CONCRETE), BlockfallGame::new, false),
		new Game("snake", L.t("Змейка"), L.t("Собирай яблоки и расти"), "CLASSIC", 0xFF66C94F, 0xFF223F22, new ItemStack(Items.GOLDEN_APPLE), SnakeGame::new, false),
		new Game("battleship", L.t("Морской бой"), L.t("С ботом или с другом"), "ONLINE", 0xFF3E8DE0, 0xFF183459, new ItemStack(Items.OAK_BOAT), p -> new BattleshipScreen(p, null), false),
		new Game("chess", L.t("Шахматы"), L.t("С ботом или с другом"), "CHESS", 0xFFE6B84C, 0xFF3B2B14, new ItemStack(Items.GOLDEN_HELMET), ChessGame::new, false)
	);
	private final float[] hover = new float[7];
	private final FrameTimer anim = new FrameTimer();
	private float t;

	public GamesScreen(@Nullable Screen parent) {
		super(parent, "Мини-игры");
	}

	@Override
	protected int prefWidth() {
		return 540;
	}

	@Override
	protected int prefHeight() {
		return 316;
	}

	private int tileW() {
		return (contentW() - 24) / 4;
	}

	private int tileH() {
		return (contentH() - 10) / 2;
	}

	private int tileX(int i) {
		if (i < 4) return contentX() + i * (tileW() + 8);
		int row2Count = games.size() - 4;
		int row2W = row2Count * tileW() + (row2Count - 1) * 8;
		return contentX() + (contentW() - row2W) / 2 + (i - 4) * (tileW() + 8);
	}

	private int tileY(int i) {
		return contentY() + (i / 4) * (tileH() + 10);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		anim.tick();
		t += anim.delta();
		for (int i = 0; i < games.size(); i++) {
			Game g = games.get(i);
			float in = Render.easeOut((t - i * 0.045f) * 4.5f) * a;
			if (in <= 0.01f) continue;
			int w = tileW(), h = tileH();
			int x = tileX(i);
			int y = tileY(i) + Math.round((1f - in) * 10f);
			boolean hv = Render.inside(mx, my, x, y, w, h);
			hover[i] = anim.approach(hover[i], hv ? 1f : 0f, 14f);
			int lift = Math.round(hover[i] * 2.5f);
			int ry = y - lift;

			if (Theme.glow && hover[i] > 0.01f) {
				Render.glow(ctx, x, ry, w, h, g.accentTop(), hover[i] * 0.55f * in);
			}

			// Base glass card + subtle Minecraft-biome top header gradient
			Render.roundT(ctx, x, ry, w, h, Render.mulAlpha(Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, hover[i]), in));
			ctx.fillGradient(x + 2, ry + 2, x + w - 2, ry + 54,
				Render.mulAlpha(Render.withAlpha(g.accentTop(), 72 + Math.round(hover[i] * 40)), in),
				Render.mulAlpha(Render.withAlpha(g.accentBot(), 22), in));

			// Subtle pixelated grass/stone stripe divider
			int divY = ry + 54;
			ctx.fill(x + 4, divY, x + w - 4, divY + 1, Render.mulAlpha(Render.withAlpha(g.accentTop(), 95), in));

			// Crisp Minecraft-style slot pedestal behind icon
			int slotS = 36;
			int slotX = x + (w - slotS) / 2;
			int slotY = ry + 11;
			GameScreen.mcSlot(ctx, slotX, slotY, slotS, slotS, in * 0.85f);

			// Tag badge in corner
			int tagW = textRenderer.getWidth(g.tag()) + 6;
			Render.round(ctx, x + w - tagW - 5, ry + 5, tagW, 11, Render.mulAlpha(0x75000000, in), 3);
			ctx.drawText(textRenderer, g.tag(), x + w - tagW - 2, ry + 7, Render.mulAlpha(g.accentTop(), in), false);

			// Floating smooth icon with gentle bob & hover zoom
			if (in > 0.3f) {
				float bob = (float) Math.sin(t * 2.4f + i * 1.1f) * (1.2f + hover[i] * 1.4f);
				float iconSize = 24f + hover[i] * 4.5f;
				float tilt = (float) Math.sin(t * 3.1f + i) * 0.07f * hover[i];
				GameScreen.iconCentered(ctx, g.icon(), x + w / 2f, slotY + slotS / 2f + bob, iconSize, tilt);
			}

			// Outline with hover accent
			Render.roundOutline(ctx, x, ry, w, h,
				Render.mulAlpha(Render.lerpColor(Theme.LINE, g.accentTop(), 0.25f + hover[i] * 0.75f), in * (0.65f + hover[i] * 0.35f)),
				Theme.radius);

			// Title, description & record pill
			ctx.drawCenteredTextWithShadow(textRenderer, g.name(), x + w / 2, ry + 61, Render.mulAlpha(Theme.TEXT, in));
			String desc = textRenderer.trimToWidth(g.desc(), w - 10);
			ctx.drawCenteredTextWithShadow(textRenderer, desc, x + w / 2, ry + 74, Render.mulAlpha(Theme.SUBTEXT, in));

			int best = GameScreen.best(g.id());
			String b = best == 0
				? L.t("Играть")
				: ((g.id().equals("battleship") || g.id().equals("chess")) ? L.t("Побед: ") + best : L.t("Рекорд: ") + best + (g.lowerBetter() ? L.t(" с") : ""));
			int pillW = Math.min(w - 16, textRenderer.getWidth(b) + 14);
			int pillX = x + (w - pillW) / 2;
			int pillY = ry + h - 20;
			Render.round(ctx, pillX, pillY, pillW, 14, Render.mulAlpha(Render.withAlpha(g.accentTop(), best > 0 ? 52 : 34), in), 4);
			ctx.drawCenteredTextWithShadow(textRenderer, b, x + w / 2, pillY + 3, Render.mulAlpha(best > 0 ? g.accentTop() : Theme.TEXT, in));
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
