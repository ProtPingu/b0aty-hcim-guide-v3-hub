// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Step;
import java.util.Map;
import javax.inject.Singleton;

/** Keeps a step open until the reward it hands out has been used. */
@Singleton
public final class RewardWatch
{
	/** The game says a diary is claimed a moment before the lamp is in the bag. */
	static final int GRACE = 5;

	private Step waiting;
	private int since;
	private Step released;

	/** Asked of a step the game says is done: whether its reward is still to be used. */
	public boolean holdsBack(Step step, Step current, Map<Integer, Integer> carried, int tick)
	{
		if (step != current || step.getUsesUp().isEmpty()) { return false; }
		if (step == released) { return holdsAny(step, carried); }
		if (waiting != step)
		{
			waiting = step;
			since = tick;
		}
		if (stillToUse(carried, tick)) { return true; }
		released = step;
		waiting = null;
		return false;
	}

	/** Whether a step that was held back should now be looked at again. */
	public boolean isOver(Map<Integer, Integer> carried, int tick)
	{
		if (waiting == null || stillToUse(carried, tick)) { return false; }
		released = waiting;
		waiting = null;
		return true;
	}

	public boolean isWaiting() { return waiting != null; }

	public void clear()
	{
		waiting = null;
		released = null;
	}

	private boolean stillToUse(Map<Integer, Integer> carried, int tick)
	{
		return tick - since < GRACE || holdsAny(waiting, carried);
	}

	private static boolean holdsAny(Step step, Map<Integer, Integer> carried)
	{
		for (ItemRef item : step.getUsesUp())
		{
			if (HeldItems.heldCount(item, carried) > 0) { return true; }
		}
		return false;
	}
}
