// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Source-resolved inventory operands, separate from products and supplies. */
public final class InventoryAction
{
	private String kind;
	private String source;
	private String word;
	private int count;
	private List<Integer> highlightIds;
	private List<ItemRef> consumed;
	private ItemRef produced;
	private Map<Integer, Integer> until;

	/** Reject ambiguous recipe operands before they can drive completion. */
	public boolean isValid()
	{
		if (!("interact".equals(kind) || isRecipe()) || getHighlightIds().isEmpty()) { return false; }
		Set<Integer> highlights = new HashSet<>();
		for (Integer id : getHighlightIds())
		{
			if (id == null || id < 0 || !highlights.add(id)) { return false; }
		}
		if (!isRecipe()) { return getConsumed().isEmpty() && produced == null; }
		if (count < 1 || source == null || source.isEmpty() || produced == null
			|| !produced.isResolved() || getConsumed().isEmpty()) { return false; }
		Set<Integer> inputs = new HashSet<>();
		for (ItemRef input : getConsumed())
		{
			if (input == null || !input.isResolved()) { return false; }
			for (Integer id : input.getIds())
			{
				if (id == null || id < 0 || !inputs.add(id)) { return false; }
			}
		}
		Set<Integer> outputs = new HashSet<>();
		for (Integer id : produced.getIds())
		{
			if (id == null || id < 0 || inputs.contains(id) || !outputs.add(id)) { return false; }
		}
		return highlights.equals(inputs);
	}

	public boolean isRecipe() { return "recipe".equals(kind); }
	/** What the menu calls it, or null to read it off the sentence. */
	public String getWord() { return word; }
	public String getSource() { return source; }
	public int getCount() { return Math.max(1, count); }
	public List<Integer> getHighlightIds() { return highlightIds == null ? Collections.emptyList() : highlightIds; }
	public List<ItemRef> getConsumed() { return consumed == null ? Collections.emptyList() : consumed; }
	public ItemRef getProduced() { return produced; }

	/** Whether enough of an item has been used: one orange is to be sliced, the other stays whole for the drink. */
	public boolean isSettled(int itemId, Map<Integer, Integer> held)
	{
		final Integer made = until == null ? null : until.get(itemId);
		return made != null && held.getOrDefault(made, 0) > 0;
	}
}
