// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.InventoryAction;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Step;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import javax.inject.Singleton;

/** Proves recipe production from successive inventory snapshots, never possession alone. */
@Singleton
public final class InventoryActionProgress
{
	private Step watched;
	private Map<Integer, Integer> previous = Collections.emptyMap();
	private long produced;
	private boolean ready;

	public void clear()
	{
		watched = null;
		previous = Collections.emptyMap();
		produced = 0;
		ready = false;
	}

	public boolean observe(Step step, Map<Integer, Integer> inventory, boolean banking)
	{
		InventoryAction action = step == null ? null : step.getInventoryAction();
		if (step != watched)
		{
			clear();
			watched = step;
		}
		if (action == null || !action.isRecipe() || action.getProduced() == null
			|| action.getConsumed().isEmpty() || inventory == null)
		{
			ready = false;
			return false;
		}
		if (banking)
		{
			// Depositing ingredients and withdrawing a product is not crafting.
			ready = false;
			previous = Collections.emptyMap();
			return false;
		}
		if (ready)
		{
			long batches = Math.max(0L, (long) HeldItems.heldCount(action.getProduced(), inventory)
				- HeldItems.heldCount(action.getProduced(), previous)) / action.getProduced().getCount();
			for (ItemRef input : action.getConsumed())
			{
				long spent = (long) HeldItems.heldCount(input, previous) - HeldItems.heldCount(input, inventory);
				batches = Math.min(batches, Math.max(0L, spent) / input.getCount());
			}
			produced += batches;
		}
		previous = new HashMap<>(inventory);
		ready = true;
		return finished(step);
	}

	public boolean finished(Step step)
	{
		return step != null && watched == step && step.getInventoryAction() != null
			&& produced >= step.getInventoryAction().getCount();
	}
}
