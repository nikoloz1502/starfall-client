package dev.starfall.core.gfx;

/** A 3D transform target (the version's matrix stack) for first-person hand rendering. */
public interface Xf {
	void translate(float x, float y, float z);

	void rotate(float degrees, float x, float y, float z);

	void scale(float x, float y, float z);
}
