package com.example.client.overlay;

import java.util.Arrays;

/**
 * Builds wireframe shapes as plain vertex data, with no Minecraft dependencies (so it can be tested with javac).
 *
 * <p>A "wire" is drawn as a thin solid prism, because the 26.2 filled-quad pipeline is the only world-drawing
 * path that has been confirmed from the Fabric docs. Every quad is written twice, once in each winding, so
 * it shows regardless of which way the pipeline culls back faces.
 *
 * <p>Data layout: {@link #STRIDE} floats per vertex ({@code x y z r g b a}), four vertices per quad,
 * all positions in world coordinates.
 */
public final class WireModel {
	public static final int STRIDE = 7;

	/** Block outlines are drawn this much larger than the block so they never sit exactly on its faces. */
	private static final double BLOCK_PADDING = 0.002;

	private float[] data = new float[4096];
	private int size;

	private float red = 1f;
	private float green = 1f;
	private float blue = 1f;
	private float alpha = 1f;

	public WireModel color(float red, float green, float blue, float alpha) {
		this.red = red;
		this.green = green;
		this.blue = blue;
		this.alpha = alpha;
		return this;
	}

	public int vertexCount() {
		return size / STRIDE;
	}

	/** A copy of the vertex data, safe to hand to another thread. */
	public float[] toArray() {
		return Arrays.copyOf(data, size);
	}

	// ---------------------------------------------------------------- shapes

	/** The 12 edges of the block at (x, y, z), each as a thin prism. */
	public WireModel blockOutline(int x, int y, int z, double halfThickness) {
		double x0 = x - BLOCK_PADDING;
		double y0 = y - BLOCK_PADDING;
		double z0 = z - BLOCK_PADDING;
		double x1 = x + 1 + BLOCK_PADDING;
		double y1 = y + 1 + BLOCK_PADDING;
		double z1 = z + 1 + BLOCK_PADDING;
		double h = halfThickness;

		double[] ys = {y0, y1};
		double[] zs = {z0, z1};
		double[] xs = {x0, x1};

		for (double ey : ys) {
			for (double ez : zs) {
				box(x0 - h, ey - h, ez - h, x1 + h, ey + h, ez + h); // edges along X
			}
		}
		for (double ex : xs) {
			for (double ez : zs) {
				box(ex - h, y0 - h, ez - h, ex + h, y1 + h, ez + h); // edges along Y
			}
		}
		for (double ex : xs) {
			for (double ey : ys) {
				box(ex - h, ey - h, z0 - h, ex + h, ey + h, z1 + h); // edges along Z
			}
		}
		return this;
	}

	/** A straight line from P to Q, drawn as a thin square prism with the given half thickness. */
	public WireModel segment(double px, double py, double pz, double qx, double qy, double qz, double halfThickness) {
		double ux = qx - px;
		double uy = qy - py;
		double uz = qz - pz;
		double length = Math.sqrt(ux * ux + uy * uy + uz * uz);
		if (length < 1e-9) {
			return this;
		}
		ux /= length;
		uy /= length;
		uz /= length;

		// Any vector that is not parallel to the line, to build two perpendicular directions from.
		double hx = 0;
		double hy = 1;
		double hz = 0;
		if (Math.abs(uy) > 0.9) {
			hx = 1;
			hy = 0;
		}

		// v = normalize(u x helper), w = u x v: together with u they form an orthonormal frame.
		double vx = uy * hz - uz * hy;
		double vy = uz * hx - ux * hz;
		double vz = ux * hy - uy * hx;
		double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
		vx /= vl;
		vy /= vl;
		vz /= vl;
		double wx = uy * vz - uz * vy;
		double wy = uz * vx - ux * vz;
		double wz = ux * vy - uy * vx;

		double h = halfThickness;
		// Corner offsets around the line, in cyclic order.
		double[][] corner = new double[4][3];
		int[][] signs = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
		for (int i = 0; i < 4; i++) {
			corner[i][0] = (vx * signs[i][0] + wx * signs[i][1]) * h;
			corner[i][1] = (vy * signs[i][0] + wy * signs[i][1]) * h;
			corner[i][2] = (vz * signs[i][0] + wz * signs[i][1]) * h;
		}

		for (int i = 0; i < 4; i++) {
			int j = (i + 1) % 4;
			quad(px + corner[i][0], py + corner[i][1], pz + corner[i][2],
					px + corner[j][0], py + corner[j][1], pz + corner[j][2],
					qx + corner[j][0], qy + corner[j][1], qz + corner[j][2],
					qx + corner[i][0], qy + corner[i][1], qz + corner[i][2]);
		}
		quad(px + corner[0][0], py + corner[0][1], pz + corner[0][2],
				px + corner[1][0], py + corner[1][1], pz + corner[1][2],
				px + corner[2][0], py + corner[2][1], pz + corner[2][2],
				px + corner[3][0], py + corner[3][1], pz + corner[3][2]);
		quad(qx + corner[0][0], qy + corner[0][1], qz + corner[0][2],
				qx + corner[1][0], qy + corner[1][1], qz + corner[1][2],
				qx + corner[2][0], qy + corner[2][1], qz + corner[2][2],
				qx + corner[3][0], qy + corner[3][1], qz + corner[3][2]);
		return this;
	}

	// ---------------------------------------------------------------- building blocks

	/** A solid axis-aligned box: six faces. */
	private void box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		quad(minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ); // -x
		quad(maxX, minY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, maxX, minY, maxZ); // +x
		quad(minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ); // -y
		quad(minX, maxY, minZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ); // +y
		quad(minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, minY, minZ); // -z
		quad(minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ); // +z
	}

	/** One quad (four corners in cyclic order), written in both windings. */
	private void quad(double x1, double y1, double z1, double x2, double y2, double z2,
			double x3, double y3, double z3, double x4, double y4, double z4) {
		vertex(x1, y1, z1);
		vertex(x2, y2, z2);
		vertex(x3, y3, z3);
		vertex(x4, y4, z4);
		vertex(x4, y4, z4);
		vertex(x3, y3, z3);
		vertex(x2, y2, z2);
		vertex(x1, y1, z1);
	}

	private void vertex(double x, double y, double z) {
		if (size + STRIDE > data.length) {
			data = Arrays.copyOf(data, data.length * 2);
		}
		data[size++] = (float) x;
		data[size++] = (float) y;
		data[size++] = (float) z;
		data[size++] = red;
		data[size++] = green;
		data[size++] = blue;
		data[size++] = alpha;
	}
}
