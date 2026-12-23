package dev.starfall.client.cosmetics;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

/**
 * Non-voxel smooth high-poly 3D Render Cosmetics for Starfall Client!
 * Renders silky smooth spheres, tori, tapered curved horns, sculpted ribbons, multi-segment feathered/membraned wings
 * with color gradients and glowing energy halos — visible to all other Starfall players too!
 */
public final class SmoothCosmeticsRenderer {
	private static final float P = 0.0625F;
	private static final int FULL_BRIGHT = 15728880;

	private SmoothCosmeticsRenderer() {
	}

	// =========================================================================
	// SMOOTH HIGH-POLY PRIMITIVES (NO VOXELS!)
	// =========================================================================

	private static void quad(VertexConsumer vc, Entry e,
	                         float x0, float y0, float z0, int c0,
	                         float x1, float y1, float z1, int c1,
	                         float x2, float y2, float z2, int c2,
	                         float x3, float y3, float z3, int c3,
	                         float nx, float ny, float nz, int light) {
		v(vc, e, x0, y0, z0, c0, nx, ny, nz, light);
		v(vc, e, x1, y1, z1, c1, nx, ny, nz, light);
		v(vc, e, x2, y2, z2, c2, nx, ny, nz, light);
		v(vc, e, x3, y3, z3, c3, nx, ny, nz, light);
	}

	private static void v(VertexConsumer vc, Entry e, float x, float y, float z, int argb, float nx, float ny, float nz, int light) {
		vc.vertex(e, x, y, z)
			.color((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255)
			.texture(0.5f, 0.5f)
			.overlay(OverlayTexture.DEFAULT_UV)
			.light(light)
			.normal(e, nx, ny, nz);
	}

	private static int lerpCol(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int aa = (a >>> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = (b >>> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return (Math.round(aa + (ba - aa) * t) << 24)
			| (Math.round(ar + (br - ar) * t) << 16)
			| (Math.round(ag + (bg - ag) * t) << 8)
			| Math.round(ab + (bb - ab) * t);
	}

	private static void sphere(VertexConsumer vc, Entry e, float cx, float cy, float cz, float rx, float ry, float rz,
	                           int stacks, int slices, int topCol, int botCol, int light) {
		for (int i = 0; i < stacks; i++) {
			float v0 = (float) i / stacks;
			float v1 = (float) (i + 1) / stacks;
			float phi0 = (float) (v0 * Math.PI);
			float phi1 = (float) (v1 * Math.PI);
			int c0 = lerpCol(topCol, botCol, v0);
			int c1 = lerpCol(topCol, botCol, v1);
			float y0 = (float) Math.cos(phi0), r0 = (float) Math.sin(phi0);
			float y1 = (float) Math.cos(phi1), r1 = (float) Math.sin(phi1);
			for (int j = 0; j < slices; j++) {
				float th0 = (float) (j * 2.0 * Math.PI / slices);
				float th1 = (float) ((j + 1) * 2.0 * Math.PI / slices);
				float ct0 = (float) Math.cos(th0), st0 = (float) Math.sin(th0);
				float ct1 = (float) Math.cos(th1), st1 = (float) Math.sin(th1);
				float nx = (ct0 + ct1) * 0.5f, ny = (y0 + y1) * 0.5f, nz = (st0 + st1) * 0.5f;
				quad(vc, e,
					cx + r0 * ct0 * rx, cy - y0 * ry, cz + r0 * st0 * rz, c0,
					cx + r1 * ct0 * rx, cy - y1 * ry, cz + r1 * st0 * rz, c1,
					cx + r1 * ct1 * rx, cy - y1 * ry, cz + r1 * st1 * rz, c1,
					cx + r0 * ct1 * rx, cy - y0 * ry, cz + r0 * st1 * rz, c0,
					nx, -ny, nz, light);
			}
		}
	}

	private static void torus(VertexConsumer vc, Entry e, float cx, float cy, float cz, float majorR, float minorR,
	                          int segs, int tubeSegs, int colA, int colB, float tiltX, float tiltZ, int light) {
		float cosX = (float) Math.cos(tiltX), sinX = (float) Math.sin(tiltX);
		float cosZ = (float) Math.cos(tiltZ), sinZ = (float) Math.sin(tiltZ);
		for (int i = 0; i < segs; i++) {
			float u0 = (float) (i * 2.0 * Math.PI / segs);
			float u1 = (float) ((i + 1) * 2.0 * Math.PI / segs);
			int cA = lerpCol(colA, colB, (float) (0.5 + 0.5 * Math.sin(u0 * 2.0)));
			int cB = lerpCol(colA, colB, (float) (0.5 + 0.5 * Math.sin(u1 * 2.0)));
			for (int j = 0; j < tubeSegs; j++) {
				float a0 = (float) (j * 2.0 * Math.PI / tubeSegs);
				float a1 = (float) ((j + 1) * 2.0 * Math.PI / tubeSegs);
				float[] p00 = torusPt(u0, a0, majorR, minorR, cosX, sinX, cosZ, sinZ);
				float[] p10 = torusPt(u1, a0, majorR, minorR, cosX, sinX, cosZ, sinZ);
				float[] p11 = torusPt(u1, a1, majorR, minorR, cosX, sinX, cosZ, sinZ);
				float[] p01 = torusPt(u0, a1, majorR, minorR, cosX, sinX, cosZ, sinZ);
				quad(vc, e,
					cx + p00[0], cy + p00[1], cz + p00[2], cA,
					cx + p10[0], cy + p10[1], cz + p10[2], cB,
					cx + p11[0], cy + p11[1], cz + p11[2], cB,
					cx + p01[0], cy + p01[1], cz + p01[2], cA,
					0, 1, 0, light);
			}
		}
	}

	private static float[] torusPt(float u, float a, float R, float r, float cosX, float sinX, float cosZ, float sinZ) {
		float cu = (float) Math.cos(u), su = (float) Math.sin(u);
		float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
		float x = (R + r * ca) * cu;
		float y = r * sa;
		float z = (R + r * ca) * su;
		// tilt X then Z
		float y1 = y * cosX - z * sinX;
		float z1 = y * sinX + z * cosX;
		float x2 = x * cosZ - y1 * sinZ;
		float y2 = x * sinZ + y1 * cosZ;
		return new float[]{x2, y2, z1};
	}

	private static void frustum(VertexConsumer vc, Entry e, float cx, float yBot, float cz, float rBot, float yTop, float rTop,
	                            int segs, int colBot, int colTop, int light) {
		for (int i = 0; i < segs; i++) {
			float a0 = (float) (i * 2.0 * Math.PI / segs);
			float a1 = (float) ((i + 1) * 2.0 * Math.PI / segs);
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
			float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			quad(vc, e,
				cx + c0 * rBot, yBot, cz + s0 * rBot, colBot,
				cx + c0 * rTop, yTop, cz + s0 * rTop, colTop,
				cx + c1 * rTop, yTop, cz + s1 * rTop, colTop,
				cx + c1 * rBot, yBot, cz + s1 * rBot, colBot,
				(c0 + c1) * 0.5f, 0.25f, (s0 + s1) * 0.5f, light);
			// Top cap if closed
			if (rTop > 0.002f) {
				quad(vc, e,
					cx, yTop, cz, colTop,
					cx + c0 * rTop, yTop, cz + s0 * rTop, colTop,
					cx + c1 * rTop, yTop, cz + s1 * rTop, colTop,
					cx, yTop, cz, colTop,
					0, -1, 0, light);
			}
		}
	}

	/** Smooth curved 3D horn/cone spline with circular cross-section. */
	private static void curvedTube(VertexConsumer vc, Entry e, float[][] pts, float[] radii, int[] cols, int ringSegs, int light) {
		for (int s = 0; s < pts.length - 1; s++) {
			float[] p0 = pts[s], p1 = pts[s + 1];
			float r0 = radii[s], r1 = radii[s + 1];
			int c0 = cols[s], c1 = cols[s + 1];
			for (int j = 0; j < ringSegs; j++) {
				float a0 = (float) (j * 2.0 * Math.PI / ringSegs);
				float a1 = (float) ((j + 1) * 2.0 * Math.PI / ringSegs);
				float ca0 = (float) Math.cos(a0), sa0 = (float) Math.sin(a0);
				float ca1 = (float) Math.cos(a1), sa1 = (float) Math.sin(a1);
				quad(vc, e,
					p0[0] + ca0 * r0, p0[1], p0[2] + sa0 * r0, c0,
					p1[0] + ca0 * r1, p1[1], p1[2] + sa0 * r1, c1,
					p1[0] + ca1 * r1, p1[1], p1[2] + sa1 * r1, c1,
					p0[0] + ca1 * r0, p0[1], p0[2] + sa1 * r0, c0,
					(ca0 + ca1) * 0.5f, 0.2f, (sa0 + sa1) * 0.5f, light);
			}
		}
	}

	// =========================================================================
	// 1. SMOOTH RENDER HATS (ALL 14!)
	// =========================================================================

	public static void renderHat(VertexConsumer vc, Entry e, int hat, int light, float time) {
		switch (hat) {
			case 1 -> { // Цилиндр — гладкий бархатный с красной атласной лентой
				frustum(vc, e, 0, -8.0f * P, 0, 6.4f * P, -8.5f * P, 6.4f * P, 24, 0xFF1A1C24, 0xFF282C38, light);
				frustum(vc, e, 0, -8.5f * P, 0, 4.4f * P, -10.2f * P, 4.45f * P, 24, 0xFFD9263A, 0xFFFF4B5C, light);
				frustum(vc, e, 0, -10.2f * P, 0, 4.45f * P, -15.5f * P, 4.9f * P, 24, 0xFF1A1C24, 0xFF2C3140, light);
			}
			case 2 -> { // Корона — гладкий золотой венец + 8 лучей + гранёные самоцветы
				frustum(vc, e, 0, -8.1f * P, 0, 4.7f * P, -10.3f * P, 5.1f * P, 24, 0xFFD49E24, 0xFFFFE066, FULL_BRIGHT);
				int[] gems = {0xFFFF3860, 0xFF38A8FF, 0xFF38E88A, 0xFFC054FF};
				for (int i = 0; i < 8; i++) {
					float a = (float) (i * Math.PI * 2.0 / 8.0);
					float x = (float) Math.cos(a) * 4.85f * P;
					float z = (float) Math.sin(a) * 4.85f * P;
					frustum(vc, e, x, -10.1f * P, z, 0.9f * P, -13.0f * P, 0.1f * P, 8, 0xFFFFD84D, 0xFFFFF8B8, FULL_BRIGHT);
					sphere(vc, e, x * 1.04f, -9.2f * P, z * 1.04f, 0.55f * P, 0.72f * P, 0.55f * P, 6, 8, 0xFFFFFFFF, gems[i % gems.length], FULL_BRIGHT);
				}
			}
			case 3 -> { // Нимб — сияющий гладкий золотой тор + мягкий световой ореол
				float bob = (float) Math.sin(time * 2.6f) * 0.45f * P;
				torus(vc, e, 0, -11.4f * P + bob, 0, 4.9f * P, 0.48f * P, 28, 10, 0xFFFFF5B8, 0xFFFFC93C, 0f, 0f, FULL_BRIGHT);
				torus(vc, e, 0, -11.4f * P + bob, 0, 4.9f * P, 0.92f * P, 28, 8, 0x45FFE878, 0x35FFFFFF, 0f, 0f, FULL_BRIGHT);
			}
			case 4 -> { // Кошачьи ушки — плавные мягкие ушки с розовой раковиной
				for (int s : new int[]{-1, 1}) {
					float[][] pts = {{s * 2.8f * P, -8.0f * P, -0.5f * P}, {s * 3.5f * P, -10.2f * P, -0.6f * P}, {s * 4.1f * P, -12.3f * P, -0.4f * P}};
					curvedTube(vc, e, pts, new float[]{1.7f * P, 1.05f * P, 0.12f * P}, new int[]{0xFF282B36, 0xFF343848, 0xFF444A5E}, 12, light);
					sphere(vc, e, s * 3.3f * P, -9.6f * P, -1.25f * P, 0.75f * P, 1.15f * P, 0.35f * P, 6, 8, 0xFFFFA8C8, 0xFFFF78A8, light);
				}
			}
			case 5 -> { // Ведьмина шляпа — гладкий изогнутый конус + широкие круглые поля
				frustum(vc, e, 0, -8.0f * P, 0, 7.6f * P, -8.45f * P, 7.2f * P, 28, 0xFF221238, 0xFF381E5C, light);
				float[][] pts = {
					{0, -8.4f * P, 0}, {0.3f * P, -11.2f * P, 0.4f * P}, {1.2f * P, -14.2f * P, 1.4f * P},
					{2.4f * P, -16.8f * P, 2.8f * P}, {3.2f * P, -18.2f * P, 4.0f * P}
				};
				curvedTube(vc, e, pts, new float[]{4.3f * P, 3.1f * P, 2.0f * P, 0.9f * P, 0.1f * P},
					new int[]{0xFF2E184E, 0xFF3F206B, 0xFF562C8E, 0xFF7B3EC2, 0xFFB87BFF}, 16, light);
				torus(vc, e, 0, -9.1f * P, 0, 4.1f * P, 0.42f * P, 24, 8, 0xFFFFD84D, 0xFFA855F7, 0f, 0f, FULL_BRIGHT);
			}
			case 6 -> { // Рожки — гладкие изогнутые рога демона
				for (int s : new int[]{-1, 1}) {
					float[][] pts = {
						{s * 2.7f * P, -7.8f * P, -1.2f * P},
						{s * 3.8f * P, -9.6f * P, -1.8f * P},
						{s * 4.5f * P, -11.8f * P, -1.2f * P},
						{s * 3.8f * P, -13.6f * P, 0.0f * P}
					};
					curvedTube(vc, e, pts, new float[]{1.1f * P, 0.85f * P, 0.52f * P, 0.10f * P},
						new int[]{0xFF5A0E18, 0xFF9E1826, 0xFFE0323E, 0xFFFFC866}, 12, FULL_BRIGHT);
				}
			}
			case 7 -> { // Новогодняя шапка — мягкий колпак + сферический помпон
				torus(vc, e, 0, -8.5f * P, 0, 4.6f * P, 1.05f * P, 24, 10, 0xFFFFFFFF, 0xFFDCEBFF, 0f, 0f, light);
				float[][] pts = {
					{0, -8.8f * P, 0}, {0.4f * P, -11.5f * P, 0.5f * P}, {1.6f * P, -13.8f * P, 1.8f * P},
					{3.2f * P, -14.2f * P, 3.6f * P}, {4.0f * P, -11.8f * P, 4.8f * P}
				};
				curvedTube(vc, e, pts, new float[]{4.2f * P, 3.0f * P, 1.9f * P, 1.0f * P, 0.45f * P},
					new int[]{0xFFD92036, 0xFFE82B42, 0xFFC2182C, 0xFFE82B42, 0xFFD92036}, 14, light);
				sphere(vc, e, 4.2f * P, -11.1f * P, 5.1f * P, 1.35f * P, 1.35f * P, 1.35f * P, 8, 12, 0xFFFFFFFF, 0xFFD6E8FF, light);
			}
			case 8 -> { // Стеклянный шлем (Aero) — гладкий аква-пузырь с бликом
				sphere(vc, e, 0, -4.0f * P, 0, 5.9f * P, 5.9f * P, 5.9f * P, 14, 20, 0x62C8F4FF, 0x3838A8FF, FULL_BRIGHT);
				sphere(vc, e, -2.0f * P, -6.8f * P, -4.2f * P, 1.4f * P, 0.9f * P, 0.7f * P, 6, 8, 0xC8FFFFFF, 0x40FFFFFF, FULL_BRIGHT);
			}
			case 9 -> { // Облачко (Dreamcore) — мягкое парящее облако из сфер
				float bob = (float) Math.sin(time * 2.0f) * 0.5f * P;
				sphere(vc, e, 0, -12.6f * P + bob, 0, 3.4f * P, 2.4f * P, 2.8f * P, 10, 14, 0xFFFFFFFF, 0xFFDCE8FF, FULL_BRIGHT);
				sphere(vc, e, -2.8f * P, -11.9f * P + bob, 0.3f * P, 2.3f * P, 1.9f * P, 2.1f * P, 8, 12, 0xFFFFFFFF, 0xFFD4E2FF, FULL_BRIGHT);
				sphere(vc, e, 2.9f * P, -12.0f * P + bob, -0.2f * P, 2.5f * P, 2.0f * P, 2.2f * P, 8, 12, 0xFFFFFFFF, 0xFFD4E2FF, FULL_BRIGHT);
			}
			case 12 -> { // Оленьи рога — ветвистые гладкие рога + золотой бубенчик
				for (int s : new int[]{-1, 1}) {
					float[][] main = {{s * 2.4f * P, -8.0f * P, 0}, {s * 3.8f * P, -11.2f * P, 0.2f * P}, {s * 5.0f * P, -14.8f * P, -0.3f * P}};
					curvedTube(vc, e, main, new float[]{0.65f * P, 0.5f * P, 0.16f * P}, new int[]{0xFF6B4226, 0xFF8C5A36, 0xFFC29B6C}, 8, light);
					float[][] br = {{s * 3.8f * P, -11.2f * P, 0.2f * P}, {s * 6.2f * P, -12.6f * P, -0.4f * P}};
					curvedTube(vc, e, br, new float[]{0.42f * P, 0.14f * P}, new int[]{0xFF8C5A36, 0xFFC29B6C}, 8, light);
				}
				sphere(vc, e, 0, -9.2f * P, -4.4f * P, 0.85f * P, 0.85f * P, 0.85f * P, 8, 10, 0xFFFFEA70, 0xFFD99E20, FULL_BRIGHT);
			}
			case 13 -> { // Пульсар (Корона) — гладкая нейтронная звезда + два вращающихся световых кольца + джеты!
				float cy = -12.2f * P + (float) Math.sin(time * 3.0f) * 0.45f * P;
				sphere(vc, e, 0, cy, 0, 1.55f * P, 1.55f * P, 1.55f * P, 10, 14, 0xFFFFFFFF, 0xFF5CE1FF, FULL_BRIGHT);
				sphere(vc, e, 0, cy, 0, 2.5f * P, 2.5f * P, 2.5f * P, 8, 12, 0x557CE8FF, 0x254E7BFF, FULL_BRIGHT);
				torus(vc, e, 0, cy, 0, 5.2f * P, 0.34f * P, 28, 8, 0xFF5CE1FF, 0xFFA855F7, 0.42f, time * 1.4f, FULL_BRIGHT);
				torus(vc, e, 0, cy, 0, 4.1f * P, 0.26f * P, 24, 8, 0xFFFFFFFF, 0xFF38BDF8, -0.58f, -time * 2.0f, FULL_BRIGHT);
				frustum(vc, e, 0, cy, 0, 0.55f * P, cy - 6.0f * P, 0.08f * P, 10, 0xD086F4FF, 0x0086F4FF, FULL_BRIGHT);
				frustum(vc, e, 0, cy, 0, 0.55f * P, cy + 5.2f * P, 0.08f * P, 10, 0xD086F4FF, 0x0086F4FF, FULL_BRIGHT);
			}
			default -> { // Остальные (Телевизор, Лаг, Панама) — аккуратный гладкий обод/купол с сиянием
				int cA = hat == 14 ? 0xFFF2F8FF : (hat == 11 ? 0xFFF800DC : 0xFF788296);
				int cB = hat == 14 ? 0xFF245DAC : (hat == 11 ? 0xFF14101C : 0xFF3E4554);
				frustum(vc, e, 0, -8.1f * P, 0, 6.2f * P, -8.6f * P, 5.8f * P, 24, cB, cA, light);
				frustum(vc, e, 0, -8.6f * P, 0, 4.6f * P, -12.6f * P, 4.1f * P, 24, cA, cB, light);
				torus(vc, e, 0, -9.2f * P, 0, 4.65f * P, 0.35f * P, 24, 8, cB, cA, 0f, 0f, FULL_BRIGHT);
			}
		}
	}

	// =========================================================================
	// 2. SMOOTH SCULPTED NON-VOXEL 3D WINGS (ALL 13!)
	// =========================================================================

	public static void renderWingSide(MatrixStack matrices, VertexConsumer vc, int wings, int side,
	                                  float rootSweep, float rootLift, float midBend, float tipBend,
	                                  int light, float time) {
		int[] pal = wingPalette(wings);
		int cRoot = pal[0], cMid = pal[1], cTip = pal[2], cGlow = pal[3];
		int lt = (wings == 5 || wings == 6 || wings == 7 || wings == 8 || wings == 11 || wings == 12) ? FULL_BRIGHT : light;
		boolean butterfly = (wings == 3);
		boolean membrane = (wings == 2 || wings == 4);

		matrices.push();
		matrices.translate(side * 1.45f * P, 1.85f * P, 2.25f * P);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -rootSweep));
		matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -rootLift));
		Entry e = matrices.peek();

		if (butterfly) {
			// Smooth double-lobed iridescent butterfly wing!
			drawSmoothLobe(vc, e, side, 16, 15.5f * P, -7.8f * P, 2.8f * P, cRoot, cMid, cTip, cGlow, midBend, lt);
			drawSmoothLobe(vc, e, side, 14, 11.8f * P, 4.2f * P, 1.6f * P, cMid, cTip, cGlow, cRoot, tipBend, lt);
		} else {
			// Smooth articulated sweeping wing surface (16 curved ribs + glowing feather/energy membrane!)
			int segs = 16;
			float span = (wings == 12 || wings == 1 || wings == 4) ? 21.5f * P : 18.5f * P;
			float prevX = 0f, prevTopY = -1.2f * P, prevBotY = 2.8f * P, prevZ = 0f;
			for (int i = 1; i <= segs; i++) {
				float u = i / (float) segs;
				float arch = (float) Math.sin(u * Math.PI * 0.85f);
				float bendZ = (float) Math.sin(u * Math.PI * 0.5f) * (midBend * 0.035f * P) + u * u * (tipBend * 0.055f * P);
				float x = side * u * span;
				float topY = -1.2f * P - arch * 6.8f * P + u * u * 2.6f * P;
				float featherLen = (membrane ? (7.5f + 5.0f * (float) Math.sin(u * Math.PI * 2.5f)) : (10.5f * (float) Math.sin(Math.pow(u, 0.72) * Math.PI * 0.92f) + 2.5f)) * P;
				float botY = topY + featherLen;
				float z = bendZ + (float) Math.sin(time * 3.0f + u * 4.0f) * 0.35f * P;

				int cTop0 = lerpCol(cRoot, cMid, (i - 1) / (float) segs);
				int cTop1 = lerpCol(cRoot, cMid, u);
				int cBot0 = lerpCol(cMid, cTip, (i - 1) / (float) segs);
				int cBot1 = lerpCol(cMid, cTip, u);

				// Main silky wing blade (double-sided for clean visibility from front & back)
				quad(vc, e, prevX, prevTopY, prevZ, cTop0, prevX, prevBotY, prevZ + 0.5f * P, cBot0, x, botY, z + 0.5f * P, cBot1, x, topY, z, cTop1, 0, 0, -1, lt);
				quad(vc, e, prevX, prevTopY, prevZ, cTop0, x, topY, z, cTop1, x, botY, z + 0.5f * P, cBot1, prevX, prevBotY, prevZ + 0.5f * P, cBot0, 0, 0, 1, lt);

				// Sculpted glossy leading-edge spine tube
				float sp = (0.72f - u * 0.48f) * P;
				quad(vc, e, prevX, prevTopY - sp, prevZ - sp, cGlow, prevX, prevTopY + sp, prevZ + sp, cRoot, x, topY + sp, z + sp, cMid, x, topY - sp, z - sp, cGlow, 0, -1, 0, FULL_BRIGHT);

				// Secondary luminous trailing feather tips (every 2nd segment)
				if (!membrane && i >= 3 && (i % 2 == 0)) {
					float fx = x + side * 1.4f * P;
					float fy = botY + 3.2f * P * (1f - u * 0.4f);
					quad(vc, e, prevX, prevBotY - 0.8f * P, prevZ + 0.4f * P, cBot0, x, botY - 0.6f * P, z + 0.4f * P, cBot1, fx, fy, z + 1.1f * P, cGlow, prevX + side * 0.5f * P, fy * 0.92f, prevZ + 0.9f * P, cGlow, 0, 0, 1, FULL_BRIGHT);
				}

				prevX = x;
				prevTopY = topY;
				prevBotY = botY;
				prevZ = z;
			}
		}
		matrices.pop();
	}

	private static void drawSmoothLobe(VertexConsumer vc, Entry e, int side, int segs, float radX, float cy, float bend,
	                                   int cInner, int cMid, int cEdge, int cGlow, float flex, int light) {
		float cx = side * 1.0f * P;
		for (int i = 0; i < segs; i++) {
			float a0 = (float) (-Math.PI * 0.46 + (i / (float) segs) * Math.PI * 0.92);
			float a1 = (float) (-Math.PI * 0.46 + ((i + 1) / (float) segs) * Math.PI * 0.92);
			float x0 = cx + side * (float) Math.cos(a0) * radX;
			float y0 = cy + (float) Math.sin(a0) * radX * 0.72f;
			float x1 = cx + side * (float) Math.cos(a1) * radX;
			float y1 = cy + (float) Math.sin(a1) * radX * 0.72f;
			float z0 = (float) Math.cos(a0) * (bend + flex * 0.04f * P);
			float z1 = (float) Math.cos(a1) * (bend + flex * 0.04f * P);
			quad(vc, e, cx, cy, 0, cInner, x0, y0, z0, cEdge, x1, y1, z1, cGlow, cx, cy, 0, cMid, 0, 0, 1, light);
			quad(vc, e, cx, cy, 0, cInner, cx, cy, 0, cMid, x1, y1, z1, cGlow, x0, y0, z0, cEdge, 0, 0, -1, light);
		}
	}

	private static int[] wingPalette(int wings) {
		return switch (wings) {
			case 1 -> new int[]{0xFFFFF8E8, 0xFFE6F0FF, 0xFFFFFFFF, 0xFFFFE58F}; // Ангельские
			case 2 -> new int[]{0xFF3A0A14, 0xFF8C1428, 0xFFD92638, 0xFFFF6B4A}; // Демонические
			case 3 -> new int[]{0xFF38BDF8, 0xFFA855F7, 0xFFFF6BD6, 0xFFFFE878}; // Бабочка
			case 4 -> new int[]{0xFF1A1228, 0xFF4C2280, 0xFF9E42F5, 0xFFE88AFF}; // Драконьи
			case 5 -> new int[]{0xC8A8ECFF, 0xB85CE1FF, 0xD8E8FCFF, 0xFFFFFFFF}; // Ледяные
			case 6 -> new int[]{0xFFFFD84D, 0xFFFF7A1A, 0xFFE02424, 0xFFFFF4A8}; // Огненные
			case 7 -> new int[]{0x90C8F5FF, 0x7050C8FF, 0xB0FFFFFF, 0xE8FFFFFF}; // Стеклянные Aero
			case 8 -> new int[]{0xD8FFFFFF, 0xC8D8EAFF, 0xE8FFF0FA, 0xFFFFFFFF}; // Облачные Dreamcore
			case 11 -> new int[]{0xFF1A6E3A, 0xFF28A458, 0xFFE83244, 0xFFFFE156}; // Ёлочные
			case 12 -> new int[]{0xFF2E5BFF, 0xFF5CE1FF, 0xFFA855F7, 0xFFFFFFFF}; // Пульсарные
			case 13 -> new int[]{0xFFF4FAFF, 0xFF4284E0, 0xFF1D4ED8, 0xFFFFFFFF}; // Средиземноморье
			default -> new int[]{0xFF6B7894, 0xFFA2B2D0, 0xFFD8E4FF, 0xFFFFFFFF};
		};
	}

	// =========================================================================
	// 3. SMOOTH LUMINOUS ORBITAL AURAS (RIBBONS + GLOWING ORBS, NO VOXELS!)
	// =========================================================================

	public static void renderAura(VertexConsumer vc, Entry e, int aura, int density, int seed, int light, float time) {
		int[] cols = auraColors(aura);
		int c1 = cols[0], c2 = cols[1];

		// 1. Twin silky 3D energy ribbon rings orbiting smoothly around the player!
		int segs = 32;
		float rad = 11.5f * P;
		for (int ring = 0; ring < 2; ring++) {
			float dir = ring == 0 ? 1.0f : -1.25f;
			float tilt = ring == 0 ? 0.34f : -0.42f;
			float yBase = (ring == 0 ? 11.0f : 15.5f) * P;
			float ribH = (0.75f + 0.25f * density) * P;
			for (int i = 0; i < segs; i++) {
				float u0 = i / (float) segs;
				float u1 = (i + 1) / (float) segs;
				float a0 = (float) (u0 * Math.PI * 2.0) + time * 1.4f * dir;
				float a1 = (float) (u1 * Math.PI * 2.0) + time * 1.4f * dir;
				float wave0 = (float) Math.sin(u0 * Math.PI * 2.0) * 4.0f * P * tilt;
				float wave1 = (float) Math.sin(u1 * Math.PI * 2.0) * 4.0f * P * tilt;
				float x0 = (float) Math.cos(a0) * rad, z0 = (float) Math.sin(a0) * rad;
				float x1 = (float) Math.cos(a1) * rad, z1 = (float) Math.sin(a1) * rad;
				float alphaWave = 0.28f + 0.52f * (float) (0.5 + 0.5 * Math.sin(a0 * 2.0 - time * 3.0));
				int ca = withAlpha(lerpCol(c1, c2, (float) (0.5 + 0.5 * Math.sin(a0))), Math.round(alphaWave * 210));
				int cb = withAlpha(lerpCol(c1, c2, (float) (0.5 + 0.5 * Math.sin(a1))), Math.round(alphaWave * 210));
				quad(vc, e,
					x0, yBase + wave0 - ribH, z0, ca,
					x0, yBase + wave0 + ribH, z0, withAlpha(ca, 24),
					x1, yBase + wave1 + ribH, z1, withAlpha(cb, 24),
					x1, yBase + wave1 - ribH, z1, cb,
					0, 1, 0, FULL_BRIGHT);
			}
		}

		// 2. Smooth floating luminous orbs & star motes rising around the player
		int count = 6 + density * 5;
		for (int i = 0; i < count; i++) {
			float phase = (time * 0.34f + i / (float) count + (seed & 15) * 0.06f) % 1.0f;
			float ang = time * (i % 2 == 0 ? 1.15f : -0.95f) + i * 2.39996f;
			float r = (8.5f + (i % 3) * 2.2f) * P;
			float px = (float) Math.cos(ang) * r;
			float pz = (float) Math.sin(ang) * r;
			float py = (22.0f - phase * 28.0f) * P;
			float fade = (float) Math.sin(phase * Math.PI);
			float sz = (0.62f + 0.35f * fade) * P;
			int col = withAlpha(i % 2 == 0 ? c1 : c2, Math.round(fade * 230));
			sphere(vc, e, px, py, pz, sz, sz, sz, 5, 8, 0xFFFFFFFF, col, FULL_BRIGHT);
		}
	}

	private static int withAlpha(int argb, int a) {
		return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0x00FFFFFF);
	}

	private static int[] auraColors(int aura) {
		return switch (aura) {
			case 1 -> new int[]{0xFFFF4D7D, 0xFFFF9EC0}; // Сердца
			case 2 -> new int[]{0xFFFFB830, 0xFFFF451A}; // Пламя
			case 3 -> new int[]{0xFFA855F7, 0xFF6366F1}; // Магия
			case 4 -> new int[]{0xFFD8F6FF, 0xFF68CCFF}; // Снежинки
			case 5 -> new int[]{0xFFFFF08A, 0xFFFFC93C}; // Звёзды
			case 6 -> new int[]{0xFF4CD97B, 0xFF38BDF8}; // Ноты
			case 7 -> new int[]{0xFF38F2FF, 0xFF1D8CE0}; // Души
			case 8 -> new int[]{0xFFFFB7D5, 0xFFFF7EB6}; // Вишня
			case 9 -> new int[]{0xFF88ECFF, 0xFFE8FAFF}; // Пузыри
			case 10 -> new int[]{0xFFFFF0FA, 0xFFB8D4FF}; // Блёстки Dreamcore
			case 13 -> new int[]{0xFFFF527A, 0xFFFFE156}; // Фейерверк
			case 14 -> new int[]{0xFF5CE1FF, 0xFFA855F7}; // Пульсар
			case 15 -> new int[]{0xFFE6F4FF, 0xFF2563EB}; // Израиль
			default -> new int[]{0xFF7C9CFF, 0xFFB57BFF};
		};
	}
}
