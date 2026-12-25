// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import com.b0atyguide.data.QuestHelperSteps.Instruction;
import com.b0atyguide.data.Step;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.events.PluginMessage;

/** Client-thread request state: stable guidance must not restart the external pathfinder. */
public final class AutomaticShortestPath
{
	private Step step;
	private Instruction instruction;
	private WorldPoint target;

	/** Returns one request on selection/destination changes; unchanged ticks allocate nothing. */
	public PluginMessage next(boolean enabled, Step selected, Instruction chosen)
	{
		if (!enabled)
		{
			reset();
			return null;
		}
		if (selected == step && chosen == instruction) { return null; }
		final Step previousStep = step;
		final WorldPoint previousTarget = target;
		final PluginMessage message = ShortestPathBridge.messageFor(selected, chosen);
		remember(selected, chosen, message);
		if (target == null)
		{
			// The route this sent leads to the last step's place.
			return previousTarget == null ? null : ShortestPathBridge.clearMessage();
		}
		// Text/dialogue changes can select another instruction at the same place.
		return selected == previousStep && target.equals(previousTarget) ? null : message;
	}

	/** An explicit button request already sent this selection; do not send it again next tick. */
	public void remember(Step selected, Instruction chosen, PluginMessage message)
	{
		step = selected;
		instruction = chosen;
		target = message == null ? null : (WorldPoint) message.getData().get("target");
	}

	/** A new login/account, re-enabled integration or restarted receiver needs a fresh request. */
	public void reset()
	{
		step = null;
		instruction = null;
		target = null;
	}
}
