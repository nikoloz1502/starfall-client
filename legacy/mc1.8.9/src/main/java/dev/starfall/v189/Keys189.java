package dev.starfall.v189;

import org.lwjgl.input.Keyboard;

/** LWJGL 2 key codes (1.8.9) to GLFW key codes (what the shared code uses) and back. */
public final class Keys189 {
	private static final int[] PAIRS = {
		1, 256, 14, 259, 15, 258, 28, 257, 57, 32, 211, 261, 210, 260, 199, 268, 207, 269, 201, 266, 209, 267,
		200, 265, 208, 264, 203, 263, 205, 262, 42, 340, 54, 344, 29, 341, 157, 345, 56, 342, 184, 346, 58, 280,
		12, 45, 13, 61, 26, 91, 27, 93, 39, 59, 40, 39, 41, 96, 43, 92, 51, 44, 52, 46, 53, 47,
		2, 49, 3, 50, 4, 51, 5, 52, 6, 53, 7, 54, 8, 55, 9, 56, 10, 57, 11, 48,
		16, 81, 17, 87, 18, 69, 19, 82, 20, 84, 21, 89, 22, 85, 23, 73, 24, 79, 25, 80,
		30, 65, 31, 83, 32, 68, 33, 70, 34, 71, 35, 72, 36, 74, 37, 75, 38, 76,
		44, 90, 45, 88, 46, 67, 47, 86, 48, 66, 49, 78, 50, 77,
		59, 290, 60, 291, 61, 292, 62, 293, 63, 294, 64, 295, 65, 296, 66, 297, 67, 298, 68, 299, 87, 300, 88, 301,
	};
	private static final int[] TO_GLFW = new int[256];
	private static final int[] TO_LWJGL = new int[512];

	static {
		java.util.Arrays.fill(TO_GLFW, -1);
		java.util.Arrays.fill(TO_LWJGL, -1);
		for (int i = 0; i < PAIRS.length; i += 2) {
			TO_GLFW[PAIRS[i]] = PAIRS[i + 1];
			TO_LWJGL[PAIRS[i + 1]] = PAIRS[i];
		}
	}

	private Keys189() {
	}

	public static int toGlfw(int lwjgl) {
		return lwjgl >= 0 && lwjgl < TO_GLFW.length ? TO_GLFW[lwjgl] : -1;
	}

	public static int toLwjgl(int glfw) {
		return glfw >= 0 && glfw < TO_LWJGL.length ? TO_LWJGL[glfw] : -1;
	}

	public static String name(int glfw) {
		int k = toLwjgl(glfw);
		return k < 0 ? "?" : Keyboard.getKeyName(k);
	}
}
