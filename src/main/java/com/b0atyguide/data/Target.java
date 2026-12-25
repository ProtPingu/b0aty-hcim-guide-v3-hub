// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** What a step points at. */
public class Target
{
	public static final String KIND_NPC = "npc";
	public static final String KIND_OBJECT = "object";
	public static final String KIND_ITEM = "item";
	public static final String KIND_PLACE = "place";

	private String name;
	private List<String> names;
	private String kind;
	private String wikiPage;
	private String confidence;
	private List<Integer> ids;
	private List<List<Integer>> points;
	private boolean scattered;

	public String getName()
	{
		return name;
	}

	/** Every name this target may match in the scene. */
	public List<String> getNames()
	{
		return names == null || names.isEmpty()
			? Collections.singletonList(name)
			: names;
	}

	public String getKind()
	{
		return kind;
	}

	public String getWikiPage()
	{
		return wikiPage;
	}

	public String getConfidence()
	{
		return confidence;
	}

	public List<Integer> getIds()
	{
		return ids == null ? Collections.emptyList() : ids;
	}

	public List<List<Integer>> getPoints()
	{
		return points == null ? Collections.emptyList() : points;
	}

	/** Whether the coordinates disagree about where this is. */
	public boolean isScattered()
	{
		return scattered;
	}

	public boolean isWikiBacked()
	{
		return "linked".equals(confidence)
			|| "wiki-exact".equals(confidence)
			|| "wiki-redirect".equals(confidence)
			|| "manual".equals(confidence);
	}

	public boolean isHighlightable()
	{
		return KIND_NPC.equals(kind) || KIND_OBJECT.equals(kind);
	}
}
