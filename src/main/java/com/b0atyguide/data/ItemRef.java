// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** An item a step asks for, with every id that would satisfy it. */
public class ItemRef
{
	private String name;
	private List<Integer> ids;
	private int count;

	public String getName()
	{
		return name;
	}

	public List<Integer> getIds()
	{
		return ids == null ? Collections.emptyList() : ids;
	}

	public boolean isResolved()
	{
		return !getIds().isEmpty();
	}

	/** How many the step asks for; 1 when the guide does not say. */
	public int getCount()
	{
		return count < 1 ? 1 : count;
	}

	/** Whether the step gives a number, rather than leaving {@link #getCount} to assume one. */
	boolean hasCount()
	{
		return count > 0;
	}
}
