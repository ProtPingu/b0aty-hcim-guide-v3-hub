// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.overlay.WorldMapMarker;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.events.PluginMessage;

/** Optional integration through Shortest Path's public PluginMessage protocol. */
public final class ShortestPathBridge
{
	private ShortestPathBridge() { }

	public static PluginMessage messageFor(Step step, QuestHelperSteps.Instruction instruction)
	{
		if (step == null) { return null; }
		final QuestHelperSteps.Instruction navigation = step.navigationInstruction(instruction);
		if (navigation != null && (navigation.isInventoryOnly() || navigation.hasQuestRoute()))
		{
			return null; // A generic destination route would shortcut the authored quest route.
		}
		WorldPoint target = step.getArrivesAt();
		if (target == null)
		{
			if (step.navigationInstruction(instruction) == null && step.getDestination() != null
				&& step.getDestination().isAmbiguous())
			{
				return null;
			}
			final Set<WorldPoint> points = new HashSet<>(WorldMapMarker.locate(step, instruction));
			if (points.size() != 1) { return null; }
			target = points.iterator().next();
		}
		// No config overrides: Shortest Path retains the user's transport and Wilderness preferences.
		return new PluginMessage("shortestpath", "path", Collections.singletonMap("target", target));
	}

	/** Removes the current route; sent only to retract one this plugin requested. */
	public static PluginMessage clearMessage()
	{
		return new PluginMessage("shortestpath", "clear");
	}
}
