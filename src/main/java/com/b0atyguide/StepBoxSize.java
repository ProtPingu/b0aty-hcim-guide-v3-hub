// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide;

/** How much of the game the step box may cover. */
public enum StepBoxSize
{
	SMALL("Small", 160, 230),
	LARGE("Large", 220, 340);

	private final String name;
	private final int least;
	private final int most;

	StepBoxSize(String name, int least, int most)
	{
		this.name = name;
		this.least = least;
		this.most = most;
	}

	public int getLeast() { return least; }

	public int getMost() { return most; }

	@Override
	public String toString() { return name; }
}
