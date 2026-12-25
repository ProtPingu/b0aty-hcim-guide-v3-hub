// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.DoneWhen;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.coords.LocalPoint;

/** Which rooms stand in the player's house, told by the furniture and hotspots in them. */
@Singleton
public final class HouseRooms
{
	/** The exit portal every house has, whose room the others are counted from. */
	static final int PORTAL = 4525;
	private static final int TILES = 8;

	private final Client client;

	@Inject
	HouseRooms(Client client)
	{
		this.client = client;
	}

	public boolean has(DoneWhen.Room wanted)
	{
		final Set<List<Integer>> portals = new HashSet<>();
		final Set<List<Integer>> rooms = new HashSet<>();
		SceneObjects.forEach(client, object ->
		{
			if (object == null) { return; }
			final LocalPoint at = object.getLocalLocation();
			if (object.getId() == PORTAL) { portals.add(roomAt(at.getSceneX(), at.getSceneY())); }
			if (wanted.getIds().contains(object.getId())) { rooms.add(roomAt(at.getSceneX(), at.getSceneY())); }
		});
		return stands(wanted.getSide(), portals, rooms);
	}

	static List<Integer> roomAt(int sceneX, int sceneY)
	{
		return Arrays.asList(sceneX / TILES, sceneY / TILES);
	}

	/** Whether any of the rooms is where it should be, seen from a portal. */
	static boolean stands(List<Integer> side, Set<List<Integer>> portals, Set<List<Integer>> rooms)
	{
		return side == null ? !rooms.isEmpty() : portals.stream().anyMatch(portal ->
			rooms.contains(Arrays.asList(portal.get(0) + side.get(0), portal.get(1) + side.get(1))));
	}
}
