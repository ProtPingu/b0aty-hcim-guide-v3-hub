// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import com.b0atyguide.data.Destination;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Target;
import com.b0atyguide.overlay.ApproachTracker;
import com.b0atyguide.overlay.SceneTracker;
import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Locale;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.Constants;
import net.runelite.api.ObjectComposition;
import net.runelite.api.GameObject;
import net.runelite.api.Tile;
import net.runelite.api.WallObject;
import com.b0atyguide.overlay.SceneObjects;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;

/** Keeps a current walkable route from the player to the step's target. */
@Slf4j
@Singleton
public class PathTracker
{
	@Inject
	private Client client;

	@Inject
	private SceneTracker tracker;

	@Inject
	private ApproachTracker approachTracker;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ScheduledExecutorService executor;

	private boolean routeTurned;
	private volatile WalkMap walkMap;
	private final Map<WorldPoint, WalkMap.Distances> distances = new LinkedHashMap<>(8, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<WorldPoint, WalkMap.Distances> eldest) { return size() > 5; }
	};
	private final Set<WorldPoint> beingWorkedOut = new HashSet<>();

	private static final int BESIDE = 3;
	private static final Set<String> LIDS = Set.of("Trapdoor", "Manhole");
	private final Map<Point, TileObject> usable = new HashMap<>();
	private List<Point> path = Collections.emptyList();
	private QuestHelperSteps.Instruction authoredInstruction;
	private WorldView authoredView;
	private int authoredBaseX;
	private int authoredBaseY;
	private int authoredPlane;
	private boolean authoredRoute;
	private WorldPoint lastFrom;
	private Point lastStands;
	private WorldPoint lastTo;
	private TileObject destinationObject;
	private NPC destinationNpc;
	private String targetFootprint = "none";

	private WorldPoint wayOutFor;

	/** Scene-local tiles from the player to the target, or empty. */
	public List<Point> getPath()
	{
		return path;
	}

	/** Whether {@link #getPath} is Quest Helper's drawn route, not one computed here. */
	public boolean hasAuthoredRoute()
	{
		return authoredRoute;
	}

	/** The pathfinding implementation in this running Java build. */
	public String getRoutingRevision()
	{
		return PathFinder.ROUTING_REVISION;
	}

	/** Actual loaded size used for reaching the destination, not its centre. */
	public String getTargetFootprint()
	{
		return targetFootprint;
	}

	// --- what it decided, for the diagnostic ---------------------------------

	private Object doorsFor;
	private int doorsPlane = -1;
	private int[][] cachedDoors;
	private int[][] cachedWays;
	private int[][] cachedVerifiedEntries;
	private final TransformState transforms = new TransformState();

	private WorldPoint entrance;
	private TileObject entranceObject;
	private TileObject entranceOtherHalf;
	private String entranceName;
	private String lastShortfall;

	/** The half beside the one the route goes through: either opens the door, so both are marked. */
	public TileObject getEntranceOtherHalf()
	{
		return entranceObject == null ? null : entranceOtherHalf;
	}

	/** What the door is called, "Gate of War", or null when it has no name. */
	public String getEntranceName()
	{
		return entranceObject == null ? null : entranceName;
	}

	/** Live geometry is projected by the renderer; finding the object is tick work. */
	public TileObject getEntranceObject()
	{
		return entranceObject;
	}

	/** Whom or what the line leads to, so that nothing else points at another of the same name. */
	public NPC getDestinationNpc() { return destinationNpc; }

	public TileObject getDestinationObject() { return destinationObject; }

	/*
	 * The diagnostic overlay needs to distinguish "there was no gate in the loaded scene" from "there was a
	 * gate, but it did not bridge the two collision regions".
	 */
	private int entryCandidates;
	private WorldPoint nearestEntryCandidate;
	private int actionableEntryCandidates;
	private WorldPoint nearestActionableEntry;
	private int nearestActionableDirections;
	private int verifiedEntryCandidates;
	private WorldPoint nearestVerifiedEntry;
	private int nearestVerifiedDirections;
	private String routeDecision = "none";
	private String entryGraphCheck = "not run";

	/** Where the route is heading, or null. */
	public WorldPoint getDestination()
	{
		return lastTo;
	}

	/** Which rule produced that destination, in plain words. */
	public String getReason()
	{
		return reason;
	}

	private WorldPoint said(String rule, WorldPoint at)
	{
		reason = at == null ? "nothing" : rule;
		return at;
	}

	private String reason = "nothing";

	public void clear()
	{
		nothingToDraw();
		// Scene-sized and held on a singleton, so it outlives a plugin toggle if it is not dropped here as well as
		// on a scene change.
		onSceneChanged();
	}

	private void nothingToDraw()
	{
		entranceObject = null;
		path = Collections.emptyList();
		lastFrom = null;
		lastTo = null;
		entrance = null;
		destinationObject = null;
		destinationNpc = null;
		targetFootprint = "none";
		entryCandidates = 0;
		nearestEntryCandidate = null;
		actionableEntryCandidates = 0;
		nearestActionableEntry = null;
		nearestActionableDirections = 0;
		verifiedEntryCandidates = 0;
		nearestVerifiedEntry = null;
		nearestVerifiedDirections = 0;
		routeDecision = "none";
		entryGraphCheck = "not run";
	}

	/** The door the route is stopping at, in world coordinates, or null. */
	public WorldPoint getEntrance()
	{
		return entrance;
	}

	/** Number of loaded objects that could be an entry for this route. */
	public int getEntryCandidates()
	{
		return entryCandidates;
	}

	/** Closest loaded entry candidate to the destination, for diagnostics. */
	public WorldPoint getNearestEntryCandidate()
	{
		return nearestEntryCandidate;
	}

	/** Number of candidates backed by a live traversal action such as Open. */
	public int getActionableEntryCandidates()
	{
		return actionableEntryCandidates;
	}

	/** Closest action-backed entry to the destination, for diagnostics. */
	public WorldPoint getNearestActionableEntry()
	{
		return nearestActionableEntry;
	}

	/** Live collision edges relaxed for the nearest actionable entry. */
	public String getNearestActionableDirections()
	{
		return directions(nearestActionableDirections);
	}

	/** Number of live action-backed entries with an explicit transport edge. */
	public int getVerifiedEntryCandidates()
	{
		return verifiedEntryCandidates;
	}

	/** Closest verified live entry to the destination, for diagnostics. */
	public WorldPoint getNearestVerifiedEntry()
	{
		return nearestVerifiedEntry;
	}

	/** Verified transport edges for the closest such entry. */
	public String getNearestVerifiedDirections()
	{
		return directions(nearestVerifiedDirections);
	}

	/** The PathFinder branch which produced the currently drawn line. */
	public String getRouteDecision()
	{
		return routeDecision;
	}

	/** What happened when verified or live-action edges were added to the graph. */
	public String getEntryGraphCheck()
	{
		return entryGraphCheck;
	}

	private static String directions(int value)
	{
		final StringBuilder directions = new StringBuilder(4);
		if ((value & CollisionDataFlag.BLOCK_MOVEMENT_NORTH) != 0)
		{
			directions.append('N');
		}
		if ((value & CollisionDataFlag.BLOCK_MOVEMENT_EAST) != 0)
		{
			directions.append('E');
		}
		if ((value & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH) != 0)
		{
			directions.append('S');
		}
		if ((value & CollisionDataFlag.BLOCK_MOVEMENT_WEST) != 0)
		{
			directions.append('W');
		}
		return directions.toString();
	}

	private WorldPoint worldPointOf(WorldView view, java.awt.Point at)
	{
		if (at == null)
		{
			return null;
		}
		final LocalPoint local = LocalPoint.fromScene(at.x, at.y, view);
		return local == null ? null : WorldPoint.fromLocalInstance(client, local);
	}

	/** Drop the cached scene data. */
	public void onSceneChanged()
	{
		authoredInstruction = null;
		authoredView = null;
		authoredRoute = false;
		entranceObject = null;
		wayOutFor = null;
		transforms.clear();
		doorsFor = null;
		cachedDoors = null;
		cachedWays = null;
		cachedVerifiedEntries = null;
		doorsPlane = -1;
	}

	/** Drop the cached entry scan when scenery changes inside the same scene. */
	public void onSceneObjectChanged()
	{
		onSceneChanged();
		lastFrom = null;
	}

	/** One object appeared or went away somewhere in the loaded scene. */
	public void onSceneObjectChanged(TileObject object)
	{
		// Register new transformable scenery even when its current state is not an entry.
		if (object != null)
		{
			final ObjectComposition base = client.getObjectDefinition(object.getId());
			if (base != null && base.getImpostorIds() != null)
			{
				final ObjectComposition active = base.getImpostor();
				transforms.record(object.getId(), active == null ? base.getId() : active.getId());
			}
		}
		if (object != null && (openable(object) || looksLikeAWayIn(object)))
		{
			onSceneObjectChanged();
		}
	}

	/** Variables usually have nothing to do with doors; check only tracked transforms. */
	public void onVariablesChanged()
	{
		transforms.invalidate();
	}

	/** Whether the step has turned to its diary task's way there, or back, since this was last asked. */
	public boolean takeRouteTurned()
	{
		final boolean turned = routeTurned;
		routeTurned = false;
		return turned;
	}

	/** Call from a game tick. */
	public void update()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			clear();
			return;
		}

		final QuestHelperSteps.Instruction navigation = tracker.getNavigationInstruction();
		if (navigation != null && (navigation.isInventoryOnly() || navigation.hasQuestRoute()))
		{
			entrance = null;
			entranceObject = null;
			destinationObject = null;
			destinationNpc = null;
			lastTo = null;
			final WorldView view = client.getTopLevelWorldView();
			if (view != null && navigation == authoredInstruction && view == authoredView
				&& view.getBaseX() == authoredBaseX && view.getBaseY() == authoredBaseY
				&& view.getPlane() == authoredPlane) { return; }
			authoredInstruction = navigation;
			authoredView = view;
			authoredRoute = navigation.hasQuestRoute();
			if (view != null)
			{
				authoredBaseX = view.getBaseX();
				authoredBaseY = view.getBaseY();
				authoredPlane = view.getPlane();
			}
			final List<Point> authored = new ArrayList<>();
			if (view != null)
			{
				for (List<Integer> raw : navigation.getLinePoints())
				{
					final WorldPoint point = pointOf(raw);
					if (point == null) { authored.add(new Point(-1, -1)); continue; }
					boolean loaded = false;
					for (WorldPoint mapped : WorldPoint.toLocalInstance(view, point))
					{
						final LocalPoint local = LocalPoint.fromWorld(view, mapped);
						if (local != null && mapped.getPlane() == view.getPlane())
						{
							authored.add(new Point(local.getSceneX(), local.getSceneY()));
							loaded = true;
							break;
						}
					}
					// Preserve an unloaded segment break: never join nonadjacent waypoints.
					if (!loaded) { authored.add(new Point(-1, -1)); }
				}
			}
			path = authored;
			reason = navigation.isInventoryOnly() ? "inventory interaction" : "Quest Helper's marked route";
			return;
		}

		authoredInstruction = null;
		authoredRoute = false;
		final WorldPoint from = RealPoint.of(client, client.getLocalPlayer());
		WorldPoint sought = from == null ? null : outFirst(from, destination(from));
		if (sought != null && WaysOut.outside(from))
		{
			// Upstairs, with stairs up that no walk leads to, as in House on the Hill: the line would end at a cliff.
			final WorldPoint foot = WaysOut.wayUp(sought);
			if (foot != null && cutOff(from, foot)) { sought = null; }
		}
		final WorldPoint to = sought;
		// A different *level* is a real obstacle -- a cellar is reached by its trapdoor and nothing else -- and
		// the approach tracker answers that.
		final boolean below = from != null && to != null && WaysOut.underground(to)
			&& (WaysOut.outside(from) || levelOf(from) != levelOf(to));
		if (from == null || to == null || below && !leadsTo(from, to) || !below && levelOf(from) != levelOf(to))
		{
			nothingToDraw();
			return;
		}

		if (transforms.changed(id ->
		{
			final ObjectComposition raw = client.getObjectDefinition(id);
			final ObjectComposition resolved = raw == null ? null : raw.getImpostor();
			return resolved == null ? id : resolved.getId();
		}))
		{
			onSceneObjectChanged();
		}

		// Standing still is normally reason enough to keep the last answer.
		final LocalPoint drawn = client.getLocalPlayer().getLocalLocation();
		final Point stands = drawn == null ? null : new Point(drawn.getSceneX(), drawn.getSceneY());
		if (entrance == null && from.equals(lastFrom) && to.equals(lastTo) && Objects.equals(stands, lastStands))
		{
			return;
		}
		lastFrom = from;
		lastTo = to;
		lastStands = stands;

		final WorldView view = client.getTopLevelWorldView();
		if (view == null)
		{
			clear();
			return;
		}
		final CollisionData[] maps = view.getCollisionMaps();
		if (maps == null || view.getPlane() < 0 || view.getPlane() >= maps.length || maps[view.getPlane()] == null)
		{
			// Do not cache a failed attempt as a route.
			clear();
			return;
		}

		// The player's live local position stays correct in rotated instances; the canonical wiki coordinate
		// cannot be converted back with fromWorld.
		final LocalPoint start = drawn;
		if (start == null)
		{
			clear();
			return;
		}

		// A destination past the loaded scene used to draw nothing at all, so "Bank at Varrock West" showed a line
		// only once the booths themselves loaded.
		LocalPoint end = destinationObject != null ? destinationObject.getLocalLocation()
			: destinationNpc != null ? destinationNpc.getLocalLocation()
			: LocalPoint.fromWorld(view, to);
		if (end == null)
		{
			end = LocalPoint.fromWorld(view, clampToScene(view, from, to));
		}
		if (end == null)
		{
			clear();
			return;
		}

		final int[][] passable = doors(view);
		describeEntryCandidates(view, to);
		final PathTarget target = sceneTarget(view, end, floor(view, maps[view.getPlane()].getFlags()));
		targetFootprint = target.describe();
		final PathFinder.Route route = route(view, floor(view, maps[view.getPlane()].getFlags()), passable, start, to, target);
		path = route.getPath();
		routeDecision = route.getDecision();
		entryGraphCheck = route.getGraphCheck();
		// Taken from the route every time.
		final TileObject used = PathFinder.ACROSS.equals(routeDecision) ? usable.get(route.getEntrance()) : null;
		// A boat has nobody to ring here: the line ends beside them.
		final boolean boat = used == null && PathFinder.ACROSS.equals(routeDecision);
		entrance = boat ? null : worldPointOf(view, route.getEntrance());
		entranceObject = boat ? null : used != null ? used : entryObjectAt(view, route.getEntrance());
		entranceOtherHalf = boat || used != null ? null : otherHalf(view, route.getEntrance());
		// The ground under a tripwire is open, so the line runs over it like over any other: it comes before a door.
		final Point wire = firstOn(path, at -> offersAnyAction(entryObjectAt(view, at), STEPPED_OVER));
		if (wire != null)
		{
			entrance = worldPointOf(view, wire);
			entranceObject = entryObjectAt(view, wire);
			entranceOtherHalf = null;
		}
		entranceName = nameOf(entranceObject);
		explainShortfall(to, route);
	}

	/** The first tile of the line after the one stood on that is one of these, or null. */
	static Point firstOn(List<Point> path, Predicate<Point> one)
	{
		return path.stream().skip(1).filter(one).findFirst().orElse(null);
	}

	private String nameOf(TileObject object)
	{
		final ObjectComposition definition = object == null ? null : SceneObjects.definitionOf(client, object);
		final String name = definition == null ? null : definition.getName();
		return name == null || name.isEmpty() || "null".equals(name) ? null : name;
	}

	private TileObject otherHalf(WorldView view, Point at)
	{
		if (!(entranceObject instanceof WallObject)) { return null; }
		final int facing = ((WallObject) entranceObject).getOrientationA();
		for (Point beside : besideDoor(at, facing))
		{
			final TileObject other = entryObjectAt(view, beside);
			if (other instanceof WallObject && ((WallObject) other).getOrientationA() == facing) { return other; }
		}
		return null;
	}

	/** The tiles a door goes on to: a wall facing west or east runs north to south. */
	static List<Point> besideDoor(Point at, int facing)
	{
		final List<Point> beside = new ArrayList<>();
		final boolean acrossX = (facing & 5) != 0;
		for (int step = -1; step <= 1; step += 2)
		{
			final Point next = acrossX ? new Point(at.x, at.y + step) : new Point(at.x + step, at.y);
			if (next.x >= 0 && next.y >= 0 && next.x < Constants.SCENE_SIZE && next.y < Constants.SCENE_SIZE)
			{
				beside.add(next);
			}
		}
		return beside;
	}

	private void explainShortfall(WorldPoint to, PathFinder.Route route)
	{
		if (destinationObject == null || route.getEntrance() != null
			|| "strict target".equals(route.getDecision()) || !WaysOut.underground(to))
		{
			lastShortfall = null;
			return;
		}
		final String said = to + ": " + route.getDecision() + "; " + route.getGraphCheck();
		if (!said.equals(lastShortfall))
		{
			lastShortfall = said;
			log.info("no way through to {}", said);
		}
	}

	private TileObject entryObjectAt(WorldView view, Point at)
	{
		if (at == null)
		{
			return null;
		}
		final Tile[][][] tiles = view.getScene().getTiles();
		final int plane = view.getPlane();
		if (tiles == null || plane < 0 || plane >= tiles.length || tiles[plane] == null
			|| tiles[plane][at.x] == null)
		{
			return null;
		}
		final Tile tile = tiles[plane][at.x][at.y];
		if (tile == null)
		{
			return null;
		}
		if (isActionableEntry(tile.getWallObject()))
		{
			return tile.getWallObject();
		}
		if (isActionableEntry(tile.getDecorativeObject()))
		{
			return tile.getDecorativeObject();
		}
		if (isActionableEntry(tile.getGroundObject()))
		{
			return tile.getGroundObject();
		}
		final GameObject[] objects = tile.getGameObjects();
		if (objects != null)
		{
			for (GameObject object : objects)
			{
				if (isActionableEntry(object))
				{
					return object;
				}
			}
		}
		return null;
	}

	private PathTarget sceneTarget(WorldView view, LocalPoint end, int[][] flags)
	{
		if (destinationObject instanceof GameObject)
		{
			final GameObject object = (GameObject) destinationObject;
			final net.runelite.api.Point min = object.getSceneMinLocation();
			final net.runelite.api.Point max = object.getSceneMaxLocation();
			if (min != null && max != null)
			{
				return PathTarget.object(min.getX(), min.getY(), max.getX(), max.getY());
			}
		}
		if (destinationNpc != null)
		{
			final WorldArea area = destinationNpc.getWorldArea();
			final LocalPoint min = area == null ? null
				: LocalPoint.fromWorld(view, area.toWorldPoint());
			if (min != null)
			{
				return PathTarget.object(min.getSceneX(), min.getSceneY(),
					min.getSceneX() + area.getWidth() - 1,
					min.getSceneY() + area.getHeight() - 1);
			}
		}
		if (destinationObject instanceof WallObject)
		{
			return PathTarget.wall(end.getSceneX(), end.getSceneY());
		}
		if (destinationObject != null || destinationNpc != null)
		{
			return PathTarget.object(end.getSceneX(), end.getSceneY(),
				end.getSceneX(), end.getSceneY());
		}
		return PathTarget.location(flags, end.getSceneX(), end.getSceneY());
	}

	private void describeEntryCandidates(WorldView view, WorldPoint target)
	{
		entryCandidates = 0;
		nearestEntryCandidate = null;
		actionableEntryCandidates = 0;
		nearestActionableEntry = null;
		nearestActionableDirections = 0;
		verifiedEntryCandidates = 0;
		nearestVerifiedEntry = null;
		nearestVerifiedDirections = 0;
		if (cachedWays == null || target == null)
		{
			return;
		}

		int nearestDistance = Integer.MAX_VALUE;
		int nearestActionableDistance = Integer.MAX_VALUE;
		int nearestVerifiedDistance = Integer.MAX_VALUE;
		for (int x = 0; x < Constants.SCENE_SIZE; x++)
		{
			for (int y = 0; y < Constants.SCENE_SIZE; y++)
			{
				if (cachedWays[x][y] == 0)
				{
					continue;
				}
				entryCandidates++;
				final WorldPoint candidate = worldPointOf(view, new Point(x, y));
				if (candidate == null || candidate.getPlane() != target.getPlane())
				{
					continue;
				}
				final int distance = Math.abs(candidate.getX() - target.getX())
					+ Math.abs(candidate.getY() - target.getY());
				if (distance < nearestDistance)
				{
					nearestDistance = distance;
					nearestEntryCandidate = candidate;
				}
				if (cachedDoors != null && cachedDoors[x][y] != 0)
				{
					actionableEntryCandidates++;
					if (distance < nearestActionableDistance)
					{
						nearestActionableDistance = distance;
						nearestActionableEntry = candidate;
						nearestActionableDirections = cachedDoors[x][y];
					}
				}
				if (cachedVerifiedEntries != null && cachedVerifiedEntries[x][y] != 0)
				{
					verifiedEntryCandidates++;
					if (distance < nearestVerifiedDistance)
					{
						nearestVerifiedDistance = distance;
						nearestVerifiedEntry = candidate;
						nearestVerifiedDirections = cachedVerifiedEntries[x][y];
					}
				}
			}
		}
	}

	private boolean leadsTo(WorldPoint from, WorldPoint to)
	{
		final WalkMap.Distances known = distances(to);
		return known != null && known.from(from.getX(), from.getY()) >= 0;
	}

	private PathFinder.Route route(WorldView view, int[][] flags, int[][] doors, LocalPoint start, WorldPoint to,
		PathTarget target)
	{
		final int x = to.getX() - view.getBaseX();
		final int y = to.getY() - view.getBaseY();
		final boolean loaded = view.isInstance() || destinationObject != null || destinationNpc != null
			|| !PathFinder.beyond(x, y);
		usable.clear();
		PathFinder.Route route = null;
		if (!view.isInstance() && view.getPlane() == 0)
		{
			final WalkMap.Distances known = distances(to);
			// Over the sea, or somewhere the map does not know: as far as the scene shows.
			final boolean walked = known != null
				&& known.from(view.getBaseX() + start.getSceneX(), view.getBaseY() + start.getSceneY()) >= 0;
			route = PathFinder.choose(flags, doors, cachedWays, cachedVerifiedEntries,
				walked ? jumps(view, known) : Collections.emptyList(), start.getSceneX(), start.getSceneY(),
				loaded ? target : null, walked ? known.in(view.getBaseX(), view.getBaseY()) : null);
		}
		return route != null ? route : PathFinder.routeTo(flags, doors, cachedWays, cachedVerifiedEntries,
			start.getSceneX(), start.getSceneY(), target);
	}

	private List<int[]> jumps(WorldView view, WalkMap.Distances known)
	{
		final List<int[]> found = new ArrayList<>();
		for (WalkMap.Crossing one : walkMap.onTheWay(known, view.getBaseX(), view.getBaseY(), Constants.SCENE_SIZE))
		{
			final Point from = new Point(one.fromX - view.getBaseX(), one.fromY - view.getBaseY());
			final TileObject object = one.object < 0 ? null : standing(view, from, one.object);
			if (object != null || one.object < 0)
			{
				if (object != null) { usable.put(from, object); }
				found.add(new int[]{from.x, from.y, one.toX - view.getBaseX(), one.toY - view.getBaseY()});
			}
		}
		return found;
	}

	private TileObject standing(WorldView view, Point by, int id)
	{
		final Tile[][] tiles = view.getScene().getTiles()[view.getPlane()];
		final ObjectComposition open = client.getObjectDefinition(id);
		TileObject lid = null;
		TileObject best = null;
		int closest = Integer.MAX_VALUE;
		for (int x = Math.max(0, by.x - BESIDE); x <= Math.min(Constants.SCENE_SIZE - 1, by.x + BESIDE); x++)
		{
			for (int y = Math.max(0, by.y - BESIDE); y <= Math.min(Constants.SCENE_SIZE - 1, by.y + BESIDE); y++)
			{
				final Tile tile = tiles[x][y];
				final int away = Math.abs(x - by.x) + Math.abs(y - by.y);
				if (tile == null || away >= closest) { continue; }
				final List<TileObject> here = new ArrayList<>();
				here.add(tile.getWallObject());
				here.add(tile.getGroundObject());
				here.add(tile.getDecorativeObject());
				if (tile.getGameObjects() != null) { Collections.addAll(here, tile.getGameObjects()); }
				for (TileObject object : here)
				{
					if (object == null) { continue; }
					final ObjectComposition now = SceneObjects.definitionOf(client, object);
					if (object.getId() == id || now != null && now.getId() == id)
					{
						best = object;
						closest = away;
					}
					else if (isLid(now, open)) { lid = object; }
				}
			}
		}
		return best != null ? best : lid;
	}

	private static boolean isLid(ObjectComposition now, ObjectComposition open)
	{
		return now != null && open != null && LIDS.contains(now.getName()) && now.getName().equals(open.getName())
			&& now.getActions() != null && Arrays.asList(now.getActions()).contains("Open");
	}

	private WalkMap.Distances distances(WorldPoint to)
	{
		final WalkMap.Distances ready = distances.get(to);
		if (ready != null || !beingWorkedOut.add(to)) { return ready; }
		executor.execute(() ->
		{
			WalkMap map = walkMap;
			if (map == null) { map = walkMap = WalkMap.load(); }
			final WalkMap.Distances found = map.to(to.getX(), to.getY());
			clientThread.invoke(() ->
			{
				beingWorkedOut.remove(to);
				distances.put(to, found);
				lastFrom = null;
			});
		});
		return null;
	}

	private static WorldPoint clampToScene(WorldView view, WorldPoint from, WorldPoint to)
	{
		final int steps = Math.max(
			Math.abs(to.getX() - from.getX()), Math.abs(to.getY() - from.getY()));
		if (steps == 0)
		{
			return from;
		}

		WorldPoint best = from;
		for (int i = 1; i <= steps; i++)
		{
			final int x = from.getX() + (to.getX() - from.getX()) * i / steps;
			final int y = from.getY() + (to.getY() - from.getY()) * i / steps;
			final WorldPoint at = new WorldPoint(x, y, from.getPlane());
			if (LocalPoint.fromWorld(view, at) == null)
			{
				break;
			}
			best = at;
		}
		return best;
	}

	private int waysIn(Tile tile, int certain)
	{
		if (certain != 0)
		{
			return certain;
		}
		if (looksLikeAWayIn(tile.getWallObject())
			|| looksLikeAWayIn(tile.getDecorativeObject())
			|| looksLikeAWayIn(tile.getGroundObject()))
		{
			return EVERY_SIDE;
		}
		final GameObject[] objects = tile.getGameObjects();
		if (objects != null)
		{
			for (GameObject object : objects)
			{
				if (looksLikeAWayIn(object))
				{
					return EVERY_SIDE;
				}
			}
		}
		return 0;
	}

	private boolean looksLikeAWayIn(TileObject object)
	{
		if (object == null)
		{
			return false;
		}
		if (offersAnyAction(object, ENTRY_ACTIONS))
		{
			return true;
		}

		final ObjectComposition raw = client.getObjectDefinition(object.getId());
		final ObjectComposition resolved = SceneObjects.definitionOf(client, object);
		if (raw == null && resolved == null)
		{
			return false;
		}
		if (resolved != null && SceneObjects.hasAction(resolved.getActions(), "Close", null)
			&& !offersAnyAction(resolved, PASSABLE_ACTIONS)) { return false; }
		return entryName(raw) || (resolved != raw && entryName(resolved));
	}

	private static boolean entryName(ObjectComposition definition)
	{
		if (definition == null)
		{
			return false;
		}
		final String name = definition.getName();
		return name != null && ENTRY_NAMES.matcher(name).find();
	}

	private static final String[] ENTRY_ACTIONS = {
		"Open", "Slash", "Enter", "Unlock", "Pick-lock", "Push"
	};

	private static final Set<String> STORAGE = Set.of("chest", "drawers", "drawer", "wardrobe", "cupboard",
		"coffin", "sarcophagus", "crate", "crates", "cabinet", "barrel", "sack", "desk", "trunk", "box");

	/** Whether the last word of a name is something to look inside, never to walk through. */
	static boolean isStorage(String name)
	{
		return name != null && STORAGE.contains(name.substring(name.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT));
	}

	private static final String EDGE = String.valueOf((char) 92) + "b";

	private static final java.util.regex.Pattern ENTRY_NAMES =
		java.util.regex.Pattern.compile("(?i)" + EDGE
			+ "(gate|door|stile|fence|web|entrance|archway)" + EDGE);

	private int passableDirections(Tile tile, int[][] collision)
	{
		// A door is a wall that opens, and it opens in one direction.
		final WallObject wall = tile.getWallObject();
		if (openable(wall) || offersAnyAction(wall, WALL_ACTIONS))
		{
			final int orientation = sideOf(wall.getOrientationA())
				| sideOf(wall.getOrientationB());
			final LocalPoint at = tile.getLocalLocation();
			if (at != null)
			{
				final int blocked = collisionSides(collision,
					at.getSceneX(), at.getSceneY(), orientation);
				if (blocked != 0)
				{
					return blocked;
				}
			}
			return orientation;
		}

		// A gate is often a game object rather than a wall, and a fence offers "Climb-over" rather than "Open".
		if (openable(tile.getDecorativeObject()) || openable(tile.getGroundObject()))
		{
			return EVERY_SIDE;
		}
		final GameObject[] objects = tile.getGameObjects();
		if (objects != null)
		{
			for (GameObject object : objects)
			{
				if (openable(object))
				{
					return EVERY_SIDE;
				}
			}
		}
		return 0;
	}

	/** The bitfield reading, for a test. */
	static int sidesOfForTest(int orientation)
	{
		return sideOf(orientation);
	}

	/** The collision edge selected for an oriented wall, for a test. */
	static int collisionSidesForTest(int[][] collision, int x, int y, int orientation)
	{
		return collisionSides(collision, x, y, sideOf(orientation));
	}

	private static int collisionSides(int[][] flags, int x, int y, int orientation)
	{
		if (flags == null || x < 0 || y < 0 || x >= flags.length
			|| flags[x] == null || y >= flags[x].length)
		{
			return 0;
		}

		int axis = 0;
		if ((orientation & (CollisionDataFlag.BLOCK_MOVEMENT_NORTH
			| CollisionDataFlag.BLOCK_MOVEMENT_SOUTH)) != 0)
		{
			axis |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH
				| CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
		}
		if ((orientation & (CollisionDataFlag.BLOCK_MOVEMENT_EAST
			| CollisionDataFlag.BLOCK_MOVEMENT_WEST)) != 0)
		{
			axis |= CollisionDataFlag.BLOCK_MOVEMENT_EAST
				| CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		}

		int blocked = flags[x][y] & EVERY_SIDE;
		if (y + 1 < flags[x].length
			&& (flags[x][y + 1] & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH) != 0)
		{
			blocked |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
		}
		if (y > 0
			&& (flags[x][y - 1] & CollisionDataFlag.BLOCK_MOVEMENT_NORTH) != 0)
		{
			blocked |= CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
		}
		if (x + 1 < flags.length && flags[x + 1] != null
			&& y < flags[x + 1].length
			&& (flags[x + 1][y] & CollisionDataFlag.BLOCK_MOVEMENT_WEST) != 0)
		{
			blocked |= CollisionDataFlag.BLOCK_MOVEMENT_EAST;
		}
		if (x > 0 && flags[x - 1] != null && y < flags[x - 1].length
			&& (flags[x - 1][y] & CollisionDataFlag.BLOCK_MOVEMENT_EAST) != 0)
		{
			blocked |= CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		}
		return blocked & axis;
	}

	private static int sideOf(int orientation)
	{
		int sides = 0;
		if ((orientation & 1) != 0)
		{
			sides |= CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		}
		if ((orientation & 2) != 0)
		{
			sides |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
		}
		if ((orientation & 4) != 0)
		{
			sides |= CollisionDataFlag.BLOCK_MOVEMENT_EAST;
		}
		if ((orientation & 8) != 0)
		{
			sides |= CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
		}
		return sides;
	}

	private static final int EVERY_SIDE =
		CollisionDataFlag.BLOCK_MOVEMENT_NORTH | CollisionDataFlag.BLOCK_MOVEMENT_EAST
			| CollisionDataFlag.BLOCK_MOVEMENT_SOUTH | CollisionDataFlag.BLOCK_MOVEMENT_WEST;

	private boolean openable(TileObject object)
	{
		return offersAnyAction(object, PASSABLE_ACTIONS);
	}

	/** Whether this loaded object is something the entrance highlight may mark. */
	public boolean isActionableEntry(TileObject object)
	{
		return openable(object) || object instanceof WallObject && offersAnyAction(object, WALL_ACTIONS);
	}

	private boolean offersAnyAction(TileObject object, String[] verbs)
	{
		if (object == null)
		{
			return false;
		}
		final ObjectComposition raw = client.getObjectDefinition(object.getId());
		final ObjectComposition resolved = SceneObjects.definitionOf(client, object);
		if (raw != null && raw.getImpostorIds() != null)
		{
			transforms.record(raw.getId(), resolved == null ? raw.getId() : resolved.getId());
		}
		// An explicit live Close state wins over a base definition's stale Open.
		if (resolved != null && resolved != raw
			&& SceneObjects.hasAction(resolved.getActions(), "Close", null)
			&& !offersAnyAction(resolved, verbs))
		{
			return false;
		}
		return offersAnyAction(raw, verbs)
			|| (resolved != raw && offersAnyAction(resolved, verbs));
	}

	private static boolean offersAnyAction(ObjectComposition definition, String[] verbs)
	{
		if (definition == null || isStorage(definition.getName()))
		{
			return false;
		}
		for (String verb : verbs)
		{
			if (SceneObjects.hasAction(definition.getActions(), verb, null))
			{
				return true;
			}
		}
		return false;
	}

	/** What a door, gate, fence or stile offers when it can be crossed. */
	private static final String[] STEPPED_OVER = {"Step-over"};

	private static final String[] WALL_ACTIONS = {"Push", "Push-through", "Picklock", "Pick-lock"};

	private static final String[] PASSABLE_ACTIONS = {
		"Open", "Slash", "Pass", "Pass-through", "Go-through", "Walk-through",
		"Climb-through", "Climb-over", "Climb over", "Climb-under",
		"Squeeze-through", "Squeeze-past", "Jump-over", "Jump over", "Cross", "Step-over",
	};

	private int[][] doors(WorldView view)
	{
		if (doorsFor == view.getScene() && doorsPlane == view.getPlane())
		{
			return cachedDoors;
		}
		buildDoorMasks(view);
		cachedVerifiedEntries = null;
		applyKnownEntryDirections(view);
		doorsFor = view.getScene();
		doorsPlane = view.getPlane();
		return cachedDoors;
	}

	private void applyKnownEntryDirections(WorldView view)
	{
		if (cachedDoors == null)
		{
			return;
		}
		for (int x = 0; x < Constants.SCENE_SIZE; x++)
		{
			for (int y = 0; y < Constants.SCENE_SIZE; y++)
			{
				if (cachedDoors[x][y] == 0)
				{
					continue;
				}
				final WorldPoint point = worldPointOf(view, new Point(x, y));
				final int known = KnownEntryTransports.directionsAt(point);
				if (known == 0)
				{
					continue;
				}
				if (cachedVerifiedEntries == null)
				{
					cachedVerifiedEntries =
						new int[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
				}
				cachedVerifiedEntries[x][y] = known;
				cachedDoors[x][y] |= known;
			}
		}
	}

	private void buildDoorMasks(WorldView view)
	{
		cachedDoors = null;
		cachedWays = null;
		final Tile[][][] tiles = view.getScene().getTiles();
		final int plane = view.getPlane();
		if (tiles == null || plane >= tiles.length || tiles[plane] == null)
		{
			return;
		}

		final CollisionData[] maps = view.getCollisionMaps();
		final int[][] collision = maps != null && plane < maps.length && maps[plane] != null
			? maps[plane].getFlags() : null;
		for (Tile[] column : tiles[plane])
		{
			if (column == null)
			{
				continue;
			}
			for (Tile tile : column)
			{
				if (tile == null)
				{
					continue;
				}
				// Compute actions/orientation once.
				final int through = passableDirections(tile, collision);
				final int possible = waysIn(tile, through);
				if (possible == 0)
				{
					continue;
				}
				final LocalPoint at = tile.getLocalLocation();
				if (at != null)
				{
					if (cachedWays == null)
					{
						cachedWays = new int[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
					}
					cachedWays[at.getSceneX()][at.getSceneY()] |= possible;
					if (through != 0)
					{
						if (cachedDoors == null)
						{
							cachedDoors = new int[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
						}
						cachedDoors[at.getSceneX()][at.getSceneY()] |= through;
					}
				}
			}
		}
	}

	/** How far up or down a point is, counting the underground as below ground. */
	public static int levelOf(WorldPoint point)
	{
		return point.getY() >= UNDERGROUND_Y ? -1 : 0;
	}

	private static final int UNDERGROUND_Y = 6400;

	private static WorldPoint pointOf(List<Integer> raw)
	{
		return raw == null || raw.size() < 3
			? null
			: new WorldPoint(raw.get(0), raw.get(1), raw.get(2));
	}

	private static final int PLANE_COST = 48;

	/** Whichever of these coordinates the player is closest to. */
	static WorldPoint nearestOf(List<List<Integer>> points, WorldPoint from)
	{
		return nearestOf(points, from, from);
	}

	/** @param surface where the player comes out, which is what outdoor places are near to */
	static WorldPoint nearestOf(List<List<Integer>> points, WorldPoint from, WorldPoint surface)
	{
		WorldPoint best = null;
		int closest = Integer.MAX_VALUE;
		for (List<Integer> raw : points)
		{
			if (raw == null || raw.size() < 3)
			{
				continue;
			}
			final WorldPoint candidate = new WorldPoint(raw.get(0), raw.get(1), raw.get(2));
			if (from == null)
			{
				return candidate;
			}
			// A coordinate on another floor is still a destination; the approach tracker takes over once the
			// player is close enough for stairs to matter.
			final boolean below = WaysOut.underground(candidate);
			final WorldPoint start = below ? from : surface;
			// From above ground a cave is as far off as the ground over it.
			final WorldPoint over = below && WaysOut.outside(from) && candidate.getY() >= UNDERGROUND_Y
				? candidate.dy(-UNDERGROUND_Y) : candidate;
			final int away = over.distanceTo2D(start)
				+ Math.abs(candidate.getPlane() - start.getPlane()) * PLANE_COST;
			if (away < closest)
			{
				closest = away;
				best = candidate;
			}
		}
		return best;
	}

	private WorldPoint outFirst(WorldPoint from, WorldPoint to)
	{
		if (to == null || destinationObject != null || destinationNpc != null || WaysOut.teleports(tracker.getStep())
			|| !WaysOut.leaving(from, to) && !(WaysOut.underground(from) && WaysOut.underground(to) && cutOff(from, to)
				&& roundByOutside(distances(to), wayOut(from, null))))
		{
			return to;
		}
		// Keldagrim to the Blast Furnace, and the cart tunnels: one cave to the next, with no going outside.
		if (WaysOut.underground(from) && WaysOut.underground(to))
		{
			// Not before the map has answered: the wrong exit would stay marked until the player moves.
			if (distances(to) == null) { return null; }
			if (leadsTo(from, to)) { return to; }
		}
		// The same upstairs: the nearest stairs would stay marked until the player moves.
		if (WaysOut.outside(to) && distances(to) == null) { return null; }
		WaysOut.Way way = wayOut(from, to);
		boolean wayOutWalked = way != null && walkedOut.getOrDefault(way, false);
		if (!wayOutWalked && WaysOut.underground(from) && from.getPlane() == 0)
		{
			final WaysOut.Way beyond = wayOutBeyond(from, WaysOut.wilderness(to));
			if (toBeyond == null && !beyondWays.isEmpty()) { return null; }
			if (beyond != null)
			{
				way = beyond;
				wayOutWalked = true;
			}
		}
		if (way != null && !wayOutWalked && from.getPlane() == 0 && way.getFrom().getPlane() == 0
			&& distances(way.getFrom()) == null) { return null; }
		// A way out seen from no loaded tile may be round the corner, or in another cave altogether.
		if (way != null && !wayOutWalked && cutOff(from, way.getFrom())) { return to; }
		final TileObject object = approachTracker.leaveBy(way, from);
		if (object != null)
		{
			destinationObject = object;
			return said("the way out", RealPoint.of(client, object.getWorldLocation()));
		}
		return way == null ? to : said("the way out", way.getFrom());
	}

	/**
	 * Whether a place in what looks like the same dungeon is reached from outside it: the H.A.M. cave runs up to
	 * the cellar of Lumbridge Castle with rock between.
	 */
	static boolean roundByOutside(WalkMap.Distances known, WaysOut.Way way)
	{
		return known != null && way != null && WaysOut.outside(way.getTo())
			&& known.from(way.getTo().getX(), way.getTo().getY()) >= 0;
	}

	private WaysOut.Way wayOut(WorldPoint from, WorldPoint to)
	{
		if (WaysOut.outside(from))
		{
			return null;
		}
		final WalkMap.Distances known = to == null || !WaysOut.outside(to) ? null : distances(to);
		if (!from.equals(wayOutFor))
		{
			waysOut.clear();
			wayOutFor = from;
		}
		final List<Object> asked = Arrays.asList(to, known);
		if (!waysOut.containsKey(asked))
		{
			final ToIntFunction<WorldPoint> walk = stepsInScene();
			if (walk == null) { return null; }
			waysOut.put(asked, WaysOut.choose(from, walk, at -> known == null ? 0
				: WaysOut.outside(at) ? known.from(at.getX(), at.getY()) : at.distanceTo2D(to), to != null && WaysOut.wilderness(to)));
			walkedOut.put(waysOut.get(asked), waysOut.get(asked) != null && walk.applyAsInt(waysOut.get(asked).getFrom()) >= 0);
		}
		return waysOut.get(asked);
	}

	private WaysOut.Way wayOutBeyond(WorldPoint from, boolean toWilderness)
	{
		if (beyondFrom == null || beyondFrom.distanceTo2D(from) > SAME_CAVE || beyondToWilderness != toWilderness)
		{
			final List<WaysOut.Way> ways = WaysOut.outOfCave(from, toWilderness);
			beyondFrom = from;
			beyondToWilderness = toWilderness;
			beyondWays = ways;
			toBeyond = null;
			if (ways.isEmpty()) { return null; }
			final List<WorldPoint> feet = new ArrayList<>();
			ways.forEach(way -> feet.add(way.getFrom()));
			executor.execute(() ->
			{
				WalkMap map = walkMap;
				if (map == null) { map = walkMap = WalkMap.load(); }
				final WalkMap.Distances found = map.toNearest(feet);
				clientThread.invoke(() ->
				{
					if (ways != beyondWays) { return; }
					toBeyond = found;
					lastFrom = null;
				});
			});
		}
		final int which = toBeyond == null ? -1 : toBeyond.nearest(from.getX(), from.getY());
		return which < 0 ? null : beyondWays.get(which);
	}

	private static final int SAME_CAVE = 64;
	private WorldPoint beyondFrom;
	private boolean beyondToWilderness;
	private List<WaysOut.Way> beyondWays = Collections.emptyList();
	private WalkMap.Distances toBeyond;

	private final Map<List<Object>, WaysOut.Way> waysOut = new HashMap<>();
	private final Map<WaysOut.Way, Boolean> walkedOut = new HashMap<>();

	private static int[][] floor(WorldView view, int[][] flags)
	{
		final int plane = view.getPlane();
		final Tile[][][] tiles = plane == 0 ? null : view.getScene().getTiles();
		return tiles == null || plane >= tiles.length || tiles[plane] == null ? flags : withoutAir(flags, tiles[plane]);
	}

	static int[][] withoutAir(int[][] flags, Tile[][] tiles)
	{
		final int[][] solid = new int[flags.length][];
		for (int x = 0; x < flags.length; x++)
		{
			solid[x] = flags[x].clone();
			for (int y = 0; y < solid[x].length; y++)
			{
				if (x < tiles.length && tiles[x] != null && y < tiles[x].length && tiles[x][y] == null)
				{
					solid[x][y] |= CollisionDataFlag.BLOCK_MOVEMENT_FULL;
				}
			}
		}
		return solid;
	}

	private ToIntFunction<WorldPoint> stepsInScene()
	{
		final WorldView view = client.getTopLevelWorldView();
		final CollisionData[] maps = view == null ? null : view.getCollisionMaps();
		final LocalPoint at = client.getLocalPlayer().getLocalLocation();
		if (maps == null || at == null || view.getPlane() < 0 || view.getPlane() >= maps.length
			|| maps[view.getPlane()] == null)
		{
			return null;
		}
		final int[] steps = PathFinder.flood(floor(view, maps[view.getPlane()].getFlags()), doors(view),
			at.getSceneX(), at.getSceneY());
		return point ->
		{
			int best = -1;
			for (WorldPoint mapped : WorldPoint.toLocalInstance(view, point))
			{
				final LocalPoint local = mapped.getPlane() != view.getPlane() ? null
					: LocalPoint.fromWorld(view, mapped);
				final int cost = local == null ? -1
					: PathFinder.costAt(steps, local.getSceneX(), local.getSceneY());
				if (cost >= 0 && (best < 0 || cost < best))
				{
					best = cost;
				}
			}
			return best;
		};
	}

	private WorldPoint destination(WorldPoint from)
	{
		reason = "nothing";
		destinationObject = null;
		destinationNpc = null;
		final Step step = tracker.getStep();
		if (step == null)
		{
			return null;
		}

		final Target target = step.getTarget();
		if (step.isDiaryRoute())
		{
			final WorldPoint place = nearestOf(target.getPoints(), from);
			// Not known yet, or from a tile the map has no ground on, it stays as it is.
			if (place != null && distances(place) != null && canSay(from, place)
				&& tracker.followDiary(!leadsTo(from, place)))
			{
				routeTurned = true;
				return null;
			}
		}

		// On another floor there is no walkable route to the target itself, so the route that matters is the one
		// to the stairs.
		final TileObject approach = approachTracker.getApproach();
		if (approach != null && step.getApproach() == null && WaysOut.outside(from))
		{
			// The nearest stairs are only a guess: the museum's are nearer to the sewers than the manhole is.
			final WorldPoint place = nearestOf(step.getPlaces(), from);
			final WalkMap.Distances known = place == null || !WaysOut.underground(place) ? null : distances(place);
			if (place != null && WaysOut.underground(place)
				&& (known == null || known.from(from.getX(), from.getY()) >= 0))
			{
				approachTracker.dropGuess();
				return said("the way down to it", place);
			}
		}
		if (approach != null)
		{
			final WorldPoint foot = RealPoint.of(client, approach.getWorldLocation());
			// The ladder in House on the Hill, seen from the foot of the hill: a line there ends at a cliff.
			if (WaysOut.outside(from) && cutOff(from, foot)) { return null; }
			destinationObject = approach;
			return said("the way up or down", foot);
		}

		// Quest Helper's coordinate before the guide's anything, where it is speaking: a loaded match below is now
		// its own thing, because the scene tracker stops looking for the guide's target once an instruction is in
		// force -- but the guide's destination further down is still the town the step mentions, and that is the
		// vaguer answer on a quest step.
		if (tracker.getActiveTravel() != null && step.isByRing())
		{
			final WorldPoint ring = tracker.getActiveTravel().nearestOrigin(from);
			final WalkMap.Distances known = ring == null ? null : distances(ring);
			if (known != null && canSay(from, ring) && known.fencedOff(from.getX(), from.getY()))
			{
				step.shutRing(ring);
				tracker.lookAgain();
				return null;
			}
		}
		final WorldPoint stop = tracker.getActiveTravel() == null ? step.getStop() : null;
		final List<NPC> npcs = tracker.getNpcs();
		if (!npcs.isEmpty())
		{
			destinationNpc = nearest(npcs, npc -> RealPoint.of(client, npc), from);
			return said("an npc in the scene", RealPoint.of(client, destinationNpc));
		}
		final List<TileObject> objects = tracker.getObjects();
		// On a course marked whole, the first of them is not the next of them.
		if (!objects.isEmpty() && step.getCourse() != null
			&& tracker.getNavigationInstruction() != null && tracker.getNavigationInstruction().isSpread())
		{
			return said("a course whose obstacles are all marked", null);
		}
		final TileObject near = nearestObject(step, objects, stop, from);
		if (near != null)
		{
			destinationObject = near;
			return said("scenery in the scene",
				RealPoint.of(client, destinationObject.getWorldLocation()));
		}
		if (stop != null)
		{
			// Upstairs, it is the foot of the stairs that can be walked to.
			final WorldPoint foot = WaysOut.outside(from) ? WaysOut.wayUp(stop) : null;
			final WorldPoint to = foot == null ? stop : foot;
			// No way the map knows, as up to House on the Hill: a line straight at it would end at a cliff.
			return said("the next of its places", cutOff(from, to) ? null : to);
		}

		// Quest Helper's own coordinate for what the game is waiting on.
		final QuestHelperSteps.Instruction instruction = tracker.getNavigationInstruction();
		if (instruction != null)
		{
			final WorldPoint at = pointOf(instruction.getPoint());
			if (at != null)
			{
				return said("quest helper's coordinate", at);
			}
		}

		// Distances outdoors are measured from where the player comes out.
		final WorldPoint surface = WaysOut.surface(from, wayOut(from, null));

		// Board the transport before aiming at its arrival town.
		if (tracker.getActiveTravel() != null)
		{
			return said("the departure dock", tracker.getActiveTravel().nearestOrigin(surface));
		}

		// A dungeon has no walkable line from the surface, so route to its recorded entrance.
		final WorldPoint wayIn = recordedEntrance(step, from);
		if (wayIn != null)
		{
			return said("the recorded way in", wayIn);
		}

		// The nearest of them, not the first.
		if (target != null)
		{
			final WorldPoint nearest = nearestByWalk(target.getPoints(), from, surface);
			if (nearest != null || target.getPoints().size() > 1)
			{
				return said(target.isScattered()
					? "the nearest of the target's coordinates"
					: "the target's own coordinate", nearest);
			}
		}

		// "Travel to Port Piscarilius" names a place, not a thing in the scene.
		final Destination place = step.getDestination();
		if (place != null && !place.isAmbiguous())
		{
			// Several only where any will do: "bank anywhere" is every bank.
			final WorldPoint nearest = nearestToWalkTo(place.getPoints(), from, surface);
			final TileObject stairs = nearest == null || place.getPoints().size() < 2 ? null : approachTracker.climbTo(nearest, from);
			if (stairs != null)
			{
				destinationObject = stairs;
				return said("the way up or down", RealPoint.of(client, stairs.getWorldLocation()));
			}
			if (nearest != null || place.getPoints().size() > 1) { return said("the place the step names", nearest); }
		}

		// Last: the nearest shop that sells what the step says to buy.
		final List<List<Integer>> selling = selling(step);
		if (!selling.isEmpty())
		{
			return said("the nearest shop that sells it", nearestByWalk(selling, from, surface));
		}

		// Only into silence, like the world map marker: the nearest place the step's item lies on the ground.
		return said("where the item lies", nearestByWalk(lying(step), from, surface));
	}

	private static final int CLEARLY = 4;

	/** The nearest of them, but the one already led to unless another is clearly nearer. */
	static <T> T nearest(List<T> things, Function<T, WorldPoint> where, WorldPoint from, T led)
	{
		return nearest(things, where, at -> straight(from, at), led);
	}

	static <T> T nearest(List<T> things, Function<T, WorldPoint> where, ToIntFunction<WorldPoint> far, T led)
	{
		T best = null;
		int closest = Integer.MAX_VALUE;
		int still = Integer.MAX_VALUE;
		for (T thing : things)
		{
			final WorldPoint at = where.apply(thing);
			if (at == null) { continue; }
			final int away = far.applyAsInt(at);
			if (thing == led) { still = away; }
			if (away < closest) { closest = away; best = thing; }
		}
		return still < Integer.MAX_VALUE && still <= closest + CLEARLY ? led : best;
	}

	private static int straight(WorldPoint from, WorldPoint at)
	{
		return at.distanceTo2D(from) + Math.abs(at.getPlane() - from.getPlane()) * PLANE_COST;
	}

	private static final int NO_WALK = 20_000;

	/** How far it is to walk to beside something, doors or no doors. */
	static int walkTo(WorldPoint from, WorldPoint at, ToIntFunction<WorldPoint> steps)
	{
		for (int ring = 0; ring <= ARMS_LENGTH; ring++)
		{
			int best = Integer.MAX_VALUE;
			for (int dx = -ring; dx <= ring; dx++)
			{
				for (int dy = -ring; dy <= ring; dy++)
				{
					if (Math.max(Math.abs(dx), Math.abs(dy)) != ring) { continue; }
					final int cost = steps.applyAsInt(at.dx(dx).dy(dy));
					if (cost >= 0) { best = Math.min(best, cost); }
				}
			}
			if (best < Integer.MAX_VALUE) { return best + ring; }
		}
		return NO_WALK + straight(from, at);
	}

	private static final int ARMS_LENGTH = 3;

	private Object ledTo;

	private <T> T nearest(List<T> things, Function<T, WorldPoint> where, WorldPoint from)
	{
		@SuppressWarnings("unchecked") final T led = things.contains(ledTo) ? (T) ledTo : null;
		final ToIntFunction<WorldPoint> steps = things.size() < 2 ? null : stepsInScene();
		final T best = steps == null ? nearest(things, where, from, led)
			: nearest(things, where, at -> walkTo(from, at, steps), led);
		ledTo = best;
		return best == null && !things.isEmpty() ? things.get(0) : best;
	}

	private final Set<WorldPoint> noWay = new HashSet<>();
	private Step noWayFor;

	private TileObject nearestObject(Step step, List<TileObject> objects, WorldPoint stop, WorldPoint from)
	{
		if (step != noWayFor) { noWay.clear(); noWayFor = step; }
		final Function<TileObject, WorldPoint> where = object -> RealPoint.of(client, object.getWorldLocation());
		final List<TileObject> here = new ArrayList<>();
		final List<TileObject> open = new ArrayList<>();
		for (TileObject object : objects)
		{
			final WorldPoint at = where.apply(object);
			if (stop != null && (at == null || at.getPlane() != stop.getPlane() || at.distanceTo2D(stop) > AT_STOP)) { continue; }
			here.add(object);
			if (!noWay.contains(at)) { open.add(object); }
		}
		if (here.isEmpty()) { return null; }
		final TileObject best = nearest(open.isEmpty() ? here : open, where, from);
		final WorldPoint at = where.apply(best);
		if (open.size() > 1 && cutOff(from, at)) { noWay.add(at); }
		return best;
	}

	private WorldPoint nearestToWalkTo(List<List<Integer>> places, WorldPoint from, WorldPoint surface)
	{
		// Upstairs it goes by the foot of the stairs, as an upper bank does: the one at the top of Lumbridge
		// Castle is right there for somebody on the stairs to it, and not further than Shantay Pass.
		final WorldPoint start = from == null || from.getPlane() == 0 || WaysOut.underground(from) ? from : surface;
		if (places.size() < 2 || places.size() > MOST_PLACES || start == null || start.getPlane() != 0 || !WaysOut.outside(start) || WaysOut.wilderness(start))
		{
			return nearestOf(places, from, surface);
		}
		if (!places.equals(severalPlaces))
		{
			final List<WorldPoint> open = new ArrayList<>();
			for (List<Integer> raw : places)
			{
				final WorldPoint one = pointOf(raw);
				if (one != null && !WaysOut.underground(one) && !WaysOut.wilderness(one)) { open.add(one); }
			}
			severalPlaces = places;
			severalOpen = open;
			toSeveral = null;
			nearestOfSeveral = null;
			if (!open.isEmpty()) { workOutNearest(places, open); }
		}
		if (severalOpen.isEmpty()) { return nearestOf(places, from, surface); }
		final WalkMap.Distances known = toSeveral;
		// In a doorway or on a bridge the map has no ground: whatever it was a step ago.
		if (known != null && walkMap.ground(start.getX(), start.getY()))
		{
			final int which = known.nearest(start.getX(), start.getY());
			nearestOfSeveral = which < 0 ? null : severalOpen.get(which);
		}
		// Under the middle of a building there may be no floor to go by.
		return nearestOfSeveral == null && known != null && from.getPlane() != 0 && !walkMap.ground(start.getX(), start.getY())
			? nearestOf(places, from, surface) : nearestOfSeveral;
	}

	private WorldPoint nearestByWalk(List<List<Integer>> places, WorldPoint from, WorldPoint surface)
	{
		final WorldPoint nearest = nearestToWalkTo(places, from, surface);
		return nearest == null && toSeveral != null ? nearestOf(places, from, surface) : nearest;
	}

	private static final int MOST_PLACES = 255;

	private void workOutNearest(List<List<Integer>> places, List<WorldPoint> open)
	{
		final List<WorldPoint> feet = new ArrayList<>();
		for (WorldPoint one : open)
		{
			final WorldPoint foot = one.getPlane() == 0 ? one : WaysOut.wayUp(one);
			feet.add(foot == null ? one : foot);
		}
		executor.execute(() ->
		{
			WalkMap map = walkMap;
			if (map == null) { map = walkMap = WalkMap.load(); }
			final WalkMap.Distances found = map.toNearest(feet);
			clientThread.invoke(() ->
			{
				if (places != severalPlaces) { return; }
				toSeveral = found;
				lastFrom = null;
			});
		});
	}

	private List<List<Integer>> severalPlaces;
	private List<WorldPoint> severalOpen = Collections.emptyList();
	private WalkMap.Distances toSeveral;
	private WorldPoint nearestOfSeveral;

	private static final int AT_STOP = 5;

	private boolean canSay(WorldPoint from, WorldPoint to)
	{
		final WalkMap map = walkMap;
		return map != null && map.ground(from.getX(), from.getY())
			&& (WaysOut.wilderness(to) || !WaysOut.wilderness(from));
	}

	private boolean cutOff(WorldPoint from, WorldPoint to)
	{
		if (to == null || from.getPlane() != 0 || to.getPlane() != 0) { return false; }
		if (!canSay(from, to)) { return false; }
		final WalkMap.Distances known = distances(to);
		return known != null && known.from(from.getX(), from.getY()) < 0;
	}

	/** The step's recorded entrance, when the target is underground and the player is not, or the other way round. */
	static WorldPoint recordedEntrance(Step step, WorldPoint from)
	{
		if (from == null || step.getApproach() == null)
		{
			return null;
		}
		final WorldPoint entrance = pointOf(step.getApproach().getPoint());
		final WorldPoint target = nearestOf(step.getPlaces(), from);
		return entrance != null && target != null
			&& levelOf(target) != levelOf(from) && levelOf(entrance) == levelOf(from)
			? entrance : null;
	}

	/** The closest tile any of the step's ground items lies on, or null. */
	static WorldPoint nearestSpawn(Step step, WorldPoint from)
	{
		return nearestOf(lying(step), from);
	}

	private static List<List<Integer>> lying(Step step)
	{
		final List<List<Integer>> lying = new ArrayList<>();
		for (Step.Spawn spawn : step.getSpawns())
		{
			lying.addAll(spawn.getPoints());
		}
		return lying;
	}

	static QuestHelperSteps.Instruction routingInstruction(Step step,
		QuestHelperSteps.Instruction instruction)
	{
		// Scene matching and map markers give an explicitly named guide target priority.
		return step.navigationInstruction(instruction);
	}

	static WorldPoint nearestSeller(Step step, WorldPoint from, WorldPoint surface)
	{
		return nearestOf(selling(step), from, surface);
	}

	private static List<List<Integer>> selling(Step step)
	{
		final List<List<Integer>> selling = new ArrayList<>();
		for (Step.Seller seller : step.getSellers()) { selling.addAll(seller.getPoints()); }
		return selling;
	}

}
