// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Make;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.progress.HeldItems;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** What to pick in "What would you like to make?", at an anvil or at a furnace. */
final class MakeMenu
{
	/** Items by id, and the names to go by where the menu does not say which item it shows. */
	static final class Wanted
	{
		private final Set<Integer> ids = new HashSet<>();
		private final Set<String> names = new HashSet<>();

		boolean isEmpty() { return ids.isEmpty(); }

		boolean has(int itemId) { return ids.contains(itemId); }

		private void add(String name, List<Integer> itemIds)
		{
			ids.addAll(itemIds);
			if (name != null) { names.add(name); }
		}

		/** The only line that names something wanted, or -1. */
		int only(List<String> lines)
		{
			int found = -1;
			for (int i = 0; i < lines.size(); i++)
			{
				final String line = lines.get(i);
				if (line == null || names.stream().noneMatch(name -> names(line, name))) { continue; }
				if (found >= 0) { return -1; }
				found = i;
			}
			return found;
		}

		private static boolean names(String line, String name)
		{
			return Pattern.compile("(?<![\\p{L}])" + Pattern.quote(name) + "s?(?![\\p{L}]| ?\\()",
				Pattern.CASE_INSENSITIVE).matcher(line).find();
		}
	}

	private MakeMenu()
	{
	}

	/** @param crafting the player's Crafting level as it is now, boosts and all */
	static Wanted wanted(Step step, Map<Integer, Integer> carried, int crafting)
	{
		final Wanted wanted = new Wanted();
		if (step == null) { return wanted; }
		final int best = step.getMakes().stream().mapToInt(Make::getLevel)
			.filter(level -> level <= crafting).max().orElse(0);
		for (Make make : step.getMakes())
		{
			if (make.getLevel() == 0 || make.getLevel() == best) { wanted.add(make.getName(), make.getIds()); }
		}
		if (step.getItemGoal() != null) { stillShort(wanted, step.getItemGoal().getHave(), carried); }
		if (step.getDoneWhen() != null) { stillShort(wanted, step.getDoneWhen().getHave(), carried); }
		if (step.getInventoryAction() != null && step.getInventoryAction().getProduced() != null)
		{
			final ItemRef produced = step.getInventoryAction().getProduced();
			wanted.add(produced.getName(), produced.getIds());
		}
		for (QuestHelperSteps.Need need : step.getQuestStopItems()) { wanted.add(need.getName(), need.getIds()); }
		return wanted;
	}

	private static void stillShort(Wanted wanted, List<ItemRef> items, Map<Integer, Integer> carried)
	{
		for (ItemRef item : items)
		{
			if (HeldItems.heldCount(item, carried) < item.getCount()) { wanted.add(item.getName(), item.getIds()); }
		}
	}
}
