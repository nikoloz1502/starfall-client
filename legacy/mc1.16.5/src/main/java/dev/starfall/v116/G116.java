package dev.starfall.v116;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.starfall.core.gfx.G;
import dev.starfall.core.gfx.Tex;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

/** G for 1.16.5: MatrixStack-based drawing with the fixed pipeline. */
public final class G116 extends G {
	public MatrixStack ms = new MatrixStack();
	private final MinecraftClient mc = MinecraftClient.getInstance();

	public G116 with(MatrixStack matrices) {
		ms = matrices;
		return this;
	}

	@Override
	public int width() {
		return mc.getWindow().getScaledWidth();
	}

	@Override
	public int height() {
		return mc.getWindow().getScaledHeight();
	}

	@Override
	public float guiScale() {
		return (float) mc.getWindow().getScaleFactor();
	}

	@Override
	public int framebufferHeight() {
		return mc.getWindow().getFramebufferHeight();
	}

	@Override
	protected void glPush() {
		ms.push();
	}

	@Override
	protected void glPop() {
		ms.pop();
	}

	@Override
	protected void glTranslate(float x, float y) {
		ms.translate(x, y, 0);
	}

	@Override
	protected void glScale(float x, float y) {
		ms.scale(x, y, 1f);
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int color) {
		if ((color >>> 24) == 0) return;
		DrawableHelper.fill(ms, x1, y1, x2, y2, color);
	}

	@Override
	public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		Matrix4f m = ms.peek().getModel();
		RenderSystem.disableTexture();
		RenderSystem.enableBlend();
		RenderSystem.disableAlphaTest();
		RenderSystem.defaultBlendFunc();
		RenderSystem.shadeModel(GL11.GL_SMOOTH);
		BufferBuilder b = Tessellator.getInstance().getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		b.vertex(m, x2, y1, 0).color(top >> 16 & 255, top >> 8 & 255, top & 255, top >>> 24).next();
		b.vertex(m, x1, y1, 0).color(top >> 16 & 255, top >> 8 & 255, top & 255, top >>> 24).next();
		b.vertex(m, x1, y2, 0).color(bottom >> 16 & 255, bottom >> 8 & 255, bottom & 255, bottom >>> 24).next();
		b.vertex(m, x2, y2, 0).color(bottom >> 16 & 255, bottom >> 8 & 255, bottom & 255, bottom >>> 24).next();
		Tessellator.getInstance().draw();
		RenderSystem.shadeModel(GL11.GL_FLAT);
		RenderSystem.enableAlphaTest();
		RenderSystem.enableTexture();
	}

	@Override
	public void quad(Tex tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int color) {
		if ((color >>> 24) == 0) return;
		mc.getTextureManager().bindTexture((Identifier) tex.handle);
		Matrix4f m = ms.peek().getModel();
		RenderSystem.enableTexture();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableAlphaTest();
		RenderSystem.color4f(1f, 1f, 1f, 1f);
		int r = color >> 16 & 255, gg = color >> 8 & 255, bl = color & 255, a = color >>> 24;
		BufferBuilder b = Tessellator.getInstance().getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR_TEXTURE);
		b.vertex(m, x, y + h, 0).color(r, gg, bl, a).texture(u0, v1).next();
		b.vertex(m, x + w, y + h, 0).color(r, gg, bl, a).texture(u1, v1).next();
		b.vertex(m, x + w, y, 0).color(r, gg, bl, a).texture(u1, v0).next();
		b.vertex(m, x, y, 0).color(r, gg, bl, a).texture(u0, v0).next();
		Tessellator.getInstance().draw();
		RenderSystem.enableAlphaTest();
	}

	@Override
	protected void vanillaText(String s, float x, float y, int color, boolean shadow) {
		if (shadow) mc.textRenderer.drawWithShadow(ms, s, x, y, color);
		else mc.textRenderer.draw(ms, s, x, y, color);
		RenderSystem.color4f(1f, 1f, 1f, 1f);
	}

	@Override
	protected int vanillaWidth(String s) {
		return mc.textRenderer.getWidth(s);
	}

	@Override
	public void item(Object stack, int x, int y) {
		RenderSystem.pushMatrix();
		RenderSystem.multMatrix(ms.peek().getModel());
		mc.getItemRenderer().renderInGuiWithOverrides((ItemStack) stack, x, y);
		RenderSystem.popMatrix();
	}

	@Override
	public void itemOverlay(Object stack, int x, int y) {
		RenderSystem.pushMatrix();
		RenderSystem.multMatrix(ms.peek().getModel());
		mc.getItemRenderer().renderGuiItemOverlay(mc.textRenderer, (ItemStack) stack, x, y);
		RenderSystem.popMatrix();
	}

	@Override
	public void effectIcon(Object icon, int x, int y) {
		Sprite sprite = mc.getStatusEffectSpriteManager().getSprite((StatusEffect) icon);
		mc.getTextureManager().bindTexture(sprite.getAtlas().getId());
		RenderSystem.color4f(1f, 1f, 1f, 1f);
		DrawableHelper.drawSprite(ms, x, y, 0, 18, 18, sprite);
	}
}
