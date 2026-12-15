package dev.starfall.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;

/** A single quad covering the screen in clip space (-1..1), shared by the full-screen shaders. */
public final class FullscreenQuad {
	private static GpuBuffer buffer;
	private static int indexCount;

	private FullscreenQuad() {
	}

	public static GpuBuffer buffer() {
		if (buffer == null) {
			try (BufferAllocator allocator = BufferAllocator.fixedSized(4 * VertexFormats.POSITION.getVertexSize())) {
				BufferBuilder b = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
				b.vertex(-1f, -1f, 0f);
				b.vertex(1f, -1f, 0f);
				b.vertex(1f, 1f, 0f);
				b.vertex(-1f, 1f, 0f);
				try (BuiltBuffer built = b.end()) {
					indexCount = built.getDrawParameters().indexCount();
					buffer = RenderSystem.getDevice().createBuffer(() -> "Starfall fullscreen quad", GpuBuffer.USAGE_VERTEX, built.getBuffer());
				}
			}
		}
		return buffer;
	}

	public static int indexCount() {
		buffer();
		return indexCount;
	}
}
