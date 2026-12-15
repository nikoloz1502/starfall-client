package dev.starfall.v189;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.starfall.core.gfx.G;
import dev.starfall.core.gfx.Tex;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.Window;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

/** G for 1.8.9: fixed-function OpenGL through GlStateManager. */
public final class G189 extends G {
	private static final Identifier INVENTORY = new Identifier("textures/gui/container/inventory.png");
	private final MinecraftClient mc = MinecraftClient.getInstance();
	private final DrawableHelper helper = new DrawableHelper();
	private Window window;

	/** The scaled resolution changes with the window and GUI scale, so it is read once per frame. */
	public G189 frame() {
		window = new Window(mc);
		GlStateManager.color(1f, 1f, 1f, 1f);
		return this;
	}

	private Window win() {
		if (window == null) window = new Window(mc);
		return window;
	}

	@Override
	public int width() {
		return (int) win().getScaledWidth();
	}

	@Override
	public int height() {
		return (int) win().getScaledHeight();
	}

	@Override
	public float guiScale() {
		return win().getScaleFactor();
	}

	@Override
	public int framebufferHeight() {
		return mc.height;
	}

	@Override
	protected void glPush() {
		GlStateManager.pushMatrix();
	}

	@Override
	protected void glPop() {
		GlStateManager.popMatrix();
	}

	@Override
	protected void glTranslate(float x, float y) {
		GlStateManager.translate(x, y, 0f);
	}

	@Override
	protected void glScale(float x, float y) {
		GlStateManager.scale(x, y, 1f);
	}

	private static void blend() {
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int color) {
		if ((color >>> 24) == 0) return;
		DrawableHelper.fill(x1, y1, x2, y2, color);
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	@Override
	public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		GlStateManager.disableTexture();
		blend();
		GlStateManager.disableAlphaTest();
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		b.vertex(x2, y1, 0).color(top >> 16 & 255, top >> 8 & 255, top & 255, top >>> 24).next();
		b.vertex(x1, y1, 0).color(top >> 16 & 255, top >> 8 & 255, top & 255, top >>> 24).next();
		b.vertex(x1, y2, 0).color(bottom >> 16 & 255, bottom >> 8 & 255, bottom & 255, bottom >>> 24).next();
		b.vertex(x2, y2, 0).color(bottom >> 16 & 255, bottom >> 8 & 255, bottom & 255, bottom >>> 24).next();
		t.draw();
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.enableAlphaTest();
		GlStateManager.enableTexture();
	}

	@Override
	public void quad(Tex tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int color) {
		if ((color >>> 24) == 0) return;
		mc.getTextureManager().bindTexture((Identifier) tex.handle);
		GlStateManager.enableTexture();
		blend();
		GlStateManager.disableAlphaTest();
		GlStateManager.color(1f, 1f, 1f, 1f);
		int r = color >> 16 & 255, gg = color >> 8 & 255, bl = color & 255, a = color >>> 24;
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
		b.vertex(x, y + h, 0).texture(u0, v1).color(r, gg, bl, a).next();
		b.vertex(x + w, y + h, 0).texture(u1, v1).color(r, gg, bl, a).next();
		b.vertex(x + w, y, 0).texture(u1, v0).color(r, gg, bl, a).next();
		b.vertex(x, y, 0).texture(u0, v0).color(r, gg, bl, a).next();
		t.draw();
		GlStateManager.enableAlphaTest();
	}

	@Override
	protected void vanillaText(String s, float x, float y, int color, boolean shadow) {
		blend();
		mc.textRenderer.draw(s, x, y, color, shadow);
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	@Override
	protected int vanillaWidth(String s) {
		return mc.textRenderer.getStringWidth(s);
	}

	@Override
	public void item(Object stack, int x, int y) {
		GlStateManager.pushMatrix();
		DiffuseLighting.enable();
		GlStateManager.enableRescaleNormal();
		mc.getItemRenderer().renderInGuiWithOverrides((ItemStack) stack, x, y);
		DiffuseLighting.disable();
		GlStateManager.disableRescaleNormal();
		GlStateManager.disableLighting();
		blend();
		GlStateManager.popMatrix();
	}

	@Override
	public void itemOverlay(Object stack, int x, int y) {
		mc.getItemRenderer().renderGuiItemOverlay(mc.textRenderer, (ItemStack) stack, x, y);
		GlStateManager.disableLighting();
		blend();
	}

	@Override
	public void effectIcon(Object icon, int x, int y) {
		int index = (Integer) icon;
		if (index < 0) return;
		mc.getTextureManager().bindTexture(INVENTORY);
		GlStateManager.color(1f, 1f, 1f, 1f);
		blend();
		helper.drawTexture(x, y, index % 8 * 18, 198 + index / 8 * 18, 18, 18);
	}
}
