package dev.starfall.client.render;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.ScreenPetModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * High-resolution anti-aliased cute 2D Screen Mini-Pet renderer!
 * Uses a 2x supersampled Graphics2D -> NativeImageBackedTexture canvas (168x124)
 * for smooth cartoon outlines, soft shading, rosy cheeks, sparkly eyes, wagging fluffy tails,
 * cozy sleeping curls with floating Zzz, and a detailed cinema popcorn bucket with flying crumbs!
 */
public final class ScreenPetRenderer {
	private static final int STATE_WALK = 0;
	private static final int STATE_SIT = 1;
	private static final int STATE_SLEEP = 2;
	private static final int STATE_POPCORN = 3;
	private static final int STATE_DRAG = 4;

	private static final int TEX_W = 168;
	private static final int TEX_H = 124;
	private static final Identifier TEX_ID = Identifier.of("starfall", "dynamic/screen_pet_hd");

	private static NativeImageBackedTexture texture;
	private static BufferedImage canvas;
	private static long lastDrawMs = 0L;

	private static final Random RNG = new Random();
	private static float petX = -1f;
	private static float petY = -1f;
	private static float velX = 0f;
	private static float velY = 0f;
	private static boolean dragging = false;
	private static float dragOffsetX = 0f;
	private static float dragOffsetY = 0f;
	private static float lastMouseX = 0f;
	private static float dragSwing = 0f;
	private static float dragSwingVel = 0f;
	private static float landSquash = 0f;
	private static float lastHitX0, lastHitY0, lastHitW, lastHitH;
	private static boolean lastRendered;

	private static int facing = 1;
	private static int autoState = STATE_WALK;
	private static float stateTimer = 5.5f;
	private static float animTime = 0f;
	private static float crumbCooldown = 0f;
	private static long lastNs = 0L;

	/** Handles mouse grab & release on any open screen so the player can pick up and drag the 2D pet anywhere! */
	public static boolean onMouseButton(double mx, double my, int button, int action) {
		ScreenPetModule mod = ModuleManager.SCREEN_PET;
		if (mod == null || !mod.isEnabled() || !lastRendered || button != 0) return false;
		if (action == 1) {
			if (mx >= lastHitX0 && mx <= lastHitX0 + lastHitW && my >= lastHitY0 && my <= lastHitY0 + lastHitH) {
				dragging = true;
				dragOffsetX = petX - (float) mx;
				dragOffsetY = petY - (float) my;
				lastMouseX = (float) mx;
				velX = 0f;
				velY = 0f;
				dev.starfall.client.util.UiSounds.click(true);
				return true;
			}
		} else if (action == 0 && dragging) {
			dragging = false;
			return true;
		}
		return false;
	}

	private static final class Crumb {
		float x, y, vx, vy, age, life, size;
		Color col;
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

		long nowNs = System.nanoTime();
		float dt = lastNs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (nowNs - lastNs) / 1e9f));
		lastNs = nowNs;
		animTime += dt;

		float scale = mod.size.getFloat();
		float drawW = 72f * scale;
		float drawH = drawW * (TEX_H / (float) TEX_W);
		float margin = drawW * 0.45f;
		float groundY = sh - mod.bottomOffset.getFloat();
		if (petX < 0f || petX > sw - margin) petX = sw * 0.25f;
		if (petY < 0f || petY > sh + 20f) petY = groundY;

		if (mc.currentScreen == null && dragging) {
			dragging = false;
		}

		// Live mouse tracking while dragged with swinging pendulum physics!
		if (dragging) {
			double scaleFac = mc.getWindow().getScaleFactor();
			float curMx = (float) (mc.mouse.getX() / scaleFac);
			float curMy = (float) (mc.mouse.getY() / scaleFac);
			float dx = curMx - lastMouseX;
			lastMouseX = curMx;
			float targetX = Math.max(margin, Math.min(sw - margin, curMx + dragOffsetX));
			float targetY = Math.max(drawH * 0.65f, Math.min(groundY, curMy + dragOffsetY));
			velX = (targetX - petX) / Math.max(0.008f, dt);
			velY = (targetY - petY) / Math.max(0.008f, dt);
			petX = targetX;
			petY = targetY;
			if (Math.abs(dx) > 1.2f) facing = dx > 0 ? 1 : -1;
			// Pendulum sway driven by horizontal drag acceleration
			float targetAngle = Math.max(-0.55f, Math.min(0.55f, -dx * 0.055f));
			dragSwingVel += (targetAngle - dragSwing) * 48f * dt;
			dragSwingVel *= (float) Math.exp(-7.5 * dt);
			dragSwing += dragSwingVel * dt;
			landSquash = 0f;
		} else {
			dragSwing *= (float) Math.exp(-10.0 * dt);
			dragSwingVel *= (float) Math.exp(-10.0 * dt);
			if (petY < groundY - 0.5f || Math.abs(velY) > 1f) {
				velY += 980f * dt; // Smooth gravity fall back to floor
				petX += velX * dt * 0.55f;
				velX *= (float) Math.exp(-3.2 * dt);
				petY += velY * dt;
				if (petX < margin) { petX = margin; velX = Math.abs(velX) * 0.4f; facing = 1; }
				else if (petX > sw - margin) { petX = sw - margin; velX = -Math.abs(velX) * 0.4f; facing = -1; }
				if (petY >= groundY) {
					petY = groundY;
					landSquash = Math.min(1f, Math.abs(velY) / 420f);
					velY = 0f;
					velX = 0f;
				}
			} else {
				petY = groundY;
				landSquash = Math.max(0f, landSquash - dt * 5.2f);
			}
		}

		int beh = mod.behavior.get();
		int state;
		if (dragging) {
			state = STATE_DRAG;
		} else if (petY < groundY - 2f) {
			state = STATE_DRAG;
		} else if (beh == 0) {
			stateTimer -= dt;
			if (stateTimer <= 0f) {
				int pick = RNG.nextInt(10);
				if (pick < 4) {
					autoState = STATE_WALK;
					stateTimer = 4.5f + RNG.nextFloat() * 4.5f;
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
			state = beh - 1;
		}

		if (state == STATE_WALK) {
			float spd = 36f * mod.walkSpeed.getFloat() * scale;
			petX += facing * spd * dt;
			if (petX < margin) {
				petX = margin;
				facing = 1;
			} else if (petX > sw - margin) {
				petX = sw - margin;
				facing = -1;
			}
		}

		// Update popcorn crumbs in local sprite space
		if (state == STATE_POPCORN) {
			crumbCooldown -= dt;
			if (crumbCooldown <= 0f) {
				crumbCooldown = 0.22f + RNG.nextFloat() * 0.20f;
				Crumb c = new Crumb();
				c.x = 92f;
				c.y = 66f;
				c.vx = 18f + RNG.nextFloat() * 34f;
				c.vy = -(48f + RNG.nextFloat() * 34f);
				c.life = 0.65f + RNG.nextFloat() * 0.35f;
				c.size = 3.2f + RNG.nextFloat() * 2.2f;
				c.col = RNG.nextBoolean() ? new Color(255, 232, 128) : new Color(255, 249, 214);
				CRUMBS.add(c);
				if (CRUMBS.size() > 14) CRUMBS.remove(0);
			}
		}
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
			c.vy += 175f * dt;
		}

		// Rasterize crisp anti-aliased pet sprite at ~30 FPS
		long nowMs = System.currentTimeMillis();
		if (canvas == null) canvas = new BufferedImage(TEX_W, TEX_H, BufferedImage.TYPE_INT_ARGB);
		if (texture == null) {
			texture = new NativeImageBackedTexture(() -> "Starfall Screen Pet HD", new NativeImage(TEX_W, TEX_H, true));
			mc.getTextureManager().registerTexture(TEX_ID, texture);
		}
		if (nowMs - lastDrawMs >= 30L) {
			lastDrawMs = nowMs;
			paintSprite(mod.petType.get(), state);
			NativeImage img = texture.getImage();
			if (img != null) {
				for (int y = 0; y < TEX_H; y++) {
					for (int x = 0; x < TEX_W; x++) {
						img.setColorArgb(x, y, canvas.getRGB(x, y));
					}
				}
				texture.upload();
			}
		}

		float squashX = 1f + landSquash * 0.16f;
		float squashY = 1f - landSquash * 0.14f;
		int rw = Math.round(drawW * squashX);
		int rh = Math.round(drawH * squashY);
		int x0 = Math.round(petX - rw * 0.5f);
		int y0 = Math.round(petY - rh + 4f);
		lastHitX0 = x0;
		lastHitY0 = y0;
		lastHitW = rw;
		lastHitH = rh;
		lastRendered = true;
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX_ID, x0, y0, 0f, 0f, rw, rh, TEX_W, TEX_H, TEX_W, TEX_H, 0xFFFFFFFF);
	}

	private static void paintSprite(int type, int state) {
		Graphics2D g = canvas.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.setComposite(java.awt.AlphaComposite.Clear);
			g.fillRect(0, 0, TEX_W, TEX_H);
			g.setComposite(java.awt.AlphaComposite.SrcOver);

			// Soft ground shadow (hidden while lifted in mid-air!)
			if (state != STATE_DRAG) {
				int shW = state == STATE_SLEEP ? 86 : 68;
				g.setColor(new Color(0, 0, 0, 72));
				g.fill(new RoundRectangle2D.Float(TEX_W / 2f - shW / 2f, TEX_H - 18, shW, 10, 6, 6));
			}

			// Flip horizontally when facing left (keep Zzz text readable!)
			java.awt.geom.AffineTransform orig = g.getTransform();
			if (facing < 0 && state != STATE_SLEEP) {
				g.translate(TEX_W, 0);
				g.scale(-1.0, 1.0);
			}

			Palette pal = palette(type);
			boolean blink = (animTime % 4.1f) > 3.94f;

			if (state == STATE_DRAG) {
				drawDragged(g, type, pal);
			} else if (state == STATE_SLEEP) {
				drawSleep(g, type, pal);
			} else if (state == STATE_WALK) {
				drawWalk(g, type, pal, blink);
			} else {
				drawSitOrPopcorn(g, type, pal, blink, state == STATE_POPCORN);
			}

			// Popcorn crumbs
			for (Crumb c : CRUMBS) {
				int a = Math.max(0, Math.min(255, Math.round((1f - c.age / c.life) * 255f)));
				g.setColor(new Color(c.col.getRed(), c.col.getGreen(), c.col.getBlue(), a));
				g.fill(new Ellipse2D.Float(c.x - c.size / 2f, c.y - c.size / 2f, c.size, c.size));
			}

			g.setTransform(orig);

			// Floating smooth Zzz when sleeping
			if (state == STATE_SLEEP) {
				g.setFont(new Font("Segoe UI", Font.BOLD, 14));
				for (int i = 0; i < 3; i++) {
					float phase = (animTime * 0.52f + i * 0.33f) % 1.0f;
					float zx = 104f + phase * 28f + (float) Math.sin(phase * 6.0f + i) * 5f;
					float zy = 66f - phase * 46f;
					int a = Math.max(0, Math.min(255, Math.round((float) Math.sin(phase * Math.PI) * 240f)));
					g.setColor(new Color(20, 28, 48, a));
					String z = i == 1 ? "Z" : "z";
					g.drawString(z, zx + 1.5f, zy + 1.5f);
					g.setColor(new Color(224, 242, 255, a));
					g.drawString(z, zx, zy);
				}
			}
		} finally {
			g.dispose();
		}
	}

	private record Palette(Color pri, Color shade, Color belly, Color accent, Color ear, Color outline, Color blush) {
	}

	private static Palette palette(int type) {
		return switch (type) {
			case 1 -> new Palette( // Лисичка
				new Color(240, 114, 46), new Color(196, 76, 22), new Color(255, 247, 238),
				new Color(44, 34, 32), new Color(68, 42, 36), new Color(68, 28, 12), new Color(255, 140, 150, 130));
			case 2 -> new Palette( // Аксолотль
				new Color(255, 178, 208), new Color(235, 132, 174), new Color(255, 228, 238),
				new Color(255, 76, 138), new Color(255, 68, 128), new Color(118, 34, 68), new Color(255, 100, 148, 140));
			case 3 -> new Palette( // Панда
				new Color(248, 250, 255), new Color(214, 222, 234), new Color(255, 255, 255),
				new Color(34, 38, 48), new Color(34, 38, 48), new Color(28, 32, 42), new Color(255, 150, 170, 140));
			case 4 -> new Palette( // Пингвин ❄
				new Color(44, 60, 88), new Color(28, 40, 62), new Color(248, 252, 255),
				new Color(228, 46, 66), new Color(255, 162, 48), new Color(18, 26, 40), new Color(255, 136, 156, 135));
			case 5 -> new Palette( // Мини-Крипер
				new Color(86, 194, 78), new Color(54, 144, 50), new Color(122, 218, 112),
				new Color(22, 30, 22), new Color(46, 122, 42), new Color(24, 64, 22), new Color(255, 140, 150, 110));
			default -> new Palette( // Котёнок
				new Color(248, 166, 86), new Color(212, 122, 48), new Color(255, 245, 230),
				new Color(188, 98, 34), new Color(255, 164, 186), new Color(84, 44, 18), new Color(255, 130, 154, 145));
		};
	}

	private static void drawOutlined(Graphics2D g, java.awt.Shape s, Color fill, Color outline, float strokeW) {
		g.setColor(fill);
		g.fill(s);
		g.setColor(outline);
		g.setStroke(new BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(s);
	}

	private static void drawTail(Graphics2D g, float x, float y, float wag, int type, Palette pal) {
		if (type == 4 || type == 5) return;
		if (type == 3) {
			drawOutlined(g, new Ellipse2D.Float(x - 10, y - 8, 14, 14), pal.accent, pal.outline, 2.4f);
			return;
		}
		Path2D.Float tail = new Path2D.Float();
		tail.moveTo(x, y);
		tail.curveTo(x - 18, y - 6 + wag * 6, x - 26, y - 24 + wag * 8, x - 14, y - 32 + wag * 6);
		g.setStroke(new BasicStroke(type == 1 ? 13f : 9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(pal.outline);
		g.draw(tail);
		g.setStroke(new BasicStroke(type == 1 ? 8.5f : 5.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(pal.pri);
		g.draw(tail);
		if (type == 1) {
			drawOutlined(g, new Ellipse2D.Float(x - 21, y - 37 + wag * 6, 13, 12), pal.belly, pal.outline, 2.0f);
		}
	}

	/** Cute picked-up / dragged animation: dangles from scruff, kicks legs rapidly, surprised eyes & pendulum sway! */
	private static void drawDragged(Graphics2D g, int type, Palette pal) {
		float kick = (float) Math.sin(animTime * 26.0f);
		float gy = TEX_H - 18f;
		// Pivot around top of head (where cursor holds the pet!)
		g.rotate(dragSwing * (facing < 0 ? -1f : 1f), 84f, 26f);

		drawTail(g, 56, gy - 26, kick * 1.3f, type, pal);

		Color pawCol = (type == 1 || type == 3) ? pal.accent : (type == 4 ? pal.ear : pal.pri);
		// Dangling kicking square legs!
		float k1 = kick * 7f;
		drawOutlined(g, new RoundRectangle2D.Float(62 + k1 * 0.5f, gy - 16 + Math.abs(k1) * 0.4f, 11, 16, 4, 4), pal.shade, pal.outline, 2.2f);
		drawOutlined(g, new RoundRectangle2D.Float(92 - k1 * 0.5f, gy - 16 + Math.abs(k1) * 0.4f, 11, 16, 4, 4), pawCol, pal.outline, 2.2f);
		drawOutlined(g, new RoundRectangle2D.Float(68 - k1 * 0.6f, gy - 22 - k1 * 0.3f, 10, 15, 4, 4), pawCol, pal.outline, 2.2f);
		drawOutlined(g, new RoundRectangle2D.Float(86 + k1 * 0.6f, gy - 22 + k1 * 0.3f, 10, 15, 4, 4), pawCol, pal.outline, 2.2f);

		// Stretched square Minecraft-style body while lifted!
		RoundRectangle2D body = new RoundRectangle2D.Float(62, gy - 54, 42, 42, 6, 6);
		g.setPaint(new GradientPaint(62, gy - 54, pal.pri, 62, gy - 12, pal.shade));
		g.fill(body);
		g.setColor(pal.belly);
		g.fill(new RoundRectangle2D.Float(71, gy - 44, 24, 24, 4, 4));
		if (type == 4) {
			drawOutlined(g, new RoundRectangle2D.Float(60, gy - 52, 46, 9, 4, 4), pal.accent, pal.outline, 2.2f);
		}
		g.setColor(pal.outline);
		g.setStroke(new BasicStroke(2.6f));
		g.draw(body);

		// Surprised head!
		drawChibiHead(g, 83, gy - 68, type, pal, false, true);
		// Cute motion sweat / excitement lines around head
		g.setColor(new Color(180, 232, 255, 220));
		g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.drawLine(112, (int) (gy - 84), 120, (int) (gy - 90));
		g.drawLine(114, (int) (gy - 74), 124, (int) (gy - 76));
	}

	private static void drawWalk(Graphics2D g, int type, Palette pal, boolean blink) {
		float stride = (float) Math.sin(animTime * 10.5f);
		float bob = Math.abs(stride) * 3.8f;
		float gy = TEX_H - 13f;

		if (type == 5) { // Square-body Creeper walking
			float leg = stride * 5f;
			drawOutlined(g, new RoundRectangle2D.Float(66 + leg, gy - 18, 12, 17, 4, 4), pal.shade, pal.outline, 2.4f);
			drawOutlined(g, new RoundRectangle2D.Float(84 - leg, gy - 18, 12, 17, 4, 4), pal.pri, pal.outline, 2.4f);
			drawOutlined(g, new RoundRectangle2D.Float(64, gy - 50 - bob, 36, 36, 5, 5), pal.pri, pal.outline, 2.6f);
			drawChibiHead(g, 82, gy - 66 - bob, type, pal, blink, false);
			return;
		}

		if (type == 4) { // Square-body waddling Penguin with winter scarf!
			float waddle = stride * 0.08f;
			g.rotate(waddle, 84, gy - 26);
			drawOutlined(g, new RoundRectangle2D.Float(68 + stride * 4, gy - 10, 14, 9, 4, 4), pal.ear, pal.outline, 2.2f);
			drawOutlined(g, new RoundRectangle2D.Float(86 - stride * 4, gy - 10, 14, 9, 4, 4), pal.ear, pal.outline, 2.2f);
			drawOutlined(g, new RoundRectangle2D.Float(60, gy - 56 - bob, 46, 48, 6, 6), pal.pri, pal.outline, 2.6f);
			g.setColor(pal.belly);
			g.fill(new RoundRectangle2D.Float(69, gy - 44 - bob, 28, 34, 4, 4));
			drawOutlined(g, new RoundRectangle2D.Float(52, gy - 42 - bob, 10, 22, 4, 4), pal.shade, pal.outline, 2.2f);
			drawOutlined(g, new RoundRectangle2D.Float(59, gy - 48 - bob, 48, 9, 4, 4), pal.accent, pal.outline, 2.2f);
			drawOutlined(g, new RoundRectangle2D.Float(62, gy - 41 - bob, 9, 16, 4, 4), pal.accent, pal.outline, 2.2f);
			drawChibiHead(g, 84, gy - 66 - bob, type, pal, blink, false);
			return;
		}

		// Quadruped walking (Kitten, Fox, Axolotl, Panda) — crisp SQUARE Minecraft body!
		drawTail(g, 56, gy - 26 - bob, stride, type, pal);

		float lA = stride * 6.5f;
		Color pawCol = (type == 1 || type == 3) ? pal.accent : pal.pri;
		drawOutlined(g, new RoundRectangle2D.Float(58 - lA, gy - 19, 11, 18, 4, 4), pal.shade, pal.outline, 2.2f);
		drawOutlined(g, new RoundRectangle2D.Float(92 + lA, gy - 19, 11, 18, 4, 4), pal.shade, pal.outline, 2.2f);

		// Square Minecraft-style body with soft gradient
		RoundRectangle2D body = new RoundRectangle2D.Float(54, gy - 44 - bob, 52, 30, 5, 5);
		g.setPaint(new GradientPaint(54, gy - 44 - bob, pal.pri, 54, gy - 14 - bob, pal.shade));
		g.fill(body);
		g.setColor(pal.belly);
		g.fill(new RoundRectangle2D.Float(62, gy - 25 - bob, 36, 10, 3, 3));
		if (type == 3) { // Panda shoulder band
			g.setColor(pal.accent);
			g.fill(new RoundRectangle2D.Float(84, gy - 44 - bob, 16, 30, 3, 3));
		}
		g.setColor(pal.outline);
		g.setStroke(new BasicStroke(2.6f));
		g.draw(body);

		// Front square legs
		drawOutlined(g, new RoundRectangle2D.Float(62 + lA, gy - 18, 11, 17, 4, 4), pawCol, pal.outline, 2.2f);
		drawOutlined(g, new RoundRectangle2D.Float(88 - lA, gy - 18, 11, 17, 4, 4), pawCol, pal.outline, 2.2f);

		drawChibiHead(g, 102, gy - 54 - bob, type, pal, blink, false);
	}

	private static void drawSitOrPopcorn(Graphics2D g, int type, Palette pal, boolean blink, boolean eating) {
		float breathe = (float) Math.sin(animTime * 3.0f) * 1.4f;
		float chew = eating ? (float) Math.abs(Math.sin(animTime * 11.5f)) : 0f;
		float gy = TEX_H - 13f;

		drawTail(g, 56, gy - 16, (float) Math.sin(animTime * 3.6f) * 0.6f, type, pal);

		// Upright SQUARE Minecraft-style sitting body!
		RoundRectangle2D body = new RoundRectangle2D.Float(57, gy - 46 - breathe, 44, 42 + breathe, 6, 6);
		g.setPaint(new GradientPaint(57, gy - 46, pal.pri, 57, gy, pal.shade));
		g.fill(body);
		g.setColor(pal.belly);
		g.fill(new RoundRectangle2D.Float(66, gy - 34 - breathe * 0.5f, 26, 26, 4, 4));
		g.setColor(pal.outline);
		g.setStroke(new BasicStroke(2.6f));
		g.draw(body);

		if (type == 4) {
			drawOutlined(g, new RoundRectangle2D.Float(56, gy - 44 - breathe, 46, 9, 4, 4), pal.accent, pal.outline, 2.2f);
			drawOutlined(g, new RoundRectangle2D.Float(59, gy - 38 - breathe, 9, 17, 4, 4), pal.accent, pal.outline, 2.2f);
		}

		// Square sitting paws
		Color pawCol = (type == 1 || type == 3) ? pal.accent : (type == 4 ? pal.ear : pal.belly);
		drawOutlined(g, new RoundRectangle2D.Float(58, gy - 11, 14, 10, 4, 4), pawCol, pal.outline, 2.2f);
		drawOutlined(g, new RoundRectangle2D.Float(86, gy - 11, 14, 10, 4, 4), pawCol, pal.outline, 2.2f);

		drawChibiHead(g, 79, gy - 64 - breathe, type, pal, blink, eating && chew > 0.45f);

		if (eating) {
			// Classic red & white cinema popcorn bucket!
			float bx = 104f, by = gy - 34f;
			Polygon cup = new Polygon(
				new int[]{(int) bx, (int) (bx + 32), (int) (bx + 27), (int) (bx + 5)},
				new int[]{(int) by, (int) by, (int) (by + 34), (int) (by + 34)}, 4
			);
			g.setColor(new Color(230, 42, 62));
			g.fill(cup);
			g.setClip(cup);
			g.setColor(new Color(255, 250, 245));
			g.fillRect((int) bx + 7, (int) by, 6, 36);
			g.fillRect((int) bx + 19, (int) by, 6, 36);
			g.setClip(null);
			g.setColor(new Color(68, 18, 26));
			g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(cup);
			// Golden rim
			drawOutlined(g, new RoundRectangle2D.Float(bx - 2, by - 3, 36, 6, 4, 4), new Color(255, 214, 86), new Color(84, 48, 14), 2.0f);
			// Fluffy golden-butter popcorn puffs overflowing!
			float[][] puffs = {{4, -8, 11}, {13, -11, 12}, {22, -7, 10}, {9, -15, 10}, {18, -14, 10}};
			for (float[] pf : puffs) {
				drawOutlined(g, new Ellipse2D.Float(bx + pf[0] - pf[2] / 2f, by + pf[1], pf[2], pf[2] * 0.9f),
					new Color(255, 244, 186), new Color(172, 122, 34), 1.6f);
			}
			// Little paw carrying a popcorn kernel up to mouth!
			float reach = (float) (0.5 + 0.5 * Math.sin(animTime * 7.2f));
			float px = 112f - reach * 20f;
			float py = (gy - 36f) - reach * 16f;
			drawOutlined(g, new Ellipse2D.Float(px - 6, py - 5, 13, 11), pawCol, pal.outline, 2.2f);
			if (reach > 0.25f) {
				drawOutlined(g, new Ellipse2D.Float(px - 4, py - 10, 8, 8), new Color(255, 236, 132), new Color(166, 116, 26), 1.5f);
			}
		}
	}

	private static void drawSleep(Graphics2D g, int type, Palette pal) {
		float breathe = (float) Math.sin(animTime * 2.0f) * 2.0f;
		float gy = TEX_H - 13f;

		// Square Minecraft-style sleeping loaf
		RoundRectangle2D loaf = new RoundRectangle2D.Float(44, gy - 34 - breathe, 74, 34 + breathe, 6, 6);
		g.setPaint(new GradientPaint(44, gy - 34, pal.pri, 44, gy, pal.shade));
		g.fill(loaf);
		g.setColor(pal.outline);
		g.setStroke(new BasicStroke(2.6f));
		g.draw(loaf);

		// Wrapped fluffy tail
		drawOutlined(g, new RoundRectangle2D.Float(46, gy - 13, 36, 11, 4, 4), type == 1 ? pal.belly : pal.shade, pal.outline, 2.2f);

		// Snuggled square sleeping head
		float hx = 96f, hy = gy - 25f - breathe * 0.4f;
		drawEars(g, hx, hy, type, pal);
		drawOutlined(g, new RoundRectangle2D.Float(hx - 20, hy - 18, 40, 34, 6, 6), pal.pri, pal.outline, 2.6f);
		// Rosy cheeks
		g.setColor(pal.blush);
		g.fill(new Ellipse2D.Float(hx - 15, hy + 2, 9, 5));
		g.fill(new Ellipse2D.Float(hx + 7, hy + 2, 9, 5));
		// Happy closed U-curved sleeping eyes!
		g.setColor(pal.outline);
		g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(new Arc2D.Float(hx - 12, hy - 4, 9, 7, 190, 160, Arc2D.OPEN));
		g.draw(new Arc2D.Float(hx + 4, hy - 4, 9, 7, 190, 160, Arc2D.OPEN));
		g.fill(new Ellipse2D.Float(hx - 2, hy + 2, 5, 4));
	}

	private static void drawEars(Graphics2D g, float cx, float cy, int type, Palette pal) {
		if (type == 0 || type == 1) {
			// Pointy cute cat/fox ears with inner pink/dark triangle
			for (int s : new int[]{-1, 1}) {
				Polygon outer = new Polygon(
					new int[]{(int) (cx + s * 6), (int) (cx + s * 20), (int) (cx + s * 21)},
					new int[]{(int) (cy - 14), (int) (cy - 30), (int) (cy - 6)}, 3
				);
				drawOutlined(g, outer, pal.pri, pal.outline, 2.4f);
				Polygon inner = new Polygon(
					new int[]{(int) (cx + s * 10), (int) (cx + s * 18), (int) (cx + s * 18)},
					new int[]{(int) (cy - 13), (int) (cy - 23), (int) (cy - 9)}, 3
				);
				g.setColor(pal.ear);
				g.fill(inner);
			}
		} else if (type == 3) {
			drawOutlined(g, new Ellipse2D.Float(cx - 22, cy - 26, 14, 14), pal.accent, pal.outline, 2.3f);
			drawOutlined(g, new Ellipse2D.Float(cx + 8, cy - 26, 14, 14), pal.accent, pal.outline, 2.3f);
		} else if (type == 2) {
			// Cute axolotl gill fronds
			for (int s : new int[]{-1, 1}) {
				for (int k = -1; k <= 1; k++) {
					drawOutlined(g, new Ellipse2D.Float(cx + s * 21 - 5, cy - 4 + k * 7, 10, 6), pal.accent, pal.outline, 1.8f);
				}
			}
		}
	}

	private static void drawChibiHead(Graphics2D g, float cx, float cy, int type, Palette pal, boolean blink, boolean mouthOpen) {
		drawEars(g, cx, cy, type, pal);

		if (type == 5) {
			// Chibi rounded-square Creeper head
			drawOutlined(g, new RoundRectangle2D.Float(cx - 21, cy - 20, 42, 38, 12, 12), pal.pri, pal.outline, 2.6f);
			g.setColor(pal.accent);
			g.fillRoundRect((int) cx - 13, (int) cy - 8, 9, 9, 3, 3);
			g.fillRoundRect((int) cx + 5, (int) cy - 8, 9, 9, 3, 3);
			g.fillRoundRect((int) cx - 4, (int) cy + 1, 9, 10, 2, 2);
			g.fillRoundRect((int) cx - 9, (int) cy + 6, 6, 8, 2, 2);
			g.fillRoundRect((int) cx + 4, (int) cy + 6, 6, 8, 2, 2);
			g.setColor(pal.blush);
			g.fill(new Ellipse2D.Float(cx - 17, cy + 2, 7, 4));
			g.fill(new Ellipse2D.Float(cx + 11, cy + 2, 7, 4));
			return;
		}

		// Crisp Minecraft-style square chibi head with gradient
		RoundRectangle2D head = new RoundRectangle2D.Float(cx - 21, cy - 20, 42, 38, 6, 6);
		g.setPaint(new GradientPaint(cx, cy - 20, pal.pri, cx, cy + 18, pal.shade));
		g.fill(head);

		// White muzzle / cheeks for fox, cat, penguin
		if (type == 1 || type == 4) {
			g.setColor(pal.belly);
			g.fill(new Ellipse2D.Float(cx - 16, cy - 2, 34, 19));
		} else if (type == 0) {
			g.setColor(pal.belly);
			g.fill(new Ellipse2D.Float(cx - 10, cy + 2, 24, 13));
		} else if (type == 3) {
			g.setColor(pal.accent);
			g.fill(new Ellipse2D.Float(cx - 15, cy - 9, 12, 13));
			g.fill(new Ellipse2D.Float(cx + 4, cy - 9, 12, 13));
		}

		g.setColor(pal.outline);
		g.setStroke(new BasicStroke(2.6f));
		g.draw(head);

		// Rosy cheeks
		g.setColor(pal.blush);
		g.fill(new Ellipse2D.Float(cx - 16, cy + 3, 9, 5));
		g.fill(new Ellipse2D.Float(cx + 9, cy + 3, 9, 5));

		// Big sparkly eyes!
		if (blink) {
			g.setColor(pal.outline);
			g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new Arc2D.Float(cx - 12, cy - 5, 8, 6, 15, 150, Arc2D.OPEN));
			g.draw(new Arc2D.Float(cx + 6, cy - 5, 8, 6, 15, 150, Arc2D.OPEN));
		} else {
			Color eyeFill = type == 3 ? Color.WHITE : new Color(22, 26, 38);
			g.setColor(eyeFill);
			g.fill(new Ellipse2D.Float(cx - 12, cy - 7, 8, 9));
			g.fill(new Ellipse2D.Float(cx + 6, cy - 7, 8, 9));
			if (type == 3) {
				g.setColor(new Color(22, 26, 38));
				g.fill(new Ellipse2D.Float(cx - 10, cy - 5, 5, 6));
				g.fill(new Ellipse2D.Float(cx + 8, cy - 5, 5, 6));
			}
			// Double anime eye specular sparkles
			g.setColor(Color.WHITE);
			g.fill(new Ellipse2D.Float(cx - 10.5f, cy - 6, 3.2f, 3.2f));
			g.fill(new Ellipse2D.Float(cx + 7.5f, cy - 6, 3.2f, 3.2f));
			g.fill(new Ellipse2D.Float(cx - 7.5f, cy - 1.5f, 1.8f, 1.8f));
			g.fill(new Ellipse2D.Float(cx + 10.5f, cy - 1.5f, 1.8f, 1.8f));
		}

		// Nose / Beak / Chewing mouth
		if (type == 4) {
			Polygon beak = new Polygon(
				new int[]{(int) cx - 2, (int) cx + 12, (int) cx - 1},
				new int[]{(int) cy + 1, (int) cy + 5, (int) cy + 9}, 3
			);
			drawOutlined(g, beak, pal.ear, pal.outline, 1.8f);
		} else {
			g.setColor(type == 0 || type == 2 ? new Color(255, 118, 146) : pal.outline);
			g.fill(new Ellipse2D.Float(cx - 1, cy + 2, 5, 3.5f));
		}

		if (mouthOpen) {
			drawOutlined(g, new Ellipse2D.Float(cx - 2, cy + 6, 8, 7), new Color(224, 78, 102), pal.outline, 1.6f);
		} else if (type != 4) {
			// Cute ":3" smile
			g.setColor(pal.outline);
			g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new Arc2D.Float(cx - 5, cy + 4, 6, 5, 190, 160, Arc2D.OPEN));
			g.draw(new Arc2D.Float(cx + 1, cy + 4, 6, 5, 190, 160, Arc2D.OPEN));
		}
	}
}
