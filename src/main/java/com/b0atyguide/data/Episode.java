// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** One of the guide's videos, and the banks it covers. */
public class Episode
{
	private int ordinal;
	private String title;
	private List<String> videoIds;
	private List<String> sectionIds;

	public int getOrdinal()
	{
		return ordinal;
	}

	public String getTitle()
	{
		return title;
	}

	public List<String> getVideoIds()
	{
		return videoIds == null ? Collections.emptyList() : videoIds;
	}

	public List<String> getSectionIds()
	{
		return sectionIds == null ? Collections.emptyList() : sectionIds;
	}
}
