// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Step;
import java.util.HashMap;
import java.util.Map;

/** Whether the player is holding what a step told them to get. */
public final class HeldItems
{
	private static final Map<Integer, Integer> PACKS = packs();
	private static final int IN_A_PACK = 100;

	private HeldItems()
	{
	}

	private static Map<Integer, Integer> packs()
	{
		final Map<Integer, Integer> packs = new HashMap<>();
		packs.put(11877, 229); // Vial
		packs.put(11879, 227); // Vial of water
		packs.put(11881, 314); // Feather
		packs.put(11883, 313); // Fishing bait
		packs.put(11885, 11874); // Broad arrowheads
		packs.put(11887, 11876); // Unfinished broad bolts
		packs.put(12009, 1761); // Soft clay
		packs.put(12641, 12640); // Amylase crystal
		packs.put(12728, 556); // Air rune
		packs.put(12730, 555); // Water rune
		packs.put(12732, 557); // Earth rune
		packs.put(12734, 554); // Fire rune
		packs.put(12736, 558); // Mind rune
		packs.put(12738, 562); // Chaos rune
		packs.put(12740, 10006); // Bird snare
		packs.put(12742, 10008); // Box trap
		packs.put(12744, 10025); // Magic box
		packs.put(12857, 3422); // Olive oil(4)
		packs.put(12859, 221); // Eye of newt
		packs.put(13193, 8882); // Bone bolts
		packs.put(13250, 5354); // Filled plant pot
		packs.put(13252, 5418); // Empty sack
		packs.put(13254, 5376); // Basket
		packs.put(13432, 13431); // Sandworms
		packs.put(19704, 6032); // Compost
		packs.put(20742, 1935); // Jug
		packs.put(22660, 1925); // Bucket
		return packs;
	}

	/** The same things with every shop pack counted as what is in it. */
	public static Map<Integer, Integer> opened(Map<Integer, Integer> held)
	{
		final Map<Integer, Integer> all = new HashMap<>(held);
		for (Map.Entry<Integer, Integer> one : held.entrySet())
		{
			final Integer inside = PACKS.get(one.getKey());
			if (inside != null && one.getValue() != null && one.getValue() > 0)
			{
				all.merge(inside, (int) Math.min(Integer.MAX_VALUE, (long) one.getValue() * IN_A_PACK),
					(a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
			}
		}
		return all;
	}

	/** Whether every item the step asks for is held, in the numbers it asks for. */
	public static boolean satisfied(Step step, Map<Integer, Integer> held)
	{
		if (step == null || !step.isAcquires() || step.isAdvice() || step.isQuestStep()
			|| held == null || step.getItems().isEmpty())
		{
			return false;
		}

		for (ItemRef item : step.getItems())
		{
			if (item.getIds().isEmpty())
			{
				// Unknown ids cannot be checked, and guessing here would tick a step the player has not done.
				return false;
			}

			if (heldCount(item, held) < item.getCount())
			{
				return false;
			}
		}
		return true;
	}

	/** How many of this requirement the player holds. */
	public static int heldCount(ItemRef item, Map<Integer, Integer> held)
	{
		long carried = 0;
		for (Integer id : item.getIds())
		{
			final Integer some = held.get(id);
			if (some != null)
			{
				carried += Math.max(0, some);
			}
		}
		// Several alternative item stacks can exceed a signed int together.
		return (int) Math.min(Integer.MAX_VALUE, carried);
	}
}
