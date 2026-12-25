// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

/** Something to make in a menu. */
public final class Make extends ItemRef
{
	private int level;

	/** The Crafting level it takes, where the best one the player can make is wanted; otherwise 0. */
	public int getLevel() { return level; }
}
