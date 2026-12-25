// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.Approach;
import com.b0atyguide.data.Destination;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Target;
import com.b0atyguide.path.RealPoint;
import com.b0atyguide.path.WaysOut;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ObjectComposition;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldPoint;

/** The way up or down, when the step's target is on another floor. */
@Singleton
public class ApproachTracker
{
	private static final String CLIMB_UP = "up";
	private static final String CLIMB_DOWN = "down";

	private static final int MAX_TILES = 25;

	private static final int GOAL_COUNTS = 3;

	private static final int SAME_PLACE = 128;

	private static final int CELLAR_REACH = 32;

	private static final int KNOWN_POINT_SLACK = 3;

	@Inject
	private Client client;

	@Inject
	private SceneTracker tracker;

	private TileObject approach;

	private String leavingBy;
	private WaysOut.Way leavingWay;
	private WorldPoint leavingFrom;
	private WorldPoint climbingTo;
	private WorldPoint climbingFrom;

	private String lastStepId;
	private WorldPoint lastScanFrom;
	private Object lastInstruction;

	private static final int UNDERGROUND_Y = 6400;

	/** The stairs or ladder to take, or null when the target is reachable. */
	public TileObject getApproach()
	{
		return approach;
	}

	/** "Climb-up Ladder" while the player has to get out first, or null. */
	public String getLeavingBy()
	{
		return leavingBy;
	}

	/** The route knows the real way, so the nearest stairs are not it. */
	public void dropGuess()
	{
		approach = null;
		leavingBy = null;
	}

	/** Point at the way out of a basement, a dungeon or an upper floor. */
	public TileObject leaveBy(WaysOut.Way way, WorldPoint here)
	{
		if (here.equals(leavingFrom) && way == leavingWay)
		{
			return approach;
		}
		leavingFrom = here;
		leavingWay = way;
		leavingBy = null;
		approach = null;
		if (way != null)
		{
			leavingBy = way.getAction();
			approach = at(way);
		}
		else if (here.getPlane() > 0 || here.getY() >= UNDERGROUND_Y)
		{
			final boolean below = WaysOut.underground(here);
			final TileObject climb = nearestClimbable(here, null, below ? CLIMB_UP : CLIMB_DOWN);
			if (climb != null && !WaysOut.leadsToWilderness(
				RealPoint.of(client, climb.getWorldLocation())))
			{
				final ObjectComposition composition = SceneObjects.definitionOf(client, climb);
				leavingBy = (below ? "Climb-up " : "Climb-down ")
					+ (composition == null ? "" : composition.getName());
				approach = climb;
			}
		}
		return approach;
	}

	/**
	 * The stairs up to the one place of several that the route settled on, such as the bank at the top of
	 * Lumbridge Castle for "bank anywhere".
	 */
	public TileObject climbTo(WorldPoint goal, WorldPoint here)
	{
		if (goal.getPlane() <= here.getPlane() || goal.getY() >= UNDERGROUND_Y || here.getY() >= UNDERGROUND_Y
			|| goal.distanceTo2D(here) > SAME_PLACE)
		{
			return null;
		}
		if (!goal.equals(climbingTo) || !here.equals(climbingFrom))
		{
			climbingTo = goal;
			climbingFrom = here;
			approach = nearestClimbable(here, Arrays.asList(goal.getX(), goal.getY(), goal.getPlane()), CLIMB_UP);
		}
		return approach;
	}

	private TileObject at(WaysOut.Way way)
	{
		final Nearest exact = new Nearest();
		final Nearest other = new Nearest();
		SceneObjects.forEach(client, object ->
		{
			final int distance = knownPointDistance(way.getFrom(),
				RealPoint.of(client, object.getWorldLocation()));
			if (distance == Integer.MAX_VALUE)
			{
				return;
			}
			if (object.getId() == way.getId())
			{
				exact.offer(object, distance);
			}
			else if (climbs(object, way.getAction().contains("down") ? CLIMB_DOWN : CLIMB_UP))
			{
				other.offer(object, distance);
			}
		});
		return exact.object != null ? exact.object : other.object;
	}

	public void clear()
	{
		onSceneChanged();
	}

	/** Call from a game tick. */
	public void update()
	{
		final Step step = tracker.getStep();
		final String stepId = step == null ? null : step.getId();
		final WorldPoint at = RealPoint.of(client, client.getLocalPlayer());
		if (Objects.equals(stepId, lastStepId)
			&& tracker.getNavigationInstruction() == lastInstruction
			&& Objects.equals(at, lastScanFrom))
		{
			return;
		}
		lastStepId = stepId;
		lastScanFrom = at;
		lastInstruction = tracker.getNavigationInstruction();

		rescan();
	}

	/** The scene is rebuilt on a loading screen, so anything held is stale. */
	public void onSceneChanged()
	{
		approach = null;
		stopLeaving();
		lastStepId = null;
		lastScanFrom = null;
		lastInstruction = null;
	}

	/** One object appeared or went away somewhere in the loaded scene. */
	public void onSceneObjectChanged(TileObject object)
	{
		if (object == null)
		{
			return;
		}
		final Step step = tracker.getStep();
		final Approach known = step == null ? null : step.getApproach();
		if ((known != null && known.getIds().contains(object.getId()))
			|| climbs(object, "up") || climbs(object, "down"))
		{
			onSceneChanged();
		}
	}

	private void stopLeaving()
	{
		leavingBy = null;
		leavingWay = null;
		leavingFrom = null;
		climbingTo = null;
		climbingFrom = null;
	}

	private void rescan()
	{
		approach = null;
		stopLeaving();
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		final Step step = tracker.getStep();
		final Target target = step == null ? null : step.getTarget();
		if (step == null || target != null && target.isScattered() || tracker.getNavigationInstruction() != null
			|| tracker.getActiveTravel() != null)
		{
			return;
		}

		// Already found in the scene means it is on this floor and reachable.
		if (!tracker.getNpcs().isEmpty() || !tracker.getObjects().isEmpty())
		{
			return;
		}

		final WorldPoint here = RealPoint.of(client, client.getLocalPlayer());
		if (here == null)
		{
			return;
		}

		final List<List<Integer>> places = step.getPlaces();
		final List<Integer> first = nearest(places, here);
		if (first == null || levelOf(first) == levelOf(here))
		{
			return;
		}

		// And only when the level is what is actually stopping the player.
		if (!withinReach(places, here, step.getApproach() != null))
		{
			return;
		}

		final String wanted = levelOf(first) > levelOf(here) ? CLIMB_UP : CLIMB_DOWN;

		// The quest's own answer, when there is one.
		final Approach known = step.getApproach();
		if (known != null)
		{
			approach = fromKnown(known, wanted, here, first);
			if (approach != null)
			{
				if (wanted.equals(CLIMB_DOWN) && climbs(approach, wanted))
				{
					leavingBy = "Climb-down " + SceneObjects.definitionOf(client, approach).getName();
				}
				return;
			}
			// A known staircase outside the scene is not permission to use a different building's ladder.
			if (known.getPoint().size() < 3 || levelOf(known.getPoint()) == levelOf(here))
			{
				return;
			}
		}

		// Leaving the building or the cave altogether: the route knows which ladders lead outside, and which are
		// nearest on foot.
		if (WaysOut.leaving(here, new WorldPoint(first.get(0), first.get(1), first.get(2))))
		{
			return;
		}

		// A step that names somewhere to walk on this level is answered by walking there.
		if (walkableGround(step))
		{
			return;
		}

		approach = nearestClimbable(here, first, wanted);
	}

	private static boolean walkableGround(Step step)
	{
		final Destination place = step.getDestination();
		if (place == null)
		{
			return false;
		}
		for (List<Integer> raw : place.getPoints())
		{
			if (raw != null && raw.size() >= 3
				&& raw.get(2) == 0 && raw.get(1) < UNDERGROUND_Y)
			{
				return true;
			}
		}
		return false;
	}

	/** Whether the target is close enough that its floor is the obstacle. */
	public static boolean withinReach(List<List<Integer>> places, WorldPoint here, boolean known)
	{
		for (List<Integer> raw : places)
		{
			if (raw != null && raw.size() >= 3)
			{
				final int away = Math.abs(raw.get(0) - here.getX())
					+ Math.abs(onSurface(raw.get(1)) - onSurface(here.getY()));
				final boolean crosses =
					(raw.get(1) >= UNDERGROUND_Y) != (here.getY() >= UNDERGROUND_Y);
				if (away <= (crosses && !known ? CELLAR_REACH : SAME_PLACE))
				{
					return true;
				}
			}
		}
		return false;
	}

	private static int onSurface(int y)
	{
		return y >= UNDERGROUND_Y ? y - UNDERGROUND_Y : y;
	}

	private static int levelOf(WorldPoint point)
	{
		return point.getY() >= UNDERGROUND_Y ? -1 : point.getPlane();
	}

	private static int levelOf(List<Integer> raw)
	{
		return raw.get(1) >= UNDERGROUND_Y ? -1 : raw.get(2);
	}

	/** The closest of these on the map, one on this level before one above or below it. */
	static List<Integer> nearest(List<List<Integer>> places, WorldPoint here)
	{
		List<Integer> best = null;
		int closest = Integer.MAX_VALUE;
		for (List<Integer> raw : places)
		{
			if (raw == null || raw.size() < 3) { continue; }
			final int away = flat(raw, here) * 2 + (levelOf(raw) == levelOf(here) ? 0 : 1);
			if (away < closest)
			{
				closest = away;
				best = raw;
			}
		}
		return best;
	}

	private static int flat(List<Integer> raw, WorldPoint from)
	{
		return Math.max(Math.abs(raw.get(0) - from.getX()), Math.abs(onSurface(raw.get(1)) - onSurface(from.getY())));
	}

	private TileObject fromKnown(Approach known, String direction, WorldPoint here, List<Integer> goal)
	{
		final List<Integer> point = known.getPoint();
		final WorldPoint at = point.size() < 3
			? null
			: new WorldPoint(point.get(0), point.get(1), floorOf(point, here, goal));

		final Nearest exact = new Nearest();
		final Nearest atThatSpot = new Nearest();
		SceneObjects.forEach(client, object ->
		{
			final int distance = knownPointDistance(at, RealPoint.of(client, object.getWorldLocation()));
			if (distance == Integer.MAX_VALUE)
			{
				return;
			}
			if (known.getIds().contains(object.getId()))
			{
				exact.offer(object, distance);
			}
			if (climbs(object, direction))
			{
				atThatSpot.offer(object, distance);
			}
		});
		return exact.object != null ? exact.object : atThatSpot.object;
	}

	/** Which floor to look for the recorded stairs on. */
	static int floorOf(List<Integer> stairs, WorldPoint here, List<Integer> goal)
	{
		final int start = stairs.get(2);
		final boolean surface = stairs.get(1) < UNDERGROUND_Y && goal.get(1) < UNDERGROUND_Y
			&& here.getY() < UNDERGROUND_Y;
		return surface && here.getPlane() >= Math.min(start, goal.get(2))
			&& here.getPlane() <= Math.max(start, goal.get(2)) ? here.getPlane() : start;
	}

	/** IDs such as LADDER repeat throughout the world; the recorded place must match too. */
	public static int knownPointDistance(WorldPoint expected, WorldPoint candidate)
	{
		if (expected == null || candidate == null)
		{
			return Integer.MAX_VALUE;
		}
		final int distance = candidate.distanceTo(expected);
		return distance <= KNOWN_POINT_SLACK ? distance : Integer.MAX_VALUE;
	}

	private static final class Nearest
	{
		private TileObject object;
		private int distance = Integer.MAX_VALUE;

		void offer(TileObject candidate, int candidateDistance)
		{
			if (candidateDistance < distance)
			{
				distance = candidateDistance;
				object = candidate;
			}
		}
	}

	/**
	 * @param direction "up" or "down"; matched inside the action text, which is "Climb-up", "Climb up",
	 * "Walk-up" and several other spellings
	 */
	private TileObject nearestClimbable(WorldPoint from, List<Integer> goal, String direction)
	{
		final Nearest best = new Nearest();
		SceneObjects.forEach(client, object ->
			best.offer(object, distanceIfClimbable(object, from, goal, direction)));
		return best.object;
	}

	private int distanceIfClimbable(TileObject object, WorldPoint from, List<Integer> goal, String direction)
	{
		if (object == null)
		{
			return Integer.MAX_VALUE;
		}
		final int distance = object.getWorldLocation().distanceTo(from);
		final int off = goal == null ? 0 : flat(goal, RealPoint.of(client, object.getWorldLocation()));
		if (distance == Integer.MAX_VALUE || distance > MAX_TILES && (goal == null || off > MAX_TILES))
		{
			return Integer.MAX_VALUE;
		}
		return climbs(object, direction) ? distance + GOAL_COUNTS * off : Integer.MAX_VALUE;
	}

	private boolean climbs(TileObject object, String direction)
	{
		// getObjectDefinition must run on the client thread, which every caller of this method already does.
		final ObjectComposition composition = SceneObjects.definitionOf(client, object);
		if (composition == null)
		{
			return false;
		}
		final String[] actions = composition.getActions();
		return SceneObjects.hasAction(actions, "climb", direction)
			|| SceneObjects.hasAction(actions, "walk", direction);
	}
}
