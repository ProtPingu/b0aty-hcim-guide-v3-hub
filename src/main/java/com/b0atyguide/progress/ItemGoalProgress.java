// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.ItemGoal;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Step;
import java.util.List;
import java.util.Map;
import javax.inject.Singleton;

/** Whether what the player carries proves the current step done. */
@Singleton
public final class ItemGoalProgress
{
	private Step watched;
	private boolean carriedIt;
	private boolean hadAnything;
	private boolean bankWasOpen;

	public void clear()
	{
		watched = null;
		carriedIt = false;
		hadAnything = false;
		bankWasOpen = false;
	}

	/** @param held item id to how many are carried, worn included, notes counted as the item */
	public boolean observe(Step step, Map<Integer, Integer> held, boolean nothingCarried, boolean bankOpen)
	{
		return observe(step, held, held, nothingCarried, bankOpen);
	}

	/** @param got what counts towards what the step should leave the player with */
	public boolean observe(Step step, Map<Integer, Integer> held, Map<Integer, Integer> got,
		boolean nothingCarried, boolean bankOpen)
	{
		if (step != watched)
		{
			clear();
			watched = step;
		}
		final ItemGoal goal = step == null ? null : step.getItemGoal();
		if (goal == null || held == null)
		{
			return false;
		}

		// A deposit box closes as fast as it opens, so the tick after still counts.
		final boolean atBank = bankOpen || bankWasOpen;
		bankWasOpen = bankOpen;
		final boolean carrying = holdsAny(goal.getGone(), held);

		if (bankOpen && !goal.isDeposit() && !goal.getGone().isEmpty())
		{
			// Whatever leaves the inventory now is being banked, not sold.
			carriedIt = false;
			return false;
		}
		carriedIt |= carrying;
		hadAnything |= !nothingCarried;

		if (goal.isAfterBank() && bankOpen || carrying)
		{
			return false;
		}
		if (!goal.getGone().isEmpty() && goal.getHave().isEmpty() && !carriedIt)
		{
			return false;
		}
		if (goal.isEmpty() && !(nothingCarried && hadAnything && atBank))
		{
			return false;
		}
		for (ItemRef item : goal.getHave())
		{
			if (HeldItems.heldCount(item, got) < item.getCount()) { return false; }
		}
		return true;
	}

	private static boolean holdsAny(List<ItemRef> items, Map<Integer, Integer> held)
	{
		for (ItemRef item : items)
		{
			if (HeldItems.heldCount(item, held) > item.getKeep()) { return true; }
		}
		return false;
	}
}
