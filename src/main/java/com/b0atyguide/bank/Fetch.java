// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.data.Bring;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.progress.HeldItems;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Something the step cannot be done without that is not on the player. */
public final class Fetch
{
	/** Dramen and Lunar. */
	static final List<Integer> STAVES = Collections.unmodifiableList(java.util.Arrays.asList(772, 9084));

	private final String name;
	private final List<Integer> ids;
	private final int count;

	private Fetch(String name, List<Integer> ids, int count)
	{
		this.name = name;
		this.ids = ids;
		this.count = count;
	}

	public List<Integer> getIds() { return ids; }

	/** "2 x Bucket of milk". */
	public String getName() { return count > 1 ? count + " x " + name : name; }

	/** For the bank slot. */
	String getWord() { return count > 1 ? "Take " + count : "Take"; }

	/**
	 * What the quest asks for is only listed where the bank is known to hold it: much of it is found along the
	 * way.
	 */
	static List<Fetch> of(Step step, QuestHelperSteps.Instruction quest, Map<Integer, Integer> carried,
		Map<Integer, Integer> banked)
	{
		final List<Fetch> wanted = new ArrayList<>();
		for (Bring item : step.getBring())
		{
			if (HeldItems.heldCount(item, carried) < 1) { wanted.add(new Fetch(item.getName(), item.getIds(), 1)); }
		}
		if (quest == null || banked == null) { return wanted; }
		for (QuestHelperSteps.Need need : quest.getItems())
		{
			final int missing = need.getCount() - total(need.getIds(), carried);
			final boolean listed = step.getBring().stream().map(ItemRef::getIds)
				.anyMatch(ids -> !Collections.disjoint(ids, need.getIds()))
				|| wanted.stream().anyMatch(other -> !Collections.disjoint(other.ids, need.getIds()));
			if (missing > 0 && !listed && total(need.getIds(), banked) > 0)
			{
				wanted.add(new Fetch(need.getName(), need.getIds(), missing));
			}
		}
		return wanted;
	}

	private static int total(Collection<Integer> ids, Map<Integer, Integer> held)
	{
		long sum = 0;
		for (Integer id : ids) { sum += held.getOrDefault(id, 0); }
		return (int) Math.min(Integer.MAX_VALUE, sum);
	}

	/** What is in the bag and has to be on: "Ghostspeak amulet", or null. */
	static String toPutOn(Step step, Map<Integer, Integer> inventory, Map<Integer, Integer> worn)
	{
		final List<String> names = new ArrayList<>();
		for (Bring item : step.getBring())
		{
			if (item.isWear() && HeldItems.heldCount(item, worn) < 1 && HeldItems.heldCount(item, inventory) > 0)
			{
				names.add(item.getName());
			}
		}
		for (ItemRef item : step.getPutOn())
		{
			if (HeldItems.heldCount(item, worn) < 1 && HeldItems.heldCount(item, inventory) > 0) { names.add(item.getName()); }
		}
		// The ring only listens to somebody wielding the staff.
		if (step.getFairyRing() != null && STAVES.stream().anyMatch(inventory::containsKey)
			&& STAVES.stream().noneMatch(worn::containsKey))
		{
			names.add("Dramen staff");
		}
		return names.isEmpty() ? null : String.join(", ", names);
	}
}
