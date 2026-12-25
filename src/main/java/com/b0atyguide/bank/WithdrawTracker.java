// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.data.Guide;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.progress.HeldItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;

/** Which of the current bank's withdraw list the player is not carrying. */
@Singleton
public class WithdrawTracker
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	private final List<ItemRef> missing = new ArrayList<>();
	private final Set<Integer> missingIds = new LinkedHashSet<>();

	private final Set<Integer> teleportIds = new LinkedHashSet<>();
	private String sectionId;

	private volatile Map<Integer, Integer> carried = Collections.emptyMap();

	private final List<String> unidentified = new ArrayList<>();

	private final List<String> questItems = new ArrayList<>();
	private final Set<Integer> questIds = new LinkedHashSet<>();

	private final Set<Integer> keepIds = new LinkedHashSet<>();
	private final SectionIndex sections = new SectionIndex();
	private final AtomicLong generation = new AtomicLong();

	/** Requirements from the current bank that are not carried. */
	public List<ItemRef> getMissing()
	{
		return Collections.unmodifiableList(missing);
	}

	/** Every id that would satisfy something still missing. */
	public Set<Integer> getMissingIds()
	{
		return Collections.unmodifiableSet(missingIds);
	}

	public boolean isMissing(int itemId)
	{
		return missingIds.contains(itemId) || questIds.contains(itemId);
	}

	/** Every id a quest named in this bank still wants. */
	public Set<Integer> getQuestIds()
	{
		return Collections.unmodifiableSet(questIds);
	}

	/** Items not to call unneeded, whatever the bank's own list leaves out. */
	public Set<Integer> getKeepIds()
	{
		return Collections.unmodifiableSet(keepIds);
	}

	/** Whether this item is the one the current step says to travel with. */
	public boolean isTeleport(int itemId)
	{
		return teleportIds.contains(itemId);
	}

	public void clear()
	{
		final long expected = generation.incrementAndGet();
		carried = Collections.emptyMap();
		clientThread.invokeLater(() ->
		{
			if (expected != generation.get()) { return; }
			clearRequirements();
			sections.clear();
		});
	}

	private void clearRequirements()
	{
		missing.clear();
		missingIds.clear();
		teleportIds.clear();
		// These two are shown on the panel beside the bank list, and they were not cleared here -- so an early
		// return in recompute left the previous bank's unidentified items and quest items on screen.
		unidentified.clear();
		questItems.clear();
		questIds.clear();
		keepIds.clear();
		sectionId = null;
	}

	/** Recompute against the bank the current step belongs to. */
	public void update(Guide guide, Step current)
	{
		final long expected = generation.incrementAndGet();
		clientThread.invokeLater(() ->
		{
			if (expected == generation.get()) { recompute(guide, current); }
		});
	}

	private void recompute(Guide guide, Step current)
	{
		clearRequirements();
		// Before the early returns.
		carried = carriedCounts();
		if (guide == null || current == null)
		{
			return;
		}

		if (current.getTeleport() != null)
		{
			teleportIds.addAll(current.getTeleport().getIds());
		}

		final Section section = sections.sectionOf(guide, current);
		if (section == null)
		{
			return;
		}
		sectionId = section.getId();

		for (Step step : section.getSteps())
		{
			// Only the trips to the bank.
			if (!step.isWithdraw())
			{
				if (step.getOrdinal() > current.getOrdinal()) { keepFor(step); }
				continue;
			}

			// And only while it is still owed. `current` is the first step not yet ticked, so anything before it
			// is done -- and a research package handed to Aubury ten steps ago must stop being called missing, or
			// the bank keeps asking for something already spent.
			if (step.getOrdinal() < current.getOrdinal())
			{
				continue;
			}

			// What the quest itself says to bring, on a step that names one.
			final QuestHelperSteps quest = guide.questHelperFor(step);
			if (quest != null)
			{
				for (QuestHelperSteps.Wanted wanted : quest.getItems())
				{
					keepIds.add(wanted.getId());
					if (carried.getOrDefault(wanted.getId(), 0) >= 1)
					{
						continue;
					}
					// Ringed in the bank, not only listed on the panel.
					questIds.add(wanted.getId());
					if (!questItems.contains(wanted.getName()))
					{
						// Once each.
						questItems.add(wanted.getName());
					}
				}
			}

			for (ItemRef item : step.getItems())
			{
				if (!item.isResolved())
				{
					// Not evidence of anything, so it is never called missing -- that would flag "Combat gear" for
					// ever.
					unidentified.add(item.getName());
					continue;
				}
				if (HeldItems.heldCount(item, carried) < item.getCount())
				{
					missing.add(item);
					missingIds.addAll(item.getIds());
				}
			}
		}
	}

	private void keepFor(Step step)
	{
		if (step.getTeleport() != null) { keepIds.addAll(step.getTeleport().getIds()); }
		for (ItemRef item : step.getSells()) { keepIds.addAll(item.getIds()); }
		for (ItemRef item : step.getDrops()) { keepIds.addAll(item.getIds()); }
		if (step.isAcquires() || step.isCollects()) { return; }
		for (ItemRef item : step.getItems()) { keepIds.addAll(item.getIds()); }
	}

	/** Items the quest named on this step wants, that are not carried. */
	public List<String> getQuestItems()
	{
		return Collections.unmodifiableList(questItems);
	}

	/** Names this bank asks for that the plugin could not identify. */
	public List<String> getUnidentified()
	{
		return Collections.unmodifiableList(unidentified);
	}

	/** The bank whose list this reflects, for the panel heading. */
	public String getSectionId()
	{
		return sectionId;
	}

	/** What was carried when the inventory was last read. */
	public Map<Integer, Integer> carried()
	{
		return carried;
	}

	/** What is carried, out of its notes: a noted rope has been bought too. */
	public Map<Integer, Integer> unnoted()
	{
		final Map<Integer, Integer> plain = new HashMap<>();
		for (Map.Entry<Integer, Integer> one : carried.entrySet())
		{
			final net.runelite.api.ItemComposition item = client.getItemDefinition(one.getKey());
			plain.merge(item.getNote() == -1 ? one.getKey() : item.getLinkedNoteId(), one.getValue(), Integer::sum);
		}
		return plain;
	}

	private Map<Integer, Integer> carriedCounts()
	{
		final Map<Integer, Integer> counts = new HashMap<>();
		addAll(counts, client.getItemContainer(InventoryID.INV));
		// Worn items count: the guide equips things as it goes, and a step asking for leather boots is satisfied
		// by wearing them.
		addAll(counts, client.getItemContainer(InventoryID.WORN));
		return counts;
	}

	private static void addAll(Map<Integer, Integer> counts, ItemContainer container)
	{
		if (container == null)
		{
			return;
		}
		for (Item item : container.getItems())
		{
			if (item != null && item.getId() >= 0)
			{
				// Not "> 0".
				counts.merge(item.getId(), Math.max(1, item.getQuantity()),
					(a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
			}
		}
	}

	/**
	 * Inventory changes should scan one bank's requirements, not locate that bank by walking the whole guide
	 * again.
	 */
	static final class SectionIndex
	{
		private Guide indexedGuide;
		private final Map<String, Section> byStepId = new HashMap<>();

		Section sectionOf(Guide guide, Step target)
		{
			if (indexedGuide != guide)
			{
				clear();
				indexedGuide = guide;
				if (guide != null)
				{
					for (Section section : guide.getSections())
					{
						for (Step step : section.getSteps())
						{
							byStepId.putIfAbsent(step.getId(), section);
						}
					}
				}
			}
			return target == null ? null : byStepId.get(target.getId());
		}

		void clear()
		{
			indexedGuide = null;
			byStepId.clear();
		}
	}
}
