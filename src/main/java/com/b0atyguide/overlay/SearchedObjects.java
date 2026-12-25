// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import java.util.HashSet;
import java.util.Set;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;

/** Which of several identical objects the player has already tried. */
@Singleton
public class SearchedObjects
{
	private final Set<WorldPoint> tried = new HashSet<>();

	/** Remember that this tile has been tried. */
	public void searched(WorldPoint at)
	{
		if (at != null)
		{
			tried.add(at);
		}
	}

	public boolean isSearched(WorldPoint at)
	{
		return at != null && tried.contains(at);
	}

	public boolean isEmpty()
	{
		return tried.isEmpty();
	}

	/** Forget everything. */
	public void clear()
	{
		tried.clear();
	}
}
