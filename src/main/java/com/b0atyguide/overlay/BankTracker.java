// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.Step;
import com.b0atyguide.path.RealPoint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;

/** Everything nearby that can be banked at, while the step is a trip to a bank. */
@Singleton
public class BankTracker
{
	private static final int MAX_TILES = 20;

	private static final int MAX_MATCHES = 24;

	@Inject
	private Client client;

	private final List<TileObject> objects = new ArrayList<>();
	private final List<NPC> npcs = new ArrayList<>();

	private String lastStepId;
	private WorldPoint lastScanFrom;
	private boolean depositing;

	public List<TileObject> getObjects()
	{
		return Collections.unmodifiableList(objects);
	}

	public List<NPC> getNpcs()
	{
		return Collections.unmodifiableList(npcs);
	}

	public boolean isTracking()
	{
		return !objects.isEmpty() || !npcs.isEmpty();
	}

	public void clear()
	{
		objects.clear();
		npcs.clear();
		lastStepId = null;
		lastScanFrom = null;
	}

	/** The scene is rebuilt on a loading screen, so anything held is stale. */
	public void onSceneChanged()
	{
		clear();
		lastStepId = null;
		lastScanFrom = null;
	}

	/** One object appeared or went away somewhere in the loaded scene. */
	public void onSceneObjectChanged(TileObject object)
	{
		final ObjectComposition composition = object == null
			? null : SceneObjects.definitionOf(client, object);
		if (composition != null && (banks(composition.getActions()) || isDepositBox(composition)))
		{
			onSceneChanged();
		}
	}

	/** Call from a game tick. */
	public void update(Step current)
	{
		if (current == null || !current.isAtBank()
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			clear();
			lastStepId = null;
			return;
		}

		final WorldPoint here = RealPoint.of(client, client.getLocalPlayer());
		if (here == null)
		{
			clear();
			lastStepId = null;
			return;
		}

		if (current.getId().equals(lastStepId) && here.equals(lastScanFrom))
		{
			return;
		}
		clear();
		final WorldView view = client.getTopLevelWorldView();
		if (view == null) { return; }
		lastStepId = current.getId();
		lastScanFrom = here;
		// Nothing to take out: a deposit box does as well as a booth.
		depositing = !current.isWithdraw() && (current.isDepositsAll()
			|| current.getBankPlan() != null && current.getBankPlan().getDeposit() != null
			|| current.getItemGoal() != null && (current.getItemGoal().isDeposit() || current.getItemGoal().isEmpty()));

		for (NPC npc : view.npcs())
		{
			if (npcs.size() >= MAX_MATCHES)
			{
				break;
			}
			final WorldPoint position = RealPoint.of(client, npc);
			if (position != null && position.distanceTo(here) <= MAX_TILES
				&& banks(npc.getTransformedComposition()))
			{
				npcs.add(npc);
			}
		}

		SceneObjects.forEach(client, object -> consider(object, here));
	}

	private void consider(TileObject object, WorldPoint here)
	{
		final WorldPoint position = object == null ? null : RealPoint.of(client, object.getWorldLocation());
		if (object == null || objects.size() >= MAX_MATCHES
			|| position == null || position.distanceTo(here) > MAX_TILES)
		{
			return;
		}
		final ObjectComposition composition = SceneObjects.definitionOf(client, object);
		if (composition == null)
		{
			return;
		}
		if ((banks(composition.getActions()) || depositing && isDepositBox(composition)) && !objects.contains(object))
		{
			objects.add(object);
		}
	}

	private static boolean isDepositBox(ObjectComposition composition)
	{
		return composition.getName() != null && composition.getName().toLowerCase(java.util.Locale.ROOT).contains("deposit box")
			&& SceneObjects.hasAction(composition.getActions(), "deposit", null);
	}

	private static boolean banks(NPCComposition composition)
	{
		return composition != null && banks(composition.getActions());
	}

	private static boolean banks(String[] actions)
	{
		return SceneObjects.hasAction(actions, "bank", null)
			|| SceneObjects.hasAction(actions, "use-bank", null);
	}
}
