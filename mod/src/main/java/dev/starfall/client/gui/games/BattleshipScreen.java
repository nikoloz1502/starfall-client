package dev.starfall.client.gui.games;

import dev.starfall.client.util.L;
import dev.starfall.client.social.BattleBot;
import dev.starfall.client.social.BattleGame;
import dev.starfall.client.social.BattleNet;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;

/** Sea battle against the bot, or against a friend (when started from the friends list). */
public class BattleshipScreen extends GameScreen {
	private static final ItemStack SHIP = new ItemStack(Items.OAK_PLANKS);
	private static final ItemStack HIT = new ItemStack(Items.FIRE_CHARGE);
	private static final ItemStack SUNK = new ItemStack(Items.TNT);
	private static final ItemStack MISS = new ItemStack(Items.SNOWBALL);

	private BattleGame game;
	private final boolean network;
	private boolean recorded;

	public BattleshipScreen(@Nullable Screen parent, @Nullable BattleGame game) {
		super(parent, "battleship", "Морской бой");
		this.network = game != null;
		this.game = game != null ? game : new BattleGame(new BattleBot(), true);
	}

	@Override
	protected int prefWidth() {
		return 460;
	}

	private int cell() {
		return Math.max(10, Math.min(15, Math.min((contentW() - 40) / 22, (contentH() - 72) / 10)));
	}

	private int leftX() {
		return contentX() + (contentW() - cell() * 22) / 2 + 8;
	}

	private int rightX() {
		return leftX() + cell() * 12;
	}

	private int boardY() {
		return contentY() + 40;
	}

	@Override
	public void close() {
		if (network && !game.over) BattleNet.quit();
		super.close();
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		if (network && BattleNet.current() != null) game = BattleNet.current();
		int c = cell(), lx = leftX(), rx = rightX(), by = boardY();
		String opp = game.opponent.name();
		ctx.drawText(textRenderer, L.t("Ваш флот"), lx, contentY() + 19, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Флот: ") + opp, rx, contentY() + 19, Render.mulAlpha(Theme.SUBTEXT, a), false);
		long t = System.currentTimeMillis();
		for (int side = 0; side < 2; side++) {
			int ox = side == 0 ? lx : rx;
			for (int i = 0; i < BattleGame.N; i++) {
				ctx.drawCenteredTextWithShadow(textRenderer, String.valueOf(L.t("АБВГДЕЖЗИК").charAt(i)), ox + i * c + c / 2, by - 8, Render.mulAlpha(Theme.MUTED, a));
				ctx.drawText(textRenderer, String.valueOf(i + 1), ox - 4 - textRenderer.getWidth(String.valueOf(i + 1)), by + i * c + (c - 8) / 2, Render.mulAlpha(Theme.MUTED, a), false);
			}
			for (int x = 0; x < BattleGame.N; x++)
				for (int y = 0; y < BattleGame.N; y++) {
					int px = ox + x * c, py = by + y * c;
					float wave = (float) Math.sin(t / 600.0 + x * 0.7 + y * 0.5) * 0.08f;
					ctx.fill(px, py, px + c, py + c, Render.mulAlpha(Render.lerpColor(0xFF2B5FA8, 0xFF3A78C9, 0.5f + wave), a));
					ctx.fill(px, py, px + c, py + 1, Render.mulAlpha(0x30FFFFFF, a));
					if (a < 0.5f) continue;
					if (side == 0) {
						boolean shipHere = game.mine.ship[x][y] != 0, shot = game.mine.shot[x][y];
						if (shipHere) icon(ctx, shot ? HIT : SHIP, px, py, c);
						else if (shot) icon(ctx, MISS, px + 2, py + 2, c - 4);
					} else {
						int k = game.enemy[x][y];
						if (k == 1) icon(ctx, MISS, px + 2, py + 2, c - 4);
						else if (k == 2) icon(ctx, HIT, px, py, c);
						else if (k == 3) icon(ctx, SUNK, px, py, c);
						else if (game.myTurn && !game.over && Render.inside(mx, my, px, py, c, c)) ctx.fill(px, py, px + c, py + c, 0x60FFFFFF);
					}
				}
		}
		int sy = by + c * 10 + 5;
		int sc = game.over ? (game.won ? 0xFF5BE37D : 0xFFFF5B6E) : game.myTurn ? Theme.accent : Theme.SUBTEXT;
		ctx.drawCenteredTextWithShadow(textRenderer, game.status, contentX() + contentW() / 2, sy, Render.mulAlpha(sc, a));
		if (!game.started && !network) button(ctx, L.t("Перемешать флот"), contentX(), contentY(), 110, mx, my, a);
		if (!network || game.over) button(ctx, L.t("Новая игра"), contentX() + contentW() - 90, contentY(), 90, mx, my, a);
		if (game.over && !recorded) {
			recorded = true;
			if (game.won) submit(best() + 1, false);
		}
		ctx.drawCenteredTextWithShadow(textRenderer, L.t("Побед: ") + best(), contentX() + contentW() / 2, contentY() + 4, Render.mulAlpha(Theme.MUTED, a));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		if (!game.started && !network && Render.inside(mx, my, contentX(), contentY(), 110, 16)) {
			click();
			game.reshuffle();
			return true;
		}
		if ((!network || game.over) && Render.inside(mx, my, contentX() + contentW() - 90, contentY(), 90, 16)) {
			click();
			if (network) BattleNet.quit();
			client.setScreen(new BattleshipScreen(parent, null));
			return true;
		}
		int c = cell();
		int x = (int) Math.floor((mx - rightX()) / c), y = (int) Math.floor((my - boardY()) / c);
		if (x >= 0 && y >= 0 && x < BattleGame.N && y < BattleGame.N) {
			if (network && BattleNet.waitingForJoin) return true;
			if (game.fire(x, y)) click();
			return true;
		}
		return false;
	}
}
