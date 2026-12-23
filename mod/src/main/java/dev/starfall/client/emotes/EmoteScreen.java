package dev.starfall.client.emotes;

import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Redesigned Emote Studio & Radial Wheel:
 *  - Mode 0 (Studio): Premium two-pane Liquid Glass picker with LIVE 3D interactive player preview
 *    dancing whichever emote you hover (drag to spin 360°!)
 *  - Mode 1 (Wheel): Fast radial emote wheel centered on the screen for 0.3s in-combat emote selection
 */
public class EmoteScreen extends StarfallWindow {
	private final FrameTimer anim = new FrameTimer();
	private final float[] hover = new float[Emotes.ALL.size()];
	private float openT;
	private float previewYaw = 0.25f;
	private boolean draggingPreview;
	private double lastDragX;
	private int selectedIdx = 0;

	public EmoteScreen(@Nullable Screen parent) {
		super(parent, "Эмоции Starfall [Alpha]");
		Emotes.Def cur = Emotes.currentLocal();
		if (cur != null) {
			for (int i = 0; i < Emotes.ALL.size(); i++) {
				if (Emotes.ALL.get(i) == cur) {
					selectedIdx = i;
					break;
				}
			}
		}
	}

	private boolean isWheel() {
		return ModuleManager.EMOTES != null && ModuleManager.EMOTES.menuStyle.is(1);
	}

	@Override
	protected int prefWidth() {
		return isWheel() ? 340 : 490;
	}

	@Override
	protected int prefHeight() {
		return isWheel() ? 310 : 304;
	}

	@Override
	public void close() {
		Emotes.setPreview(null);
		super.close();
	}

	private int listW() {
		return Math.round(contentW() * 0.57f);
	}

	private int previewX() {
		return contentX() + listW() + 10;
	}

	private int previewW() {
		return contentW() - listW() - 10;
	}

	private int cardW() {
		return (listW() - 6) / 2;
	}

	private int cardH() {
		return (contentH() - 34) / 5 - 4;
	}

	private int cardX(int i) {
		return contentX() + (i % 2) * (cardW() + 6);
	}

	private int cardY(int i) {
		return contentY() + 24 + (i / 2) * (cardH() + 4);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		anim.tick();
		openT += anim.delta();
		if (isWheel()) {
			renderWheel(ctx, mx, my, a);
		} else {
			renderStudio(ctx, mx, my, a);
		}
	}

	private void renderStudio(DrawContext ctx, int mx, int my, float a) {
		int cx = contentX(), cy = contentY(), lw = listW();
		Emotes.Def active = Emotes.currentLocal();

		// Top bar: live Starfall sync badge + quick switch to Wheel mode
		String syncText = L.t("● Видно всем со Starfall Client");
		ctx.drawText(textRenderer, syncText, cx + 2, cy + 4, Render.mulAlpha(0xFF5CE882, a), false);
		Panels.labeledButton(ctx, textRenderer, L.t("Колесо"), cx + lw - 58, cy, 58, 16, mx, my, a);

		// Left grid: 2×5 stylized emote cards
		int hoveredIdx = -1;
		for (int i = 0; i < Emotes.ALL.size(); i++) {
			Emotes.Def d = Emotes.ALL.get(i);
			float in = Render.easeOut((openT - i * 0.025f) * 5.2f) * a;
			if (in <= 0.01f) continue;

			int x = cardX(i), y = cardY(i) + Math.round((1f - in) * 6f), w = cardW(), h = cardH();
			boolean hv = Render.inside(mx, my, x, y, w, h);
			if (hv) hoveredIdx = i;
			hover[i] = anim.approach(hover[i], hv ? 1f : 0f, 15f);
			boolean isOn = active == d;

			if (Theme.glow && (hover[i] > 0.02f || isOn)) {
				Render.glow(ctx, x, y, w, h, d.color(), (isOn ? 0.65f : hover[i] * 0.45f) * in);
			}
			int bg = isOn
				? Render.lerpColor(Theme.CARD_HOVER, d.color(), 0.24f)
				: Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, hover[i]);
			Render.roundT(ctx, x, y, w, h, Render.mulAlpha(bg, in));
			Render.roundOutline(ctx, x, y, w, h,
				Render.mulAlpha(isOn ? d.color() : Render.lerpColor(Theme.LINE, d.color(), hover[i] * 0.75f), in),
				Theme.radius);

			// Left colored accent bar
			ctx.fill(x + 2, y + 5, x + 4, y + h - 5, Render.mulAlpha(d.color(), in));

			// Hotkey number badge (1..9, 0)
			String keyStr = i < 9 ? String.valueOf(i + 1) : "0";
			Render.round(ctx, x + 8, y + (h - 13) / 2, 13, 13, Render.mulAlpha(isOn ? d.color() : 0x68141A24, in), 3);
			ctx.drawCenteredTextWithShadow(textRenderer, keyStr, x + 14, y + (h - 7) / 2, Render.mulAlpha(isOn ? 0xFF0A1018 : Theme.SUBTEXT, in));

			// Name + loop/walk tag
			String name = textRenderer.trimToWidth(Emotes.titleOf(d), w - 30);
			ctx.drawText(textRenderer, name, x + 25, y + 6, Render.mulAlpha(Theme.TEXT, in), true);

			String tag = d.loop()
				? (d.allowWalk() ? L.t("Цикл · На ходу") : L.t("Цикл"))
				: L.t("1 раз");
			ctx.drawText(textRenderer, tag, x + 25, y + 17, Render.mulAlpha(isOn ? d.color() : Theme.MUTED, in), false);
		}

		// Live preview follows hovered card (or active/selected emote)
		if (hoveredIdx >= 0) selectedIdx = hoveredIdx;
		Emotes.Def shown = Emotes.ALL.get(Math.max(0, Math.min(Emotes.ALL.size() - 1, selectedIdx)));
		Emotes.setPreview(shown.id());

		// Right stage: LIVE 3D Player Showcase!
		int px = previewX(), pw = previewW();
		int stageH = contentH() - 56;
		Render.roundT(ctx, px, cy, pw, stageH, Render.mulAlpha(Theme.CARD, a));
		ctx.fillGradient(px + 2, cy + 2, px + pw - 2, cy + stageH - 2,
			Render.mulAlpha(Render.withAlpha(shown.color(), 42), a),
			Render.mulAlpha(0x20080C14, a));
		Render.roundOutline(ctx, px, cy, pw, stageH, Render.mulAlpha(Render.lerpColor(Theme.LINE, shown.color(), 0.55f), a), Theme.radius);

		// Spotlight podium disc beneath feet
		int podW = Math.round(pw * 0.58f);
		int podX = px + (pw - podW) / 2;
		int podY = cy + stageH - 22;
		Render.round(ctx, podX, podY, podW, 10, Render.mulAlpha(Render.withAlpha(shown.color(), 55), a), 5);
		Render.roundOutline(ctx, podX, podY, podW, 10, Render.mulAlpha(Render.withAlpha(shown.color(), 150), a), 5);

		if (client != null && client.player != null && a > 0.5f) {
			if (!draggingPreview) previewYaw += anim.delta() * 0.35f;
			renderPlayerPreview(ctx, px, cy, pw, stageH);
		} else {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Зайдите в мир для 3D-превью"), px + pw / 2, cy + stageH / 2 - 4, Render.mulAlpha(Theme.SUBTEXT, a));
		}

		// Emote caption & description under stage
		ctx.drawCenteredTextWithShadow(textRenderer, Emotes.titleOf(shown), px + pw / 2, cy + stageH + 6, Render.mulAlpha(shown.color(), a));
		ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(L.t(shown.desc()), pw - 4),
			px + pw / 2, cy + stageH + 17, Render.mulAlpha(Theme.SUBTEXT, a));

		// Action buttons under preview: Play / Stop
		int btnY = cy + contentH() - 18;
		int playW = (pw - 6) * 2 / 3;
		int stopW = pw - 6 - playW;
		boolean playingShown = active == shown;
		Panels.labeledButton(ctx, textRenderer, playingShown ? L.t("✓ Играет") : L.t("▶ Танцевать"), px, btnY, playW, 18, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("■ Стоп"), px + playW + 6, btnY, stopW, 18, mx, my, a);
	}

	private void renderWheel(DrawContext ctx, int mx, int my, float a) {
		int cx = contentX() + contentW() / 2;
		int cy = contentY() + contentH() / 2 + 4;
		int radius = Math.min(contentW(), contentH()) / 2 - 34;

		Panels.labeledButton(ctx, textRenderer, L.t("3D-Студия"), contentX() + contentW() - 72, contentY(), 72, 16, mx, my, a);
		ctx.drawText(textRenderer, L.t("● Синхр. Starfall"), contentX(), contentY() + 4, Render.mulAlpha(0xFF5CE882, a), false);

		int n = Emotes.ALL.size();
		double angleToMouse = Math.atan2(my - cy, mx - cx);
		double dist = Math.hypot(mx - cx, my - cy);
		int hovered = -1;
		if (dist > 26 && dist < radius + 38) {
			double norm = (angleToMouse + Math.PI / 2.0 + Math.PI * 2.0) % (Math.PI * 2.0);
			hovered = ((int) Math.round(norm / (Math.PI * 2.0 / n))) % n;
		}
		if (hovered >= 0) selectedIdx = hovered;

		// Center stop button
		boolean centerHover = dist <= 26;
		int cR = 24;
		Smooth.rect(ctx, cx - cR, cy - cR, cR * 2, cR * 2, Render.mulAlpha(centerHover ? 0xD0FF4E63 : 0xB8141A26, a), cR);
		Smooth.outline(ctx, cx - cR, cy - cR, cR * 2, cR * 2, Render.mulAlpha(centerHover ? 0xFFFF6B7A : Theme.LINE, a), cR, 1);
		ctx.drawCenteredTextWithShadow(textRenderer, L.t("СТОП"), cx, cy - 4, Render.mulAlpha(Theme.TEXT, a));

		Emotes.Def active = Emotes.currentLocal();
		for (int i = 0; i < n; i++) {
			Emotes.Def d = Emotes.ALL.get(i);
			double ang = i * (Math.PI * 2.0 / n) - Math.PI / 2.0;
			int bw = 72, bh = 22;
			int bx = cx + (int) Math.round(Math.cos(ang) * radius) - bw / 2;
			int by = cy + (int) Math.round(Math.sin(ang) * radius) - bh / 2;
			boolean hv = (i == hovered);
			hover[i] = anim.approach(hover[i], hv ? 1f : 0f, 16f);
			boolean isOn = active == d;
			if (Theme.glow && (hv || isOn)) Render.glow(ctx, bx, by, bw, bh, d.color(), 0.55f * a);
			int bg = isOn ? Render.lerpColor(Theme.CARD_HOVER, d.color(), 0.30f) : Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, hover[i]);
			Render.roundT(ctx, bx, by, bw, bh, Render.mulAlpha(bg, a));
			Render.roundOutline(ctx, bx, by, bw, bh, Render.mulAlpha(isOn || hv ? d.color() : Theme.LINE, a), 6);
			ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(Emotes.titleOf(d), bw - 8),
				bx + bw / 2, by + 7, Render.mulAlpha(Theme.TEXT, a));
		}
	}

	private void renderPlayerPreview(DrawContext ctx, int x, int y, int w, int h) {
		EntityRenderManager dispatcher = client.getEntityRenderDispatcher();
		EntityRenderer<? super ClientPlayerEntity, ?> renderer = dispatcher.getRenderer(client.player);
		EntityRenderState state = renderer.getAndUpdateRenderState(client.player, 1.0f);
		if (state instanceof LivingEntityRenderState living) {
			living.bodyYaw = 180.0f;
			living.relativeHeadYaw = 0.0f;
			living.pitch = 0.0f;
		}
		state.light = 15728880;
		state.shadowPieces.clear();
		state.outlineColor = 0;
		float scale = Math.min(w * 0.33f, h * 0.34f);
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateY(previewYaw).rotateX(0.10f);
		ctx.addEntity(state, scale, new Vector3f(0.0f, state.height / 2.0f + 0.06f, 0.0f), rotation, new Quaternionf(),
			x + 2, y + 4, x + w - 2, y + h - 10);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();

		if (isWheel()) {
			if (Render.inside(mx, my, contentX() + contentW() - 72, contentY(), 72, 16)) {
				click();
				ModuleManager.EMOTES.menuStyle.set(0);
				dev.starfall.client.Config.save();
				return true;
			}
			int cx = contentX() + contentW() / 2;
			int cy = contentY() + contentH() / 2 + 4;
			int radius = Math.min(contentW(), contentH()) / 2 - 34;
			double dist = Math.hypot(mx - cx, my - cy);
			if (dist <= 26) {
				click();
				Emotes.stop();
				close();
				return true;
			}
			int n = Emotes.ALL.size();
			for (int i = 0; i < n; i++) {
				double ang = i * (Math.PI * 2.0 / n) - Math.PI / 2.0;
				int bx = cx + (int) Math.round(Math.cos(ang) * radius) - 36;
				int by = cy + (int) Math.round(Math.sin(ang) * radius) - 11;
				if (Render.inside(mx, my, bx, by, 72, 22)) {
					click();
					Emotes.play(Emotes.ALL.get(i).id());
					close();
					return true;
				}
			}
			return false;
		}

		// Studio mode clicks
		if (Render.inside(mx, my, contentX() + listW() - 58, contentY(), 58, 16)) {
			click();
			ModuleManager.EMOTES.menuStyle.set(1);
			dev.starfall.client.Config.save();
			return true;
		}

		for (int i = 0; i < Emotes.ALL.size(); i++) {
			if (Render.inside(mx, my, cardX(i), cardY(i), cardW(), cardH())) {
				click();
				Emotes.play(Emotes.ALL.get(i).id());
				close();
				return true;
			}
		}

		int px = previewX(), pw = previewW(), cy = contentY();
		int stageH = contentH() - 56;
		if (Render.inside(mx, my, px, cy, pw, stageH)) {
			draggingPreview = true;
			lastDragX = mx;
			return true;
		}

		int btnY = cy + contentH() - 18;
		int playW = (pw - 6) * 2 / 3;
		int stopW = pw - 6 - playW;
		if (Render.inside(mx, my, px, btnY, playW, 18)) {
			click();
			Emotes.play(Emotes.ALL.get(Math.max(0, Math.min(Emotes.ALL.size() - 1, selectedIdx))).id());
			close();
			return true;
		}
		if (Render.inside(mx, my, px + playW + 6, btnY, stopW, 18)) {
			click();
			Emotes.stop();
			close();
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (draggingPreview) {
			previewYaw += (float) ((click.x() - lastDragX) * 0.025);
			lastDragX = click.x();
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		draggingPreview = false;
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int k = input.key();
		if (k == GLFW.GLFW_KEY_BACKSPACE || k == GLFW.GLFW_KEY_X) {
			click();
			Emotes.stop();
			close();
			return true;
		}
		if (k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_9) {
			int idx = k - GLFW.GLFW_KEY_1;
			if (idx < Emotes.ALL.size()) {
				click();
				Emotes.play(Emotes.ALL.get(idx).id());
				close();
				return true;
			}
		}
		if (k == GLFW.GLFW_KEY_0 && Emotes.ALL.size() >= 10) {
			click();
			Emotes.play(Emotes.ALL.get(9).id());
			close();
			return true;
		}
		return super.keyPressed(input);
	}
}
