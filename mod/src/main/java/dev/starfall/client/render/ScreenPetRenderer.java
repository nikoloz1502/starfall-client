package dev.starfall.client.render;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.ScreenPetModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Renders the animated 2D Screen Mini-Pet on the HUD and menus.
 * Features 6 cute variations (Kitten, Fox, Axolotl, Panda, Penguin, Mini Creeper) and 4 full animated states:
 * WALK, SIT, SLEEP (curled up + floating Zzz), and POPCORN (striped popcorn bucket, hand-to-mouth chewing + crumbs!).
 */
public final class ScreenPetRenderer {
	private static final int STATE_WALK = 0;
	private static final int STATE_SIT = 1;
	private static final int STATE_SLEEP = 2;
	private static final int STATE_POPCORN = 3;

	private static final Random RNG = new Random();
	private static float petX = -1f;
	private static int facing = 1; // +1 right, -1 left
	private static int autoState = STATE_WALK;
	private static float stateTimer = 5.5f;
	private static float animTime = 0f;
	private static float crumbCooldown = 0f;
	private static long lastNs = 0L;

	private static final class Crumb {
		float x, y, vx, vy, age, life;
		int color;
	}

	private static final List<Crumb> CRUMBS = new ArrayList<>();

	private ScreenPetRenderer() {
	}

	public static void render(DrawContext ctx, boolean inMenu) {
		ScreenPetModule mod = ModuleManager.SCREEN_PET;
		if (mod == null || !mod.isEnabled()) return;
		if (inMenu && !mod.showInMenus.on()) return;

		MinecraftClient mc = MinecraftClient.getInstance();
		int sw = ctx.getScaledWindowWidth();
		int sh = ctx.getScaledWindowHeight();
		if (sw < 100 || sh < 80) return;

		long now = System.nanoTime();
		float dt = lastNs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastNs) / 1e9f));
		lastNs = now;
		animTime += dt;

		float scale = mod.size.getFloat();
		float unit = 2.0f * scale;
		float margin = 28f * scale;
		if (petX < 0f || petX > sw - margin) {
			petX = sw * 0.24f;
		}

		// Determine active state (auto cycle or user locked)
		int beh = mod.behavior.get();
		int state;
		if (beh == 0) {
			stateTimer -= dt;
			if (stateTimer <= 0f) {
				int pick = RNG.nextInt(10);
				if (pick < 4) {
					autoState = STATE_WALK;
					stateTimer = 4.5f + RNG.nextFloat() * 5.0f;
					if (RNG.nextBoolean()) facing = -facing;
				} else if (pick < 6) {
					autoState = STATE_SIT;
					stateTimer = 3.5f + RNG.nextFloat() * 3.5f;
				} else if (pick < 8) {
					autoState = STATE_POPCORN;
					stateTimer = 5.0f + RNG.nextFloat() * 4.0f;
				} else {
					autoState = STATE_SLEEP;
					stateTimer = 5.5f + RNG.nextFloat() * 4.5f;
				}
			}
			state = autoState;
		} else {
			state = beh - 1; // 1->WALK, 2->SIT, 3->SLEEP, 4->POPCORN
		}

		// Update walk movement
		if (state == STATE_WALK) {
			float spd = 34f * mod.walkSpeed.getFloat() * scale;
			petX += facing * spd * dt;
			if (petX < margin) {
				petX = margin;
				facing = 1;
			} else if (petX > sw - margin) {
				petX = sw - margin;
				facing = -1;
			}
		}

		float groundY = sh - mod.bottomOffset.getFloat() - 6f;

		// Spawn popcorn crumbs while eating popcorn!
		if (state == STATE_POPCORN) {
			crumbCooldown -= dt;
			if (crumbCooldown <= 0f) {
				crumbCooldown = 0.24f + RNG.nextFloat() * 0.22f;
				Crumb c = new Crumb();
				c.x = petX + facing * (3.5f * unit);
				c.y = groundY - 8.5f * unit;
				c.vx = (facing * (8f + RNG.nextFloat() * 14f) + (RNG.nextFloat() - 0.5f) * 14f) * scale;
				c.vy = -(22f + RNG.nextFloat() * 18f) * scale;
				c.life = 0.65f + RNG.nextFloat() * 0.35f;
				c.color = RNG.nextBoolean() ? 0xFFFFE57F : 0xFFFFF8D6;
				CRUMBS.add(c);
				if (CRUMBS.size() > 16) CRUMBS.remove(0);
			}
		}

		// Update & draw crumbs
		Iterator<Crumb> it = CRUMBS.iterator();
		while (it.hasNext()) {
			Crumb c = it.next();
			c.age += dt;
			if (c.age >= c.life) {
				it.remove();
				continue;
			}
			c.x += c.vx * dt;
			c.y += c.vy * dt;
			c.vy += 88f * scale * dt;
			int alpha = Math.max(0, Math.min(255, Math.round((1f - c.age / c.life) * 255f)));
			int col = (alpha << 24) | (c.color & 0x00FFFFFF);
			int sz = Math.max(2, Math.round(unit * 0.85f));
			ctx.fill(Math.round(c.x), Math.round(c.y), Math.round(c.x) + sz, Math.round(c.y) + sz, col);
		}

		// Palette by pet variation
		int type = mod.petType.get();
		int primary, secondary, belly, earInner, nose, outline;
		switch (type) {
			case 1 -> { // Лисичка
				primary = 0xFFE86A24; secondary = 0xFF2B2220; belly = 0xFFFFF5EB; earInner = 0xFF3A2824; nose = 0xFF1A1412; outline = 0xFF5C260B;
			}
			case 2 -> { // Аксолотль
				primary = 0xFFFFA8C8; secondary = 0xFFFF4D88; belly = 0xFFFFDCE8; earInner = 0xFFFF3878; nose = 0xFFD94A78; outline = 0xFF8C2A4D;
			}
			case 3 -> { // Панда
				primary = 0xFFF2F5FA; secondary = 0xFF1E222B; belly = 0xFFFFFFFF; earInner = 0xFF1E222B; nose = 0xFF181B22; outline = 0xFF282E3A;
			}
			case 4 -> { // Пингвин ❄
				primary = 0xFF26334A; secondary = 0xFFE02B3D; belly = 0xFFF5FAFF; earInner = 0xFFE02B3D; nose = 0xFFFF9F2E; outline = 0xFF141B29;
			}
			case 5 -> { // Мини-Крипер
				primary = 0xFF4BB543; secondary = 0xFF2E7A2A; belly = 0xFF66CC5E; earInner = 0xFF2E7A2A; nose = 0xFF101810; outline = 0xFF1E4D1B;
			}
			default -> { // Котёнок
				primary = 0xFFF29E4C; secondary = 0xFFC86D24; belly = 0xFFFFF3E0; earInner = 0xFFFF9EB5; nose = 0xFFFF7A9A; outline = 0xFF6E3A14;
			}
		}

		// Ground shadow
		float shW = (state == STATE_SLEEP ? 11.5f : 9.5f) * unit;
		ctx.fill(Math.round(petX - shW * 0.5f), Math.round(groundY - unit * 0.6f),
			Math.round(petX + shW * 0.5f), Math.round(groundY + unit * 0.8f), 0x48000000);

		boolean blink = (animTime % 4.3f) > 4.14f;

		if (state == STATE_SLEEP) {
			drawSleepingPet(ctx, mc, petX, groundY, unit, type, primary, secondary, belly, earInner, nose, outline);
		} else if (state == STATE_WALK) {
			drawWalkingPet(ctx, petX, groundY, unit, facing, type, blink, primary, secondary, belly, earInner, nose, outline);
		} else {
			boolean eating = (state == STATE_POPCORN);
			drawSittingOrPopcornPet(ctx, petX, groundY, unit, facing, type, blink, eating, primary, secondary, belly, earInner, nose, outline);
		}
	}

	/** Helper to draw a pixel-aligned rectangle relative to (cx, groundY) flipped by facing! */
	private static void px(DrawContext ctx, float cx, float gy, float unit, int dir, float lx, float ly, float lw, float lh, int col) {
		float x0 = dir >= 0 ? (cx + lx * unit) : (cx - (lx + lw) * unit);
		float x1 = x0 + lw * unit;
		float y0 = gy - (ly + lh) * unit;
		float y1 = gy - ly * unit;
		ctx.fill(Math.round(x0), Math.round(y0), Math.round(x1), Math.round(y1), col);
	}

	private static void drawWalkingPet(DrawContext ctx, float cx, float gy, float u, int dir, int type, boolean blink,
	                                   int pri, int sec, int bel, int ear, int nose, int out) {
		float stride = (float) Math.sin(animTime * 11.0f);
		float bob = Math.abs(stride) * 0.65f;

		if (type == 5) {
			// Mini Creeper walking
			float l1 = stride * 1.1f;
			px(ctx, cx, gy, u, dir, -2.5f + l1, 0, 2.0f, 3.0f, sec);
			px(ctx, cx, gy, u, dir, 0.5f - l1, 0, 2.0f, 3.0f, pri);
			px(ctx, cx, gy, u, dir, -2.5f, 2.5f + bob, 5.0f, 5.5f, pri);
			px(ctx, cx, gy, u, dir, -1.5f, 3.5f + bob, 3.0f, 3.0f, bel);
			px(ctx, cx, gy, u, dir, -3.2f, 7.8f + bob, 6.4f, 6.0f, pri);
			// Creeper face
			px(ctx, cx, gy, u, dir, -1.8f, 11.2f + bob, 1.4f, 1.4f, 0xFF101810);
			px(ctx, cx, gy, u, dir, 1.0f, 11.2f + bob, 1.4f, 1.4f, 0xFF101810);
			px(ctx, cx, gy, u, dir, -0.4f, 9.6f + bob, 1.6f, 2.0f, 0xFF101810);
			px(ctx, cx, gy, u, dir, -1.4f, 8.6f + bob, 1.1f, 1.6f, 0xFF101810);
			px(ctx, cx, gy, u, dir, 1.1f, 8.6f + bob, 1.1f, 1.6f, 0xFF101810);
			return;
		}

		// Wagging tail behind body
		float tailWag = (float) Math.sin(animTime * 9.0f) * 1.0f;
		if (type == 0 || type == 1 || type == 2) {
			px(ctx, cx, gy, u, dir, -7.2f, 4.2f + bob + tailWag * 0.5f, 3.5f, 1.8f, pri);
			if (type == 1) px(ctx, cx, gy, u, dir, -7.8f, 4.4f + bob + tailWag * 0.5f, 1.5f, 1.5f, bel);
			if (type == 2) px(ctx, cx, gy, u, dir, -7.6f, 4.5f + bob + tailWag * 0.5f, 2.0f, 1.1f, sec);
		} else if (type == 3) {
			px(ctx, cx, gy, u, dir, -5.2f, 3.8f + bob, 1.6f, 1.6f, sec); // panda puff tail
		}

		// 4 animated legs
		float legA = stride * 1.2f;
		int legCol = (type == 1 || type == 3) ? sec : (type == 4 ? nose : pri);
		px(ctx, cx, gy, u, dir, -3.6f + legA, 0f, 1.8f, 2.6f, legCol);
		px(ctx, cx, gy, u, dir, -1.6f - legA, 0f, 1.8f, 2.4f, out);
		px(ctx, cx, gy, u, dir, 1.4f - legA, 0f, 1.8f, 2.6f, legCol);
		px(ctx, cx, gy, u, dir, 3.0f + legA, 0f, 1.8f, 2.4f, legCol);

		// Body
		if (type == 4) {
			// Upright waddling penguin!
			px(ctx, cx, gy, u, dir, -3.5f, 2.0f + bob, 7.0f, 8.2f, pri);
			px(ctx, cx, gy, u, dir, -1.5f, 2.4f + bob, 4.5f, 6.2f, bel);
			// Festive red winter scarf!
			px(ctx, cx, gy, u, dir, -3.8f, 7.2f + bob, 7.6f, 1.5f, sec);
			px(ctx, cx, gy, u, dir, -3.8f, 5.2f + bob, 1.6f, 2.2f, sec);
			// Flipper
			px(ctx, cx, gy, u, dir, -4.4f, 3.5f + bob, 1.4f, 4.0f, out);
			// Eyes + orange beak
			if (!blink) px(ctx, cx, gy, u, dir, 1.2f, 9.0f + bob, 1.3f, 1.3f, 0xFF101520);
			else px(ctx, cx, gy, u, dir, 1.0f, 9.4f + bob, 1.6f, 0.5f, 0xFF101520);
			px(ctx, cx, gy, u, dir, 3.4f, 8.0f + bob, 2.0f, 1.3f, nose);
			return;
		}

		// Quadruped body (Cat, Fox, Axolotl, Panda)
		px(ctx, cx, gy, u, dir, -4.4f, 2.2f + bob, 8.4f, 4.6f, pri);
		px(ctx, cx, gy, u, dir, -3.0f, 2.2f + bob, 5.4f, 1.6f, bel);
		if (type == 3) { // Panda black shoulder band
			px(ctx, cx, gy, u, dir, 0.5f, 2.2f + bob, 2.8f, 4.6f, sec);
		} else if (type == 0) { // Tabby stripes
			px(ctx, cx, gy, u, dir, -2.2f, 5.2f + bob, 1.2f, 1.6f, sec);
			px(ctx, cx, gy, u, dir, 0.2f, 5.2f + bob, 1.2f, 1.6f, sec);
		}

		// Head
		drawHead(ctx, cx, gy, u, dir, 1.8f, 5.0f + bob, type, blink, false, pri, sec, bel, ear, nose);
	}

	private static void drawSittingOrPopcornPet(DrawContext ctx, float cx, float gy, float u, int dir, int type, boolean blink, boolean eating,
	                                            int pri, int sec, int bel, int ear, int nose, int out) {
		float breathe = (float) Math.sin(animTime * 3.0f) * 0.25f;
		float chew = eating ? (float) Math.abs(Math.sin(animTime * 12.0f)) : 0f;

		if (type == 5) {
			// Sitting Mini Creeper
			px(ctx, cx, gy, u, dir, -3.0f, 0, 2.4f, 2.4f, sec);
			px(ctx, cx, gy, u, dir, 0.6f, 0, 2.4f, 2.4f, pri);
			px(ctx, cx, gy, u, dir, -2.6f, 2.0f, 5.2f, 5.5f + breathe, pri);
			px(ctx, cx, gy, u, dir, -3.2f, 7.3f + breathe, 6.4f, 6.0f, pri);
			px(ctx, cx, gy, u, dir, -1.8f, 10.6f + breathe, 1.4f, 1.4f, 0xFF101810);
			px(ctx, cx, gy, u, dir, 1.0f, 10.6f + breathe, 1.4f, 1.4f, 0xFF101810);
			px(ctx, cx, gy, u, dir, -0.4f, 8.8f + breathe - chew * 0.4f, 1.6f, 2.0f, 0xFF101810);
		} else {
			// Tail curling gently
			float wag = (float) Math.sin(animTime * 4.5f) * 0.8f;
			if (type == 0 || type == 1 || type == 2) {
				px(ctx, cx, gy, u, dir, -5.8f, 1.2f + wag * 0.4f, 3.0f, 1.6f, pri);
				if (type == 1) px(ctx, cx, gy, u, dir, -6.4f, 1.3f + wag * 0.4f, 1.3f, 1.4f, bel);
			}

			// Upright cozy sitting torso
			px(ctx, cx, gy, u, dir, -3.5f, 0.4f, 7.0f, 6.6f + breathe, pri);
			px(ctx, cx, gy, u, dir, -1.8f, 0.6f, 4.2f, 5.2f + breathe, bel);
			if (type == 4) {
				// Penguin scarf
				px(ctx, cx, gy, u, dir, -3.8f, 6.0f + breathe, 7.6f, 1.5f, sec);
				px(ctx, cx, gy, u, dir, -3.8f, 4.0f + breathe, 1.5f, 2.1f, sec);
			}
			// Little paws in front
			int pawCol = (type == 1 || type == 3) ? sec : (type == 4 ? nose : bel);
			px(ctx, cx, gy, u, dir, -2.5f, 0f, 2.0f, 1.4f, pawCol);
			px(ctx, cx, gy, u, dir, 1.5f, 0f, 2.0f, 1.4f, pawCol);

			// Head on top of sitting body
			drawHead(ctx, cx, gy, u, dir, -2.4f, 6.6f + breathe, type, blink, eating && chew > 0.45f, pri, sec, bel, ear, nose);
		}

		// POPCORN BUCKET & ARM ANIMATION!
		if (eating) {
			float bx = 4.2f;
			// Red & white classic cinema popcorn bucket
			px(ctx, cx, gy, u, dir, bx, 0f, 4.6f, 5.2f, 0xFFE52B3C);
			px(ctx, cx, gy, u, dir, bx + 1.0f, 0f, 1.0f, 5.2f, 0xFFFFF8F0);
			px(ctx, cx, gy, u, dir, bx + 3.0f, 0f, 1.0f, 5.2f, 0xFFFFF8F0);
			// Rim
			px(ctx, cx, gy, u, dir, bx - 0.3f, 4.8f, 5.2f, 0.8f, 0xFFFFD84D);
			// Fluffy golden-white popcorn mound overflowing on top!
			px(ctx, cx, gy, u, dir, bx + 0.2f, 5.5f, 1.6f, 1.5f, 0xFFFFE57F);
			px(ctx, cx, gy, u, dir, bx + 1.6f, 5.8f, 1.8f, 1.8f, 0xFFFFF7CC);
			px(ctx, cx, gy, u, dir, bx + 3.0f, 5.4f, 1.5f, 1.5f, 0xFFFFD95A);
			px(ctx, cx, gy, u, dir, bx + 1.0f, 6.9f, 1.5f, 1.3f, 0xFFFFFBE0);

			// Little paw reaching between bucket and mouth with a kernel!
			float reach = (float) (0.5 + 0.5 * Math.sin(animTime * 7.5f));
			float pawX = 2.0f + (1f - reach) * 3.0f;
			float pawY = 5.4f + reach * 3.2f;
			int armCol = (type == 1 || type == 3) ? sec : pri;
			px(ctx, cx, gy, u, dir, pawX, pawY, 1.7f, 1.5f, armCol);
			if (reach > 0.25f) {
				// Golden popcorn kernel held in paw!
				px(ctx, cx, gy, u, dir, pawX + 0.5f, pawY + 1.0f, 1.2f, 1.2f, 0xFFFFEA75);
			}
		}
	}

	private static void drawSleepingPet(DrawContext ctx, MinecraftClient mc, float cx, float gy, float u, int type,
	                                    int pri, int sec, int bel, int ear, int nose, int out) {
		float breathe = (float) Math.sin(animTime * 2.1f) * 0.35f;
		// Cozy curled-up sleeping ball!
		px(ctx, cx, gy, u, 1, -5.2f, 0.2f, 10.4f, 4.4f + breathe, pri);
		px(ctx, cx, gy, u, 1, -4.0f, 0.4f, 8.0f, 2.2f, bel);
		if (type == 4) {
			px(ctx, cx, gy, u, 1, -1.5f, 0.4f, 3.0f, 4.2f + breathe, sec);
		}
		// Tucked tail wrapping around front
		px(ctx, cx, gy, u, 1, -4.6f, 0.2f, 4.0f, 1.4f, type == 1 ? bel : sec);

		// Head resting snugly on paws
		px(ctx, cx, gy, u, 1, 0.8f, 1.2f + breathe * 0.5f, 5.2f, 4.2f, pri);
		// Ears
		if (type == 0 || type == 1 || type == 3) {
			int ec = type == 3 ? sec : pri;
			px(ctx, cx, gy, u, 1, 1.2f, 5.2f + breathe * 0.5f, 1.6f, 1.6f, ec);
			px(ctx, cx, gy, u, 1, 4.0f, 5.2f + breathe * 0.5f, 1.6f, 1.6f, ec);
		} else if (type == 2) {
			px(ctx, cx, gy, u, 1, 0.2f, 3.4f, 1.2f, 2.4f, sec);
			px(ctx, cx, gy, u, 1, 5.6f, 3.4f, 1.2f, 2.4f, sec);
		}
		// Closed sleeping eyes (gentle horizontal lines)
		px(ctx, cx, gy, u, 1, 2.0f, 3.1f + breathe * 0.5f, 1.3f, 0.55f, 0xFF151822);
		px(ctx, cx, gy, u, 1, 4.1f, 3.1f + breathe * 0.5f, 1.3f, 0.55f, 0xFF151822);
		px(ctx, cx, gy, u, 1, 3.3f, 2.2f + breathe * 0.5f, 0.9f, 0.6f, nose);

		// Floating animated "z Z z" bubbles rising above the sleeping pet!
		for (int i = 0; i < 3; i++) {
			float phase = (animTime * 0.55f + i * 0.33f) % 1.0f;
			float zx = cx + (3.5f + phase * 4.5f + (float) Math.sin(phase * 6.0f + i) * 1.2f) * u;
			float zy = gy - (7.0f + phase * 11.0f) * u;
			int alpha = Math.max(0, Math.min(255, Math.round((float) Math.sin(phase * Math.PI) * 235f)));
			if (alpha > 16) {
				String zChar = i == 1 ? "Z" : "z";
				ctx.drawText(mc.textRenderer, zChar, Math.round(zx), Math.round(zy), (alpha << 24) | 0xD8EEFF, true);
			}
		}
	}

	private static void drawHead(DrawContext ctx, float cx, float gy, float u, int dir, float hx, float hy, int type,
	                             boolean blink, boolean mouthOpen, int pri, int sec, int bel, int ear, int nose) {
		// Base head block
		px(ctx, cx, gy, u, dir, hx, hy, 5.6f, 5.0f, pri);
		if (type == 1) {
			// Fox white cheeks
			px(ctx, cx, gy, u, dir, hx + 0.4f, hy, 5.2f, 1.8f, bel);
			// Snout
			px(ctx, cx, gy, u, dir, hx + 5.2f, hy + 0.5f, 1.6f, 1.6f, pri);
			px(ctx, cx, gy, u, dir, hx + 6.3f, hy + 1.2f, 0.8f, 0.8f, nose);
		} else if (type == 4) {
			// Penguin face + beak
			px(ctx, cx, gy, u, dir, hx + 1.4f, hy + 0.6f, 3.8f, 3.2f, bel);
			px(ctx, cx, gy, u, dir, hx + 5.2f, hy + 1.2f, 1.8f, 1.2f, nose);
		} else if (type == 0) {
			// Cat white muzzle + pink nose
			px(ctx, cx, gy, u, dir, hx + 2.2f, hy + 0.4f, 3.0f, 1.6f, bel);
			px(ctx, cx, gy, u, dir, hx + 4.0f, hy + 1.2f, 1.0f, 0.7f, nose);
		} else if (type == 3) {
			// Panda dark eye patches + nose
			px(ctx, cx, gy, u, dir, hx + 1.0f, hy + 2.0f, 1.6f, 1.6f, sec);
			px(ctx, cx, gy, u, dir, hx + 3.8f, hy + 2.0f, 1.6f, 1.6f, sec);
			px(ctx, cx, gy, u, dir, hx + 3.0f, hy + 1.0f, 1.1f, 0.8f, nose);
		} else if (type == 2) {
			// Axolotl rosy gills on both sides!
			px(ctx, cx, gy, u, dir, hx - 1.5f, hy + 1.2f, 1.6f, 3.2f, sec);
			px(ctx, cx, gy, u, dir, hx + 5.5f, hy + 1.2f, 1.6f, 3.2f, sec);
			px(ctx, cx, gy, u, dir, hx + 2.2f, hy + 0.8f, 2.2f, 0.7f, nose);
		}

		// Ears (Cat, Fox, Panda)
		if (type == 0 || type == 1 || type == 3) {
			int ec = type == 3 ? sec : pri;
			px(ctx, cx, gy, u, dir, hx + 0.2f, hy + 4.8f, 1.8f, 1.9f, ec);
			px(ctx, cx, gy, u, dir, hx + 3.6f, hy + 4.8f, 1.8f, 1.9f, ec);
			if (type != 3) {
				px(ctx, cx, gy, u, dir, hx + 0.6f, hy + 5.0f, 0.9f, 1.1f, ear);
				px(ctx, cx, gy, u, dir, hx + 4.0f, hy + 5.0f, 0.9f, 1.1f, ear);
			}
		}

		// Eyes (blinking or bright sparkly!)
		int eyeCol = type == 3 ? 0xFFFFFFFF : 0xFF141822;
		if (blink) {
			px(ctx, cx, gy, u, dir, hx + 1.3f, hy + 2.7f, 1.2f, 0.5f, 0xFF141822);
			px(ctx, cx, gy, u, dir, hx + 4.0f, hy + 2.7f, 1.2f, 0.5f, 0xFF141822);
		} else {
			px(ctx, cx, gy, u, dir, hx + 1.4f, hy + 2.3f, 1.1f, 1.2f, eyeCol);
			px(ctx, cx, gy, u, dir, hx + 4.0f, hy + 2.3f, 1.1f, 1.2f, eyeCol);
			if (type != 3) {
				px(ctx, cx, gy, u, dir, hx + 1.6f, hy + 3.0f, 0.45f, 0.45f, 0xFFFFFFFF);
				px(ctx, cx, gy, u, dir, hx + 4.2f, hy + 3.0f, 0.45f, 0.45f, 0xFFFFFFFF);
			}
		}

		// Open chewing mouth while eating popcorn!
		if (mouthOpen) {
			px(ctx, cx, gy, u, dir, hx + 3.1f, hy + 0.3f, 1.5f, 1.0f, 0xFFCC4B60);
		}
	}
}
