// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

/** A bracketed marker on a step -- "[Restless Ghost]", "[Lumbridge Easy Diary]". */
public class Tag
{
	private String tag;
	private String quest;
	private String constant;
	private String via;
	private boolean diary;

	public String getTag()
	{
		return tag;
	}

	/** RuneLite Quest display name, or null when the tag is not a quest. */
	public String getQuest()
	{
		return quest;
	}

	/** RuneLite Quest enum constant, e.g. THE_RESTLESS_GHOST. */
	public String getConstant()
	{
		return constant;
	}

	public String getVia()
	{
		return via;
	}

	public boolean isDiary()
	{
		return diary;
	}
}
