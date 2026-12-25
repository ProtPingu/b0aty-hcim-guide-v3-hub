// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Bring;
import com.b0atyguide.data.InventoryAction;
import com.b0atyguide.data.ItemRef;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The immutable guide data behind item rings, indexed once per selected step. */
final class ItemHighlightTargets
{
	/** Ringed, with nothing said about what to do. */
	static final String NO_WORD = "";

	private QuestHelperSteps.Instruction instruction;
	private Step step;
	private final Map<Integer, String> quest = new HashMap<>();
	private final Map<Integer, String> used = new HashMap<>();
	private final Map<Integer, String> parted = new HashMap<>();

	/** The word for an item the quest is waiting on, {@link #NO_WORD}, or null when it is not one. */
	String questWord(QuestHelperSteps.Instruction selected, int itemId)
	{
		if (instruction != selected)
		{
			instruction = selected;
			quest.clear();
			if (selected != null)
			{
				// Scenery icons can represent rewards.
				put(quest, selected.getInventoryHighlightIds(), NO_WORD);
				for (Map.Entry<String, List<Integer>> label : selected.getInventoryLabels().entrySet())
				{
					for (Integer id : label.getValue()) { quest.replace(id, label.getKey()); }
				}
			}
		}
		// Zero is a real item ID, not an empty inventory slot.
		return quest.get(itemId);
	}

	/** The word for an item this step says to click, or null. */
	String useWord(Step selected, int itemId)
	{
		select(selected);
		return used.get(itemId);
	}

	/** "Drop" or "Sell", or null. */
	String partWord(Step selected, int itemId)
	{
		select(selected);
		return parted.get(itemId);
	}

	private void select(Step selected)
	{
		if (step == selected)
		{
			return;
		}
		step = selected;
		used.clear();
		parted.clear();
		if (selected == null)
		{
			return;
		}
		final InventoryAction action = selected.getInventoryAction();
		if (action != null)
		{
			put(used, action.getHighlightIds(), action.isRecipe() ? "Use"
				: action.getWord() != null ? action.getWord() : wordFor(selected.getText()));
			for (ItemRef item : selected.getWears())
			{
				for (Integer id : item.getIds()) { used.replace(id, "Wear"); }
			}
		}
		for (Bring item : selected.getBring())
		{
			if (item.isWear()) { put(used, item.getIds(), "Wear"); }
		}
		for (ItemRef item : selected.getPutOn()) { put(used, item.getIds(), "Wear"); }
		if (selected.getFairyRing() != null) { put(used, Fetch.STAVES, "Wear"); }
		for (ItemRef item : selected.getSells()) { put(parted, item.getIds(), "Sell"); }
		for (ItemRef item : selected.getDrops()) { put(parted, item.getIds(), "Drop"); }
	}

	private static final Map<String, String> CLICKS = new HashMap<>();
	static
	{
		for (String verb : ("use read drink eat drop light open bury rub clean dig plant fill empty "
			+ "break combine string crush enchant charge check destroy dye").split(" "))
		{
			CLICKS.put(verb, Character.toUpperCase(verb.charAt(0)) + verb.substring(1));
		}
		for (String verb : "wear wield equip".split(" ")) { CLICKS.put(verb, "Wear"); }
		CLICKS.put("using", "Use");
	}

	/** The first thing the sentence says that can be done to an item in the bag. */
	static String wordFor(String text)
	{
		for (String word : text.toLowerCase(java.util.Locale.ROOT).split("[^a-z]+"))
		{
			final String click = CLICKS.get(word);
			if (click != null) { return click; }
		}
		return "Use";
	}

	private static void put(Map<Integer, String> into, Collection<Integer> ids, String word)
	{
		for (Integer id : ids) { into.put(id, word); }
	}

	void clear()
	{
		instruction = null;
		step = null;
		quest.clear();
		used.clear();
		parted.clear();
	}
}
