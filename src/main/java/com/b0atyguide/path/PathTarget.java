// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import net.runelite.api.CollisionDataFlag;

/** The scene tiles occupied by a destination, and how the player reaches it. */
public final class PathTarget
{
	private final int minX;
	private final int minY;
	private final int maxX;
	private final int maxY;
	private final boolean interaction;
	private final boolean wall;

	private PathTarget(int minX, int minY, int maxX, int maxY,
		boolean interaction, boolean wall)
	{
		this.minX = minX;
		this.minY = minY;
		this.maxX = maxX;
		this.maxY = maxY;
		this.interaction = interaction;
		this.wall = wall;
	}

	/** A travel coordinate which must itself be reached. */
	public static PathTarget tile(int x, int y)
	{
		return new PathTarget(x, y, x, y, false, false);
	}

	/** Inclusive, already rotated scene bounds of a loaded object or NPC. */
	public static PathTarget object(int minX, int minY, int maxX, int maxY)
	{
		return new PathTarget(minX, minY, maxX, maxY, true, false);
	}

	/** A wall is itself the thing to click, so its own blocked edge is allowed for interaction. */
	public static PathTarget wall(int x, int y)
	{
		return new PathTarget(x, y, x, y, true, true);
	}

	/** Legacy point targets have no size evidence; only their own tile is known. */
	static PathTarget location(int[][] flags, int x, int y)
	{
		return flags != null && x >= 0 && x < flags.length && flags[x] != null
			&& y >= 0 && y < flags[x].length
			&& (flags[x][y] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0
			? object(x, y, x, y) : tile(x, y);
	}

	boolean isValid()
	{
		return minX >= 0 && minY >= 0 && maxX >= minX && maxY >= minY
			&& maxX < PathFinder.SCENE && maxY < PathFinder.SCENE;
	}

	/** A legal place to stand and interact, without crossing a wall at the final edge. */
	boolean reached(int[][] flags, int x, int y)
	{
		if (!interaction)
		{
			return x == minX && y == minY;
		}
		if (x < 0 || y < 0 || x >= PathFinder.SCENE || y >= PathFinder.SCENE
			|| (flags[x][y] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0)
		{
			return false;
		}
		if (x >= minX && x <= maxX && y >= minY && y <= maxY)
		{
			// Floor decorations and NPCs can occupy otherwise walkable ground.
			return true;
		}
		int edge;
		int reverse;
		int targetX = x;
		int targetY = y;
		if (y >= minY && y <= maxY && x == minX - 1)
		{
			targetX = minX;
			edge = CollisionDataFlag.BLOCK_MOVEMENT_EAST;
			reverse = CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		}
		else if (y >= minY && y <= maxY && x == maxX + 1)
		{
			targetX = maxX;
			edge = CollisionDataFlag.BLOCK_MOVEMENT_WEST;
			reverse = CollisionDataFlag.BLOCK_MOVEMENT_EAST;
		}
		else if (x >= minX && x <= maxX && y == minY - 1)
		{
			targetY = minY;
			edge = CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
			reverse = CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
		}
		else if (x >= minX && x <= maxX && y == maxY + 1)
		{
			targetY = maxY;
			edge = CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
			reverse = CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
		}
		else
		{
			return false;
		}
		return wall || ((flags[x][y] & edge) == 0
			&& (flags[targetX][targetY] & reverse) == 0);
	}

	/** Squared distance to the occupied rectangle, for an honest partial path. */
	int gap(int x, int y)
	{
		final int dx = Math.max(0, Math.max(minX - x, x - maxX));
		final int dy = Math.max(0, Math.max(minY - y, y - maxY));
		return dx * dx + dy * dy;
	}

	/** Size evidence visible in diagnostics, so a live report identifies the goal. */
	public String describe()
	{
		return (maxX - minX + 1) + "x" + (maxY - minY + 1)
			+ (interaction ? (wall ? " wall" : " interaction") : " tile");
	}
}
