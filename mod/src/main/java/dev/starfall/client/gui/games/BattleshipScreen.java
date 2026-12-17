package dev.starfall.client.gui.games;

import dev.starfall.client.social.BattleBot;
import dev.starfall.client.social.BattleGame;
import dev.starfall.client.social.BattleNet;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Smooth 60-FPS Minecraft Sea Battle (compatible with BattleBot & BattleNet friends multiplayer):
 * Animated shimmering ocean blocks, oak-plank fleet hulls, expanding splash/explosion rings,
 * crisp targeting reticle with coordinate badge & celebratory victory particles.
 */
public class BattleshipScreen extends GameScreen {
	private static final ItemStack SHIP = new ItemStack(Items.OAK_PLANKS);
	private static final ItemStack HIT = new ItemStack(Items.FIRE_CHARGE);
	private static final ItemStack SUNK = new ItemStack(Items.TNT);
	private static final ItemStack MISS = new ItemStack(Items.SNOWBALL);

	private BattleGame game;
	private final boolean network;
	private boolean recorded;
	private final boolean[][] prevMineShot = new boolean[BattleGame.N][BattleGame.N];
	private final int[][] prevEnemy = new int[BattleGame.N][BattleGame.N];
	private final float[][] cellPulse = new float[2][BattleGame.N * BattleGame.N];
	private float aimX = -1f, aimY = -1f, aimAlpha;
	private long last = System.nanoTime();

	public BattleshipScreen(@Nullable Screen parent, @Nullable BattleGame game) {
		super(parent, "battleship", "Морской бой");
		this.network = game != null;
		this.game = game != null ? game : new BattleGame(new BattleBot(), true);
		syncSnapshot();
	}

	private void syncSnapshot() {
		for (int x = 0; x < BattleGame.N; x++) {
			for (int y = 0; y < BattleGame.N; y++) {
				prevMineShot[x][y] = game.mine.shot[x][y];
				prevEnemy[x][y] = game.enemy[x][y];
			}
		}
	}

	@Override
	protected int prefWidth() {
		return 476;
	}

	private int cell() {
		return Math.max(11, Math.min(16, Math.min((contentW() - 44) / 22, (contentH() - 78) / 10)));
	}

	private int leftX() {
		return contentX() + (contentW() - cell() * 22) / 2 + 8;
	}

	private int rightX() {
		return leftX() + cell() * 12;
	}

	private int boardY() {
		return contentY() + 42;
	}

	@Override
	public void close() {
		if (network && !game.over) BattleNet.quit();
		super.close();
	}

	private void detectNewEvents(int lx, int rx, int by, int c) {
		for (int x = 0; x < BattleGame.N; x++) {
			for (int y = 0; y < BattleGame.N; y++) {
				// Incoming shots on our fleet
				if (game.mine.shot[x][y] && !prevMineShot[x][y]) {
					prevMineShot[x][y] = true;
					cellPulse[0][x + y * BattleGame.N] = 1f;
					float cx = lx + (x + 0.5f) * c, cy = by + (y + 0.5f) * c;
					if (game.mine.ship[x][y] != 0) {
						spawnParticles(cx, cy, 0xFFFF6A3D, 14, 70f, 100f);
						spawnParticles(cx, cy, 0xFFFFD84D, 8, 50f, 60f);
						shake(3.4f);
						sfxBoom();
					} else {
						spawnParticles(cx, cy, 0xFFB8E6FF, 8, 42f, 70f);
						sfxSplash();
					}
				}
				// Our shots on enemy fleet
				int ek = game.enemy[x][y];
				if (ek != prevEnemy[x][y]) {
					int old = prevEnemy[x][y];
					prevEnemy[x][y] = ek;
					cellPulse[1][x + y * BattleGame.N] = 1f;
					float cx = rx + (x + 0.5f) * c, cy = by + (y + 0.5f) * c;
					if (ek == 1) {
						spawnParticles(cx, cy, 0xFFC2EDFF, 9, 44f, 65f);
						sfxSplash();
					} else if (ek == 2) {
						spawnParticles(cx, cy, 0xFFFF7240, 14, 72f, 95f);
						spawnPopup(cx, cy - 5, L.t("ПОПАЛ!"), 0xFFFFC14D);
						shake(2.6f);
						sfxBoom();
					} else if (ek == 3 && old != 3) {
						spawnParticles(cx, cy, 0xFFFF4D4D, 18, 92f, 110f);
						spawnParticles(cx, cy, 0xFFFFE066, 10, 65f, 80f);
						spawnPopup(cx, cy - 6, L.t("ПОТОПЛЕН!"), 0xFFFF6E6E);
						shake(4.5f);
						sfxBoom();
					}
				}
			}
		}
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - last) / 1e9f);
		last = now;
		tickEffects(dt);

		if (network && BattleNet.current() != null) game = BattleNet.current();
		int c = cell();
		int lx = leftX() + shakeX(), rx = rightX() + shakeX(), by = boardY() + shakeY();
		int boardPx = c * BattleGame.N;
		detectNewEvents(lx, rx, by, c);

		String opp = game.opponent.name();
		String letters = L.t("АБВГДЕЖЗИК");

		// Top controls & win counter
		if (!game.started && !network) button(ctx, L.t("Перемешать флот"), contentX(), contentY(), 112, mx, my, a);
		if (!network || game.over) button(ctx, L.t("Новая игра"), contentX() + contentW() - 92, contentY(), 92, mx, my, a);
		ctx.drawCenteredTextWithShadow(textRenderer, L.t("Побед: ") + best(), contentX() + contentW() / 2, contentY() + 4, Render.mulAlpha(Theme.accent, a));

		// Fleet titles with live turn highlight
		ctx.drawText(textRenderer, L.t("Ваш флот"), lx, contentY() + 21, Render.mulAlpha(!game.myTurn && !game.over ? Theme.accent : Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Флот: ") + opp, rx, contentY() + 21, Render.mulAlpha(game.myTurn && !game.over ? Theme.accent : Theme.SUBTEXT, a), false);

		int hoverGx = -1, hoverGy = -1;
		for (int side = 0; side < 2; side++) {
			int ox = side == 0 ? lx : rx;
			mcFrame(ctx, ox, by, boardPx, boardPx, a);

			// Coordinate labels
			for (int i = 0; i < BattleGame.N; i++) {
				ctx.drawCenteredTextWithShadow(textRenderer, String.valueOf(letters.charAt(i)), ox + i * c + c / 2, by - 10, Render.mulAlpha(Theme.MUTED, a));
				String num = String.valueOf(i + 1);
				ctx.drawText(textRenderer, num, ox - 5 - textRenderer.getWidth(num), by + i * c + (c - 8) / 2, Render.mulAlpha(Theme.MUTED, a), false);
			}

			for (int x = 0; x < BattleGame.N; x++) {
				for (int y = 0; y < BattleGame.N; y++) {
					int px = ox + x * c, py = by + y * c;
					float wave = (float) Math.sin(vfxTime * 2.4f + x * 0.65f + y * 0.48f) * 0.14f;
					int water = Render.lerpColor(0xFF1D4F91, 0xFF3378C8, 0.5f + wave);
					ctx.fill(px, py, px + c, py + c, Render.mulAlpha(water, a));
					// Crisp water grid shimmer
					ctx.fill(px, py, px + c, py + 1, Render.mulAlpha(0x28A8DCFF, a));
					ctx.fill(px, py, px + 1, py + c, Render.mulAlpha(0x1EA8DCFF, a));

					int idx = x + y * BattleGame.N;
					if (cellPulse[side][idx] > 0f) {
						cellPulse[side][idx] = Math.max(0f, cellPulse[side][idx] - dt * 2.2f);
						float p = cellPulse[side][idx];
						ctx.fill(px, py, px + c, py + c, Render.mulAlpha(0x88FFFFFF, a * p));
					}

					if (a < 0.45f) continue;
					if (side == 0) {
						boolean shipHere = game.mine.ship[x][y] != 0, shot = game.mine.shot[x][y];
						if (shipHere) {
							mcTile(ctx, px + 1, py + 1, c - 2, c - 2, shot ? 0xFF9C352E : 0xFF9E7748, a);
							iconCentered(ctx, shot ? HIT : SHIP, px + c * 0.5f, py + c * 0.5f, c - 2f, 0f);
						} else if (shot) {
							iconCentered(ctx, MISS, px + c * 0.5f, py + c * 0.5f, c * 0.58f, 0f);
						}
					} else {
						int k = game.enemy[x][y];
						if (k == 1) {
							iconCentered(ctx, MISS, px + c * 0.5f, py + c * 0.5f, c * 0.58f, 0f);
						} else if (k == 2) {
							mcTile(ctx, px + 1, py + 1, c - 2, c - 2, 0xFFB8452C, a);
							iconCentered(ctx, HIT, px + c * 0.5f, py + c * 0.5f, c - 2f, 0f);
						} else if (k == 3) {
							mcTile(ctx, px + 1, py + 1, c - 2, c - 2, 0xFF6B1E24, a);
							iconCentered(ctx, SUNK, px + c * 0.5f, py + c * 0.5f, c - 2f, 0f);
						} else if (game.myTurn && !game.over && Render.inside(mx, my, px, py, c, c)) {
							hoverGx = x;
							hoverGy = y;
						}
					}
				}
			}
		}

		// Smoothly gliding tactical reticle over enemy sea
		float smooth = 1f - (float) Math.exp(-22f * dt);
		if (hoverGx >= 0) {
			float tx = rx + hoverGx * c, ty = by + hoverGy * c;
			if (aimAlpha < 0.05f) {
				aimX = tx;
				aimY = ty;
			} else {
				aimX += (tx - aimX) * smooth;
				aimY += (ty - aimY) * smooth;
			}
			aimAlpha += (1f - aimAlpha) * smooth;
		} else {
			aimAlpha += (0f - aimAlpha) * smooth;
		}
		if (aimAlpha > 0.03f) {
			int ax = Math.round(aimX), ay = Math.round(aimY);
			int ac = Render.mulAlpha(Theme.accent, a * aimAlpha);
			ctx.fill(ax, ay, ax + c, ay + c, Render.mulAlpha(0x38FFFFFF, a * aimAlpha));
			Render.outline(ctx, ax, ay, c, c, ac);
			if (hoverGx >= 0) {
				String coord = String.valueOf(letters.charAt(hoverGx)) + (hoverGy + 1);
				ctx.drawText(textRenderer, coord, rx + boardPx - textRenderer.getWidth(coord), contentY() + 21, ac, false);
			}
		}

		// Status pill below boards
		int sy = by + boardPx + 9;
		int sc = game.over ? (game.won ? 0xFF5BE37D : 0xFFFF5B6E) : game.myTurn ? Theme.accent : Theme.SUBTEXT;
		int sw = Math.min(contentW() - 20, Math.max(180, textRenderer.getWidth(game.status) + 28));
		int sx = contentX() + (contentW() - sw) / 2;
		Render.round(ctx, sx, sy - 3, sw, 16, Render.mulAlpha(0x880E141F, a), 5);
		Render.roundOutline(ctx, sx, sy - 3, sw, 16, Render.mulAlpha(sc, a * 0.55f), 5);
		ctx.drawCenteredTextWithShadow(textRenderer, game.status, contentX() + contentW() / 2, sy + 1, Render.mulAlpha(sc, a));

		if (game.over && !recorded) {
			recorded = true;
			if (game.won) {
				submit(best() + 1, false);
				sfxWin();
				spawnParticles(rx + boardPx * 0.5f, by + boardPx * 0.5f, 0xFF5CFF9A, 24, 100f, 110f);
				spawnParticles(rx + boardPx * 0.5f, by + boardPx * 0.5f, 0xFFFFDF59, 18, 90f, 100f);
			}
		}

		renderEffects(ctx, a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		if (!game.started && !network && Render.inside(mx, my, contentX(), contentY(), 112, 16)) {
			click();
			game.reshuffle();
			syncSnapshot();
			return true;
		}
		if ((!network || game.over) && Render.inside(mx, my, contentX() + contentW() - 92, contentY(), 92, 16)) {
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
