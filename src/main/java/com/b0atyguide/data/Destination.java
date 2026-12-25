// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** Where a step sends the player. */
public class Destination
{
	private String name;
	private List<List<Integer>> points;
	private List<String> kinds;
	private boolean ambiguous;
	private String source;

	public String getName()
	{
		return name;
	}

	public List<List<Integer>> getPoints()
	{
		return points == null ? Collections.emptyList() : points;
	}

	public List<String> getKinds()
	{
		return kinds == null ? Collections.emptyList() : kinds;
	}

	/** True when the name maps to several places, e.g. an Amulet of Glory. */
	public boolean isAmbiguous()
	{
		return ambiguous;
	}

	public String getSource()
	{
		return source;
	}
}
