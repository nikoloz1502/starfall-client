package dev.starfall.client.markers;

import dev.starfall.client.util.L;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.Friends;
import dev.starfall.client.social.Net;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Markers ("pings"): press the marker key (middle mouse by default) to mark the block you look at.
 * Your markers are sent to friends on the same server who use Starfall; nobody else sees them.
 */
public final class Markers {
	public record Marker(String owner, Vec3d pos, int color, long born) {
	}

	private static final List<Marker> LIST = new ArrayList<>();
	public static KeyBinding key;

	private Markers() {
	}

	public static List<Marker> all() {
		return LIST;
	}

	private static long lifeMs() {
		return Math.round(ModuleManager.MARKERS.seconds.get() * 1000);
	}

	/** Start-of-tick: handle the key before vanilla sees middle-click as "pick block". */
	public static void startTick(MinecraftClient mc) {
		if (key == null) return;
		boolean sameAsPick = key.equals(mc.options.pickItemKey) || key.getBoundKeyTranslationKey().equals(mc.options.pickItemKey.getBoundKeyTranslationKey());
		boolean pressed = false;
		while (key.wasPressed()) pressed = true;
		if (!ModuleManager.MARKERS.isEnabled()) return;
		if (sameAsPick) while (mc.options.pickItemKey.wasPressed()) { /* the marker takes middle click */ }
		if (pressed && mc.currentScreen == null && mc.player != null) place(mc);
	}

	private static void place(MinecraftClient mc) {
		Entity cam = mc.getCameraEntity();
		if (cam == null || mc.world == null) return;
		Vec3d pos;
		HitResult target = mc.crosshairTarget;
		if (target instanceof EntityHitResult eh) {
			pos = eh.getEntity().getEntityPos().add(0, eh.getEntity().getHeight(), 0);
		} else {
			HitResult hit = cam.raycast(256, 1f, false);
			if (hit.getType() != HitResult.Type.BLOCK) return;
			BlockPos b = ((BlockHitResult) hit).getBlockPos();
			pos = Vec3d.ofCenter(b).add(0, 0.5, 0);
		}
		String me = Net.me();
		LIST.removeIf(m -> m.owner().equalsIgnoreCase(me)); // one marker per player
		LIST.add(new Marker(me, pos, Theme.accent, System.currentTimeMillis()));
		mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 1.8f, 0.5f));
		if (ModuleManager.MARKERS.share.on()) {
			String data = Math.round(pos.x * 2) + "," + Math.round(pos.y * 2) + "," + Math.round(pos.z * 2);
			int sent = 0;
			for (String f : Friends.all()) {
				if (sent >= 4) break;
				if (Friends.usesStarfall(f) && Friends.isOnline(f)) {
					Net.send(f, "PING", data);
					sent++;
				}
			}
		}
	}

	/** A friend's marker (coordinates are sent ×2 to keep half blocks). */
	public static void onRemote(String from, String data) {
		if (!Friends.isFriend(from) || !ModuleManager.MARKERS.isEnabled()) return;
		String[] p = data.split(",");
		if (p.length < 3) return;
		Vec3d pos = new Vec3d(Integer.parseInt(p[0]) / 2.0, Integer.parseInt(p[1]) / 2.0, Integer.parseInt(p[2]) / 2.0);
		MinecraftClient.getInstance().execute(() -> {
			LIST.removeIf(m -> m.owner().equalsIgnoreCase(from));
			int color = Render.hsv((Math.abs(from.hashCode()) % 360) / 360f, 0.6f, 1f);
			LIST.add(new Marker(from, pos, color, System.currentTimeMillis()));
			Toasts.push(L.t("Метка"), from + L.t(" поставил(а) метку"));
		});
	}

	/** Labels with distance, drawn on the HUD at the marker's projected screen position. */
	public static void render(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (LIST.isEmpty() || mc.world == null || !ModuleManager.MARKERS.isEnabled()) return;
		long now = System.currentTimeMillis(), life = lifeMs();
		LIST.removeIf(m -> now - m.born() > life);
		Camera camera = mc.gameRenderer.getCamera();
		Vec3d camPos = camera.getCameraPos();
		Vec3d look = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
		var tr = mc.textRenderer;
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		for (Marker m : LIST) {
			Vec3d rel = m.pos().subtract(camPos);
			if (rel.dotProduct(look) <= 0.1) continue; // behind the camera
			Vec3d ndc = mc.gameRenderer.project(m.pos());
			float sx = (float) ((ndc.x + 1) / 2 * sw), sy = (float) ((1 - ndc.y) / 2 * sh);
			if (sx < -50 || sx > sw + 50 || sy < -50 || sy > sh + 50) continue;
			long age = now - m.born();
			float a = Math.min(1f, Math.min(age / 150f, (life - age) / 600f));
			float pulse = 1f + 0.15f * (float) Math.sin(age / 180.0);
			int c = m.color();
			// diamond marker
			var mat = ctx.getMatrices();
			mat.pushMatrix();
			mat.translate(sx, sy);
			mat.rotate((float) Math.toRadians(45));
			mat.scale(pulse, pulse);
			Render.round(ctx, -5, -5, 10, 10, Render.mulAlpha(0xC0000000, a), 2);
			Render.round(ctx, -4, -4, 8, 8, Render.mulAlpha(c, a), 2);
			mat.popMatrix();
			String dist = String.format(Locale.ROOT, L.t("%.0f м"), rel.length());
			String label = m.owner() + " · " + dist;
			int w = tr.getWidth(label) + 8;
			Render.round(ctx, Math.round(sx - w / 2f), Math.round(sy - 22), w, 12, Render.mulAlpha(0xA0000000, a), 3);
			ctx.drawCenteredTextWithShadow(tr, label, Math.round(sx), Math.round(sy - 20), Render.mulAlpha(c, a));
		}
	}
}
