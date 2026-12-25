// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A bank in the guide -- one heading and the steps under it. */
public class Section
{
	private String id;
	private String slug;
	private int ordinal;
	private String title;
	private Integer bankNumber;
	private String bankSuffix;
	private Integer episodeOrdinal;
	private String continuationOf;
	private List<String> imageUrls;
	private List<Step> steps;

	public String getId()
	{
		return id;
	}

	public String getSlug()
	{
		return slug;
	}

	public int getOrdinal()
	{
		return ordinal;
	}

	public String getTitle()
	{
		return title;
	}

	public Integer getBankNumber()
	{
		return bankNumber;
	}

	public String getBankSuffix()
	{
		return bankSuffix;
	}

	public Integer getEpisodeOrdinal()
	{
		return episodeOrdinal;
	}

	public String getContinuationOf()
	{
		return continuationOf;
	}

	public boolean isContinuation()
	{
		return continuationOf != null;
	}

	/** Take another section's steps and pictures as the rest of this bank. */
	void absorb(Section rest)
	{
		final List<Step> mine = new ArrayList<>(getSteps());
		int position = mine.isEmpty() ? 0 : mine.get(mine.size() - 1).getOrdinal() + 1;
		for (Step step : rest.getSteps())
		{
			step.renumber(position++);
			mine.add(step);
		}
		steps = mine;

		if (!rest.getImageUrls().isEmpty())
		{
			final List<String> pictures = new ArrayList<>(getImageUrls());
			pictures.addAll(rest.getImageUrls());
			imageUrls = pictures;
		}
	}

	public List<String> getImageUrls()
	{
		return imageUrls == null ? Collections.emptyList() : imageUrls;
	}

	public List<Step> getSteps()
	{
		return steps == null ? Collections.emptyList() : steps;
	}

	/** "Bank 39A" for a numbered bank, otherwise the section's own title. */
	public String getDisplayLabel()
	{
		if (bankNumber == null)
		{
			return title;
		}
		return "Bank " + bankNumber + (bankSuffix == null ? "" : bankSuffix);
	}
}
