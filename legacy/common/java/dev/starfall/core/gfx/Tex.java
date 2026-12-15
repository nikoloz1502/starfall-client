package dev.starfall.core.gfx;

/** A texture made by the platform (an Identifier or a GL id behind {@link #handle}). */
public final class Tex {
	public final Object handle;
	public final int width;
	public final int height;

	public Tex(Object handle, int width, int height) {
		this.handle = handle;
		this.width = width;
		this.height = height;
	}
}
