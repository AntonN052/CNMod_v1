package com.example.client.etherwarp;

/**
 * Integer block position. Deliberately independent of Minecraft classes so the
 * planner can be compiled and tested without the game.
 */
public record Pos(int x, int y, int z) {
	public Pos offset(int dx, int dy, int dz) {
		return new Pos(x + dx, y + dy, z + dz);
	}

	@Override
	public String toString() {
		return x + " " + y + " " + z;
	}
}
