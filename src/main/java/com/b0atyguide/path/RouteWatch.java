// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import java.util.Collection;
import java.util.Collections;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.events.PluginMessage;

/** Knows what route Shortest Path was last asked for, by anyone, so that only one line leads to a place. */
@Singleton
public final class RouteWatch
{
	private static final String NAMESPACE = "shortestpath";
	private static final int SAME_PLACE = 10;

	private WorldPoint target;
	private int clearIn;
	private boolean covering;
	private WorldPoint held;
	private int sinceStairs;
	private boolean ownClear;
	private static final int STAIRS_OVER = 3;

	/** Every message on the bus, this plugin's own included. */
	public void onMessage(PluginMessage message)
	{
		if (!NAMESPACE.equals(message.getNamespace()))
		{
			return;
		}
		if ("clear".equals(message.getName()))
		{
			target = null;
			if (!ownClear) { held = null; }
			ownClear = false;
		}
		else if ("path".equals(message.getName()) && message.getData() != null
			&& message.getData().get("target") instanceof WorldPoint)
		{
			target = (WorldPoint) message.getData().get("target");
			clearIn = 0;
			held = null;
		}
	}

	/** Once a tick. */
	public PluginMessage tick(boolean drawn, boolean guideLeads,
		Collection<WorldPoint> places, WorldPoint player, int finish, boolean toStairs)
	{
		covering = false;
		ownClear = false;
		sinceStairs = toStairs ? 0 : sinceStairs + 1;
		if (!drawn)
		{
			target = null;
			clearIn = 0;
			held = null;
			return null;
		}
		if (clearIn > 0 && --clearIn == 0)
		{
			return clear();
		}
		if (held != null && sinceStairs >= STAIRS_OVER)
		{
			final WorldPoint next = held;
			held = null;
			return guideLeads && near(places, next)
				? new PluginMessage(NAMESPACE, "path", Collections.singletonMap("target", next)) : null;
		}
		if (target == null)
		{
			return null;
		}
		// Right underneath the player is not there yet.
		if (player != null && player.getPlane() == target.getPlane() && distance(player, target) < finish)
		{
			// It stops drawing there, so this plugin's line takes over.
			target = null;
			return null;
		}
		if (!guideLeads || places.isEmpty())
		{
			return null;
		}
		if (near(places, target))
		{
			if (!toStairs)
			{
				covering = true;
				return null;
			}
			// It picks its own way down, which need not be the one marked: from the roof of Varrock Castle it led
			// to the ladder in one corner and the mark was on the staircase in the other.
			held = target;
			target = null;
			clearIn = 1;
			return clear();
		}
		// A route to somewhere else is the player's own.
		return null;
	}

	private PluginMessage clear()
	{
		ownClear = true;
		return ShortestPathBridge.clearMessage();
	}

	private static boolean near(Collection<WorldPoint> places, WorldPoint at)
	{
		return places.stream().anyMatch(place -> distance(place, at) <= SAME_PLACE);
	}

	/** Where Shortest Path's line leads, whoever asked for it, or null. */
	public WorldPoint getTarget()
	{
		return target;
	}

	/** Whether Shortest Path's line already leads where this plugin's would. */
	public boolean isCovering()
	{
		return covering;
	}

	public void reset()
	{
		target = null;
		clearIn = 0;
		covering = false;
		held = null;
		ownClear = false;
	}

	private static int distance(WorldPoint a, WorldPoint b)
	{
		return Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY()));
	}
}
