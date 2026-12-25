// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/** Where something is, on the map the guide's coordinates are written in. */
public final class RealPoint
{
	private RealPoint()
	{
	}

	/** Where an actor really is, or null when there is no answer. */
	public static WorldPoint of(Client client, Actor actor)
	{
		if (client == null || actor == null)
		{
			return null;
		}
		final LocalPoint at = actor.getLocalLocation();
		return at == null ? actor.getWorldLocation() : WorldPoint.fromLocalInstance(client, at);
	}

	/** The same, for a point the client has already reported. */
	public static WorldPoint of(Client client, WorldPoint said)
	{
		if (client == null || said == null)
		{
			return said;
		}
		final LocalPoint at = LocalPoint.fromWorld(client.getTopLevelWorldView(), said);
		return at == null ? said : WorldPoint.fromLocalInstance(client, at);
	}
}
