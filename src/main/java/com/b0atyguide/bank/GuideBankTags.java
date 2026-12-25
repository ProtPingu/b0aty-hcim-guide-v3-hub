// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Guide;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.Step;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.banktags.TagManager;

/**
 * Makes each bank's withdraw list searchable in game: type {@code bank150} in the bank and the items that bank
 * needs are what you see.
 */
@Slf4j
@Singleton
public class GuideBankTags
{
	private static final String PREFIX = "bank";

	@Inject
	private TagManager tagManager;

	private final List<String> registered = new ArrayList<>();
	private volatile GuideBankSearch search = new GuideBankSearch(null);

	/** Native bank-search callback; the published snapshot is safe across threads. */
	public void filterSearch(int[] integers, int integerSize, Object[] objects, int objectSize)
	{
		search.filter(integers, integerSize, objects, objectSize);
	}

	public void register(Guide guide)
	{
		clear();
		if (guide == null)
		{
			return;
		}

		search = new GuideBankSearch(guide);

		// Six banks are split across two sections -- a continuation repeats the previous bank's number by design
		// -- so the ids are gathered per tag name first.
		final Map<String, Set<Integer>> byName = new LinkedHashMap<>();
		for (Section section : guide.getSections())
		{
			final Set<Integer> ids = itemIds(section);
			if (ids.isEmpty())
			{
				continue;
			}
			for (String name : tagNamesFor(section))
			{
				byName.computeIfAbsent(name, key -> new LinkedHashSet<>()).addAll(ids);
			}
		}

		for (Map.Entry<String, Set<Integer>> entry : byName.entrySet())
		{
			// A snapshot, not a live view: the guide is replaced wholesale on reload, and a tag still holding the
			// old Section would quietly describe a bank that no longer exists.
			final Set<Integer> snapshot = Collections.unmodifiableSet(entry.getValue());
			tagManager.registerTag(entry.getKey(), snapshot::contains);
			registered.add(entry.getKey());
		}
		log.debug("registered {} bank tags", registered.size());
	}

	public void clear()
	{
		for (String name : registered)
		{
			tagManager.unregisterTag(name);
		}
		registered.clear();
		search = new GuideBankSearch(null);
	}

	public List<String> registeredTags()
	{
		return Collections.unmodifiableList(registered);
	}

	/** "bank39a" for Bank 39A. */
	public static String tagFor(Section section)
	{
		final Integer number = section.getBankNumber();
		if (number == null)
		{
			return null;
		}
		final String suffix = section.getBankSuffix();
		return (PREFIX + number + (suffix == null ? "" : suffix)).toLowerCase(Locale.ROOT);
	}

	/** Every spelling of a bank's tag a player might type. */
	public static List<String> tagNamesFor(Section section)
	{
		final String compact = tagFor(section);
		if (compact == null)
		{
			return Collections.emptyList();
		}
		final String spaced = PREFIX + " " + compact.substring(PREFIX.length());
		return Arrays.asList(compact, spaced);
	}

	/** Only items the guide explicitly asks to withdraw at this bank. */
	public static Set<Integer> itemIds(Section section)
	{
		final Set<Integer> ids = new LinkedHashSet<>();
		for (Step step : section.getSteps())
		{
			// Later pickups and purchases are not supplies to bring from storage.
			if (!step.isWithdraw())
			{
				continue;
			}
			for (ItemRef item : step.getItems())
			{
				ids.addAll(item.getIds());
			}
		}
		return ids;
	}
}
