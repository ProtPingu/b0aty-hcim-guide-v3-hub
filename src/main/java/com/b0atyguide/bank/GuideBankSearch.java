// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.data.Guide;
import com.b0atyguide.data.Section;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Native bank filtering over a guide snapshot, without touching saved item tags. */
public final class GuideBankSearch
{
	private static final Pattern QUERY = Pattern.compile("bank\\s*#?\\s*([0-9]+[a-z]?)", Pattern.CASE_INSENSITIVE);
	private final Map<String, Set<Integer>> items = new HashMap<>();
	// Bank search calls once per item. Resolve the query once, on the client thread.
	private String lastQuery;
	private Set<Integer> lastItems;

	public GuideBankSearch(Guide guide)
	{
		if (guide == null) { return; }
		for (Section section : guide.getSections())
		{
			String name = GuideBankTags.tagFor(section);
			if (name != null)
			{
				items.computeIfAbsent(name, key -> new HashSet<>()).addAll(GuideBankTags.itemIds(section));
			}
		}
	}

	/** Null means an unrelated query, which must keep the existing search result. */
	public Boolean matches(String query, int itemId)
	{
		if (query == null) { return null; }
		if (!query.equals(lastQuery))
		{
			lastQuery = query;
			Matcher match = QUERY.matcher(query.trim());
			lastItems = match.matches()
				? items.get("bank" + match.group(1).toLowerCase(Locale.ROOT)) : null;
		}
		return lastItems == null ? null : lastItems.contains(itemId);
	}

	/** The native bankSearchFilter stack contract: result, item id; query string. */
	public void filter(int[] integers, int integerSize, Object[] objects, int objectSize)
	{
		if (integers == null || objects == null || integerSize < 2 || integerSize > integers.length
			|| objectSize < 1 || objectSize > objects.length || !(objects[objectSize - 1] instanceof String))
		{
			return;
		}
		// Layout plugins use -1 as a draggable empty slot, not a bank item.
		if (integers[integerSize - 1] < 0) { return; }
		Boolean match = matches((String) objects[objectSize - 1], integers[integerSize - 1]);
		if (match != null)
		{
			integers[integerSize - 2] = match ? 1 : 0;
		}
	}
}
