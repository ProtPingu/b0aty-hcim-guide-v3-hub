// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.CollisionDataFlag;

/** A walkable route between two tiles of the loaded scene. */
public final class PathFinder
{
	/** Visible in diagnostics so a live screenshot identifies this Java build. */
	public static final String ROUTING_REVISION = "footprint routing v3.1";

	/** Scene edge length in tiles. */
	public static final int SCENE = 104;

	private static final int MAX_VISITED = SCENE * SCENE;

	// Clockwise from north.
	private static final int[] DX = {0, 1, 0, -1, 1, 1, -1, -1};
	private static final int[] DY = {1, 0, -1, 0, 1, -1, -1, 1};

	private PathFinder()
	{
	}

	/** @param flags scene collision flags, [x][y] */
	public static List<Point> find(int[][] flags, int startX, int startY, int destX, int destY)
	{
		return find(flags, null, startX, startY, destX, destY);
	}

	/** As above, but treating closed doors as passable. */
	public static List<Point> find(int[][] flags, int[][] doors,
		int startX, int startY, int destX, int destY)
	{
		return find(flags, doors, startX, startY, PathTarget.tile(destX, destY));
	}

	private static List<Point> find(int[][] flags, int[][] doors,
		int startX, int startY, PathTarget target)
	{
		if (flags == null
			|| outside(startX, startY) || target == null || !target.isValid()
			|| flags.length < SCENE)
		{
			return Collections.emptyList();
		}
		if (target.reached(flags, startX, startY))
		{
			return Collections.singletonList(new Point(startX, startY));
		}

		final int[] cameFrom = new int[SCENE * SCENE];
		Arrays.fill(cameFrom, -1);
		final int start = index(startX, startY);
		cameFrom[start] = start;

		// Every tile enters the queue at most once.
		final int[] queue = new int[SCENE * SCENE];
		int head = 0;
		int tail = 1;
		queue[0] = start;
		int layerEnd = 1;
		int distance = 0;

		// The reachable tile that ends up closest to the goal.
		int nearest = start;
		int nearestGap = target.gap(startX, startY);
		int nearestCost = 0;

		while (head < tail)
		{
			if (head == layerEnd)
			{
				distance++;
				layerEnd = tail;
			}
			final int current = queue[head++];
			if (target.reached(flags, current % SCENE, current / SCENE))
			{
				return reconstruct(cameFrom, start, current);
			}
			final int x = current % SCENE;
			final int y = current / SCENE;

			if (closer(current, distance, nearest, nearestGap, nearestCost,
				target))
			{
				nearest = current;
				nearestGap = target.gap(x, y);
				nearestCost = distance;
			}

			for (int dir = 0; dir < DX.length; dir++)
			{
				final int nx = x + DX[dir];
				final int ny = y + DY[dir];
				if (outside(nx, ny) || cameFrom[index(nx, ny)] != -1)
				{
					continue;
				}
				if (!walkable(flags, doors, x, y, nx, ny, dir))
				{
					continue;
				}
				cameFrom[index(nx, ny)] = current;
				queue[tail++] = index(nx, ny);
			}
		}

		// The goal is walled off or off the scene.
		return nearest == start
			? Collections.emptyList()
			: reconstruct(cameFrom, start, nearest);
	}

	/** Approximate three interaction ticks as six running tiles, in addition to crossing. */
	static final int CLOSED_ENTRY_COST = 6;

	private static List<Point> findWithInteractionCost(int[][] flags, int[][] entries,
		int startX, int startY, PathTarget target)
	{
		final int size = SCENE * SCENE;
		final int[] cost = new int[size];
		final int[] previous = new int[size];
		Arrays.fill(cost, Integer.MAX_VALUE);
		Arrays.fill(previous, -1);
		final TileHeap heap = new TileHeap(cost);
		final int start = index(startX, startY);
		cost[start] = 0;
		previous[start] = start;
		heap.offer(start);
		int nearest = start;
		int gap = target.gap(startX, startY);
		while (!heap.isEmpty())
		{
			final int current = heap.remove();
			final int x = current % SCENE;
			final int y = current / SCENE;
			if (target.reached(flags, x, y)) { return reconstruct(previous, start, current); }
			if (closer(current, cost[current], nearest, gap, cost[nearest], target))
			{
				nearest = current;
				gap = target.gap(x, y);
			}
			for (int dir = 0; dir < DX.length; dir++)
			{
				final int nx = x + DX[dir];
				final int ny = y + DY[dir];
				if (outside(nx, ny) || !walkable(flags, entries, x, y, nx, ny, dir)) { continue; }
				final int next = index(nx, ny);
				final int candidate = cost[current] + 1
					+ (walkable(flags, null, x, y, nx, ny, dir) ? 0 : CLOSED_ENTRY_COST);
				if (candidate < cost[next])
				{
					cost[next] = candidate;
					previous[next] = current;
					heap.offer(next);
				}
			}
		}
		return nearest == start ? Collections.emptyList() : reconstruct(previous, start, nearest);
	}

	/** The game blocks the outermost tiles of every scene; these are the last ones that can be stood on. */
	static final int FIRST_OPEN = 1;
	static final int LAST_OPEN = SCENE - 6;
	private static final int EDGE_BAND = 2;

	/** Whether a scene tile can be routed to, or lies past what is loaded. */
	static boolean beyond(int x, int y)
	{
		return x < FIRST_OPEN || y < FIRST_OPEN || x > LAST_OPEN || y > LAST_OPEN;
	}

	private static final int DETOUR = 40;

	/** How far it still is from a tile at the edge of the scene; negative where there is no way on. */
	public interface Remaining
	{
		int from(int x, int y);

		/** Whether that tile is the ground beside the place, or the place itself. */
		default boolean beside(int x, int y) { return false; }
	}

	/** The way out of the scene towards somewhere past it. */
	static Route routeBeyond(int[][] flags, int[][] doors, int[][] verifiedEntries, List<int[]> jumps,
		int startX, int startY, Remaining remaining)
	{
		if (flags == null || flags.length < SCENE || outside(startX, startY)) { return null; }
		final int[][] entries = doors == null ? verifiedEntries : doors;
		final int size = SCENE * SCENE;
		final int[] cost = new int[size];
		final int[] previous = new int[size];
		Arrays.fill(cost, Integer.MAX_VALUE);
		Arrays.fill(previous, -1);
		final TileHeap heap = new TileHeap(cost);
		final int start = index(startX, startY);
		cost[start] = 0;
		previous[start] = start;
		heap.offer(start);
		int best = -1;
		int bestTotal = Integer.MAX_VALUE;
		int bestLeft = Integer.MAX_VALUE;
		final int straight = remaining.from(startX, startY);
		final Map<Integer, List<Integer>> across = new HashMap<>();
		// Boats, and ways down that come out past the scene: the line ends where they start.
		final Set<Integer> ends = new HashSet<>();
		for (int[] jump : jumps)
		{
			if (!outside(jump[0], jump[1]) && outside(jump[2], jump[3])) { ends.add(index(jump[0], jump[1])); }
			if (!outside(jump[0], jump[1]) && !outside(jump[2], jump[3]))
			{
				across.computeIfAbsent(index(jump[0], jump[1]), any -> new ArrayList<>()).add(index(jump[2], jump[3]));
			}
		}
		final int most = straight < 0 ? Integer.MAX_VALUE : straight + DETOUR;
		int furthest = -1;
		int furthestLeft = Integer.MAX_VALUE;
		int beside = -1;
		while (!heap.isEmpty())
		{
			final int current = heap.remove();
			// Nothing further off can still be better: what remains is never less than nothing.
			if (cost[current] > bestTotal) { break; }
			final int x = current % SCENE;
			final int y = current / SCENE;
			final int rest = straight < 0 ? -1 : remaining.from(x, y);
			// The ground beside a place that is walled in.
			if (rest >= 0 && cost[current] + rest <= bestTotal && remaining.beside(x, y))
			{
				beside = current;
				break;
			}
			if (rest >= 0 && rest < furthestLeft && cost[current] + rest <= most)
			{
				furthest = current;
				furthestLeft = rest;
			}
			if (ends.contains(current) || x < FIRST_OPEN + EDGE_BAND || y < FIRST_OPEN + EDGE_BAND
				|| x > LAST_OPEN - EDGE_BAND || y > LAST_OPEN - EDGE_BAND)
			{
				final int left = remaining.from(x, y);
				// Of two ways as long, the one that ends nearer, so that the line heads for the place.
				if (left >= 0 && (cost[current] + left < bestTotal
					|| cost[current] + left == bestTotal && left < bestLeft)
					&& (ends.contains(current) || leadsOut(remaining, x, y, left, EDGE_BAND)))
				{
					best = current;
					bestLeft = left;
					bestTotal = cost[current] + left;
				}
			}
			for (int dir = 0; dir < DX.length; dir++)
			{
				final int nx = x + DX[dir];
				final int ny = y + DY[dir];
				if (outside(nx, ny) || !walkable(flags, entries, x, y, nx, ny, dir)) { continue; }
				final int next = index(nx, ny);
				final int candidate = cost[current] + 1
					+ (walkable(flags, null, x, y, nx, ny, dir) ? 0 : CLOSED_ENTRY_COST);
				if (candidate < cost[next])
				{
					cost[next] = candidate;
					previous[next] = current;
					heap.offer(next);
				}
			}
			for (int next : across.getOrDefault(current, Collections.emptyList()))
			{
				if (cost[current] + 1 + CLOSED_ENTRY_COST < cost[next])
				{
					cost[next] = cost[current] + 1 + CLOSED_ENTRY_COST;
					previous[next] = current;
					heap.offer(next);
				}
			}
		}
		final boolean shut = beside < 0 && furthest >= 0 && bestTotal > most;
		if (beside >= 0) { best = beside; }
		if (shut) { best = furthest; }
		if (best < 0) { return null; }
		final List<Point> through = reconstruct(previous, start, best);
		for (int i = 1; i < through.size(); i++)
		{
			final Point here = through.get(i - 1);
			if (across.getOrDefault(index(here.x, here.y), Collections.emptyList())
				.contains(index(through.get(i).x, through.get(i).y)) && !stepped(flags, entries, here, through.get(i)))
			{
				return new Route(new ArrayList<>(through.subList(0, i)), here, ACROSS, "edge route");
			}
			if (entries != null)
			{
				final Entry entry = closedTransportOnStep(flags, entries, through.get(i - 1), through.get(i));
				if (entry != null)
				{
					// Up to the door and no further: opening it comes next.
					final List<Point> upTo = new ArrayList<>(through.subList(0, i));
					if (!upTo.get(i - 1).equals(entry.approach)) { upTo.add(entry.approach); }
					return new Route(upTo, entry.object, "a door on the way out of the scene", "edge route");
				}
			}
		}
		if (ends.contains(best)) { return new Route(through, last(through), ACROSS, "edge route"); }
		return new Route(through, null, beside >= 0 ? "as near as can be walked" : shut ? "up to where the way is shut" : "the way out of the scene", "edge route");
	}

	private static boolean leadsOut(Remaining remaining, int x, int y, int left, int steps)
	{
		for (int dir = 0; dir < DX.length; dir++)
		{
			final int nx = x + DX[dir];
			final int ny = y + DY[dir];
			if (left > 0 && remaining.from(nx, ny) == left - 1
				&& (beyond(nx, ny) || steps > 1 && leadsOut(remaining, nx, ny, left - 1, steps - 1)))
			{
				return true;
			}
		}
		return false;
	}

	private static final class TileHeap
	{
		private final int[] tiles = new int[SCENE * SCENE];
		private final int[] position = new int[SCENE * SCENE];
		private final int[] costs;
		private int size;

		TileHeap(int[] costs)
		{
			this.costs = costs;
			Arrays.fill(position, -1);
		}

		boolean isEmpty() { return size == 0; }

		void offer(int tile)
		{
			int at = position[tile];
			if (at < 0) { at = size++; }
			while (at > 0)
			{
				final int parent = (at - 1) / 2;
				if (costs[tiles[parent]] <= costs[tile]) { break; }
				tiles[at] = tiles[parent];
				position[tiles[at]] = at;
				at = parent;
			}
			tiles[at] = tile;
			position[tile] = at;
		}

		int remove()
		{
			final int result = tiles[0];
			position[result] = -1;
			final int tail = tiles[--size];
			int at = 0;
			while (at * 2 + 1 < size)
			{
				int child = at * 2 + 1;
				if (child + 1 < size && costs[tiles[child + 1]] < costs[tiles[child]]) { child++; }
				if (costs[tail] <= costs[tiles[child]]) { break; }
				tiles[at] = tiles[child];
				position[tiles[at]] = at;
				at = child;
			}
			if (size > 0) { tiles[at] = tail; position[tail] = at; }
			return result;
		}
	}

	/** A route, and the way in when the destination is walled off. */
	public static final class Route
	{
		private final List<Point> path;
		private final Point entrance;
		private final String decision;
		private final String graphCheck;

		Route(List<Point> path, Point entrance, String decision, String graphCheck)
		{
			this.path = path;
			this.entrance = entrance;
			this.decision = decision;
			this.graphCheck = graphCheck;
		}

		/** The tiles to draw, ending at the destination or at the way in. */
		public List<Point> getPath()
		{
			return path;
		}

		/** The door, gate or stile this route stops at, or null. */
		public Point getEntrance()
		{
			return entrance;
		}

		/** Which routing branch produced the visible line. */
		public String getDecision()
		{
			return decision;
		}

		/** What the applicable verified or live-action graph established. */
		public String getGraphCheck()
		{
			return graphCheck;
		}
	}

	private static final class Entry
	{
		private final Point object;
		private final Point approach;

		private Entry(Point object, Point approach)
		{
			this.object = object;
			this.approach = approach;
		}
	}

	/** The way to a destination, going through the enclosure it sits in. */
	public static Route routeTo(int[][] flags, int[][] doors, int[][] ways,
		int startX, int startY, int destX, int destY)
	{
		return routeTo(flags, doors, ways, null,
			startX, startY, destX, destY);
	}

	/** As above, with verified transport edges for loaded actionable entries. */
	public static Route routeTo(int[][] flags, int[][] doors, int[][] ways,
		int[][] verifiedEntries,
		int startX, int startY, int destX, int destY)
	{
		return routeTo(flags, doors, ways, verifiedEntries, startX, startY,
			PathTarget.location(flags, destX, destY));
	}

	/** Route to the footprint supplied by the live scene. */
	public static Route routeTo(int[][] flags, int[][] doors, int[][] ways,
		int[][] verifiedEntries, int startX, int startY, PathTarget target)
	{
		if (flags == null || flags.length < SCENE || outside(startX, startY)
			|| target == null || !target.isValid())
		{
			return new Route(Collections.emptyList(), null, "invalid scene target", "not run");
		}
		// A closed gate is an action the player must take, not ground the route may walk over.
		final boolean hasEntries = anyWays(doors);

		// Verified transports participate in the route before an ordinary path is accepted.
		final EntrySearch verified = hasEntries
			? entryOnAugmentedRoute(flags, verifiedEntries,
				startX, startY, target, "verified")
			: new EntrySearch(null, "not run: no actionable entries");
		if (verified.entry != null)
		{
			return routeToEntry(flags, target, startX, startY, verified.entry,
				"verified entry", verified.result);
		}

		// The imported table is deliberately evidence, not a completeness claim.
		final EntrySearch live = hasEntries
			? entryOnAugmentedRoute(flags, doors,
				startX, startY, target, "live-action")
			: new EntrySearch(null, "not run: no actionable entries");
		if (live.entry != null)
		{
			return routeToEntry(flags, target, startX, startY, live.entry,
				"live-action entry", live.result);
		}

		final List<Point> direct = find(flags, null, startX, startY, target);
		if (!direct.isEmpty())
		{
			final Point end = direct.get(direct.size() - 1);
			if (target.reached(flags, end.x, end.y))
			{
				return new Route(direct, null, "strict target", live.result);
			}
		}

		// Only worth asking when there is something to find.
		if (!hasEntries)
		{
			return new Route(direct, null, "strict partial", live.result);
		}
		final Entry way = entrance(flags, doors, ways,
			startX, startY, target);
		if (way == null)
		{
			return new Route(direct, null, "strict partial; no entry proven",
				live.result);
		}
		return routeToEntry(flags, target, startX, startY, way,
			"live-action region fallback", live.result);
	}

	/** The decision of a route that ends where something other than a door is used. */
	static final String ACROSS = "something to use on the way";

	private static boolean stepped(int[][] flags, int[][] entries, Point from, Point to)
	{
		final int direction = direction(from, to);
		return direction >= 0 && walkable(flags, entries, from.x, from.y, to.x, to.y, direction);
	}

	private static final int OVER_A_COUNTER = 2 * 2;

	/** The line to a destination, wherever it is. */
	static Route choose(int[][] flags, int[][] doors, int[][] ways, int[][] verifiedEntries, List<int[]> jumps,
		int startX, int startY, PathTarget target, Remaining remaining)
	{
		final Route inside = target == null ? null
			: routeTo(flags, doors, ways, verifiedEntries, startX, startY, target);
		if (remaining == null || inside != null && (inside.entrance != null || !inside.path.isEmpty()
			&& target.gap(last(inside.path).x, last(inside.path).y) <= OVER_A_COUNTER))
		{
			return inside;
		}
		// Loaded, and still no way to it from here: round by ground that is not.
		final Route out = routeBeyond(flags, doors, verifiedEntries, jumps, startX, startY, remaining);
		return out == null ? inside : out;
	}

	private static Point last(List<Point> path) { return path.get(path.size() - 1); }

	private static Route routeToEntry(int[][] flags, PathTarget target,
		int startX, int startY, Entry way, String decision, String graphCheck)
	{
		// Route to a tile that the strict player flood proved reachable beside the entry, not to the object's
		// anchor.
		final List<Point> toTheDoor = find(flags, null, startX, startY,
			way.approach.x, way.approach.y);
		if (toTheDoor.isEmpty())
		{
			return new Route(find(flags, null, startX, startY, target), null,
				decision + " was unreachable", graphCheck);
		}
		final Point reached = toTheDoor.get(toTheDoor.size() - 1);
		return reached.equals(way.approach)
			? new Route(toTheDoor, way.object, decision, graphCheck)
			: new Route(find(flags, null, startX, startY, target), null,
				decision + " was not reached", graphCheck);
	}

	private static final class EntrySearch
	{
		private final Entry entry;
		private final String result;

		private EntrySearch(Entry entry, String result)
		{
			this.entry = entry;
			this.result = result;
		}
	}

	private static EntrySearch entryOnAugmentedRoute(int[][] flags, int[][] entries,
		int startX, int startY, PathTarget target, String kind)
	{
		if (entries == null)
		{
			return new EntrySearch(null, "not run: no " + kind + " entries");
		}

		final List<Point> through = findWithInteractionCost(flags, entries,
			startX, startY, target);
		if (through.isEmpty())
		{
			return new EntrySearch(null, "empty " + kind + " route");
		}
		final Point end = through.get(through.size() - 1);
		if (!target.reached(flags, end.x, end.y))
		{
			// find() also returns a best-effort partial route.
			return new EntrySearch(null, kind + " route partial; gap "
				+ (int) Math.ceil(Math.sqrt(target.gap(end.x, end.y))));
		}

		for (int i = 1; i < through.size(); i++)
		{
			final Point from = through.get(i - 1);
			final Point to = through.get(i);
			final Entry entry = closedTransportOnStep(flags, entries, from, to);
			if (entry != null)
			{
				return new EntrySearch(entry, "used closed " + kind + " edge");
			}
		}
		return new EntrySearch(null, kind + " route needed no closed edge");
	}

	private static Entry closedTransportOnStep(int[][] flags,
		int[][] verifiedEntries, Point from, Point to)
	{
		final int direction = direction(from, to);
		if (direction < 0)
		{
			return null;
		}
		if (direction < 4)
		{
			return closedTransportOnEdge(flags, verifiedEntries, from, to);
		}

		final Point horizontal = new Point(to.x, from.y);
		final Point vertical = new Point(from.x, to.y);
		Entry entry = closedTransportOnEdge(flags, verifiedEntries, from, horizontal);
		if (entry == null)
		{
			entry = closedTransportOnEdge(flags, verifiedEntries, from, vertical);
		}
		if (entry == null)
		{
			entry = closedTransportOnEdge(flags, verifiedEntries, horizontal, to);
		}
		if (entry == null)
		{
			entry = closedTransportOnEdge(flags, verifiedEntries, vertical, to);
		}
		return entry;
	}

	private static Entry closedTransportOnEdge(int[][] flags,
		int[][] verifiedEntries, Point from, Point to)
	{
		final Point object = transportObject(verifiedEntries, from, to);
		if (object == null)
		{
			return null;
		}
		final int direction = direction(from, to);
		return direction >= 0 && direction < 4
			&& !walkable(flags, null, from.x, from.y, to.x, to.y, direction)
			? new Entry(object, from) : null;
	}

	private static Point transportObject(int[][] verifiedEntries, Point from, Point to)
	{
		final int direction = direction(from, to);
		if (direction < 0 || direction >= 4)
		{
			return null;
		}
		final int movement = directionFlag(direction);
		if ((verifiedEntries[from.x][from.y] & movement) != 0)
		{
			return from;
		}
		if ((verifiedEntries[to.x][to.y] & opposite(movement)) != 0)
		{
			return to;
		}
		return null;
	}

	private static int direction(Point from, Point to)
	{
		final int dx = to.x - from.x;
		final int dy = to.y - from.y;
		for (int direction = 0; direction < DX.length; direction++)
		{
			if (DX[direction] == dx && DY[direction] == dy)
			{
				return direction;
			}
		}
		return -1;
	}

	private static int directionFlag(int direction)
	{
		return direction == 0 ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH
			: direction == 1 ? CollisionDataFlag.BLOCK_MOVEMENT_EAST
			: direction == 2 ? CollisionDataFlag.BLOCK_MOVEMENT_SOUTH
			: CollisionDataFlag.BLOCK_MOVEMENT_WEST;
	}

	private static Point nearestAround(int[] region, int x, int y)
	{
		Point best = null;
		int bestCost = Integer.MAX_VALUE;
		if (reachable(region, x, y))
		{
			best = new Point(x, y);
			bestCost = region[index(x, y)];
		}
		for (int direction = 0; direction < 4; direction++)
		{
			final int aroundX = x + DX[direction];
			final int aroundY = y + DY[direction];
			if (!reachable(region, aroundX, aroundY))
			{
				continue;
			}
			final int cost = region[index(aroundX, aroundY)];
			if (cost < bestCost)
			{
				best = new Point(aroundX, aroundY);
				bestCost = cost;
			}
		}
		return best;
	}

	private static boolean reachable(int[] region, int x, int y)
	{
		return !outside(x, y) && region[index(x, y)] >= 0;
	}

	private static Entry entrance(int[][] flags, int[][] doors, int[][] ways,
		int startX, int startY, PathTarget target)
	{
		if (ways == null)
		{
			return null;
		}
		// This flood describes the destination's sealed region.
		final int[] fromGoal = floodToTarget(flags, target);
		final int[] fromPlayer = floodFromPlayer(flags, startX, startY);
		if (fromGoal == null || fromPlayer == null)
		{
			return null;
		}

		// One trial per run of touching door tiles, not one per tile. openingAt floods from the tile it is given
		// across every door tile touching it, so every tile of a run opens the same run and gets the same answer.
		final int[] run = new int[SCENE * SCENE];
		Arrays.fill(run, -1);
		final List<Boolean> joins = new ArrayList<>();
		// The region test below holds only for a player who starts outside the destination's region.
		final boolean outsideGoal = fromGoal[index(startX, startY)] < 0;

		Entry best = null;
		int bestCost = Integer.MAX_VALUE;
		for (int y = 0; y < SCENE; y++)
		{
			for (int x = 0; x < SCENE; x++)
			{
				// Names such as "Fence" are useful diagnostics, but an Inspect-only wall is not a way through.
				if (ways[x][y] == 0 || doors == null || doors[x][y] == 0)
				{
					continue;
				}
				final int here = index(x, y);
				if (run[here] < 0)
				{
					final List<Integer> tiles = labelRun(doors, run, x, y, joins.size());
					// A run nowhere near the destination's region cannot let the route into it.
					joins.add((!outsideGoal || touches(fromGoal, tiles))
						&& entersGoal(flags, doors, ways, x, y, startX, startY, target, fromGoal));
				}
				if (!joins.get(run[here]))
				{
					continue;
				}

				// Pick the entry that can be approached most cheaply without opening anything.
				final Point approach = nearestAround(fromPlayer, x, y);
				if (approach == null)
				{
					continue;
				}
				final int reach = fromPlayer[index(approach.x, approach.y)];
				if (reach < bestCost)
				{
					bestCost = reach;
					best = new Entry(new Point(x, y), approach);
				}
			}
		}
		return best;
	}

	private static boolean entersGoal(int[][] flags, int[][] doors, int[][] ways,
		int x, int y, int startX, int startY, PathTarget target, int[] fromGoal)
	{
		final List<Point> through = find(flags, openingAt(doors, ways, x, y),
			startX, startY, target);
		if (through.isEmpty())
		{
			return false;
		}
		final Point reached = through.get(through.size() - 1);
		return fromGoal[index(reached.x, reached.y)] >= 0;
	}

	private static List<Integer> labelRun(int[][] doors, int[] run, int startX, int startY,
		int label)
	{
		final List<Integer> tiles = new ArrayList<>();
		final Deque<Integer> queue = new ArrayDeque<>();
		final int start = index(startX, startY);
		run[start] = label;
		queue.add(start);
		while (!queue.isEmpty())
		{
			final int at = queue.remove();
			tiles.add(at);
			final int x = at % SCENE;
			final int y = at / SCENE;
			for (int direction = 0; direction < 4; direction++)
			{
				final int nextX = x + DX[direction];
				final int nextY = y + DY[direction];
				if (outside(nextX, nextY))
				{
					continue;
				}
				final int next = index(nextX, nextY);
				if (run[next] < 0 && doors[nextX][nextY] != 0)
				{
					run[next] = label;
					queue.add(next);
				}
			}
		}
		return tiles;
	}

	private static boolean touches(int[] region, List<Integer> tiles)
	{
		for (int at : tiles)
		{
			final int x = at % SCENE;
			final int y = at / SCENE;
			for (int dx = -2; dx <= 2; dx++)
			{
				for (int dy = -2; dy <= 2; dy++)
				{
					if (reachable(region, x + dx, y + dy))
					{
						return true;
					}
				}
			}
		}
		return false;
	}

	private static int[][] openingAt(int[][] doors, int[][] ways, int startX, int startY)
	{
		final int[][] opening = new int[SCENE][SCENE];
		opening[startX][startY] = doors == null ? 0 : doors[startX][startY];
		if (doors == null || doors[startX][startY] == 0)
		{
			return opening;
		}

		final boolean[] seen = new boolean[SCENE * SCENE];
		final Deque<Integer> queue = new ArrayDeque<>();
		final int start = index(startX, startY);
		seen[start] = true;
		queue.add(start);
		while (!queue.isEmpty())
		{
			final int at = queue.remove();
			final int x = at % SCENE;
			final int y = at / SCENE;
			opening[x][y] = doors[x][y];
			for (int direction = 0; direction < 4; direction++)
			{
				final int nextX = x + DX[direction];
				final int nextY = y + DY[direction];
				if (outside(nextX, nextY))
				{
					continue;
				}
				final int next = index(nextX, nextY);
				if (!seen[next] && doors[nextX][nextY] != 0)
				{
					seen[next] = true;
					queue.add(next);
				}
			}
		}
		return opening;
	}

	private static boolean anyWays(int[][] ways)
	{
		if (ways == null)
		{
			return false;
		}
		for (int[] column : ways)
		{
			for (int value : column)
			{
				if (value != 0)
				{
					return true;
				}
			}
		}
		return false;
	}

	private static int[] floodToTarget(int[][] flags, PathTarget target)
	{
		final int[] cost = new int[SCENE * SCENE];
		Arrays.fill(cost, -1);
		final Deque<Integer> queue = new ArrayDeque<>();
		for (int y = 0; y < SCENE; y++)
		{
			for (int x = 0; x < SCENE; x++)
			{
				if (target.reached(flags, x, y))
				{
					cost[index(x, y)] = 0;
					queue.add(index(x, y));
				}
			}
		}
		while (!queue.isEmpty())
		{
			final int current = queue.remove();
			final int x = current % SCENE;
			final int y = current / SCENE;
			for (int dir = 0; dir < DX.length; dir++)
			{
				final int nx = x - DX[dir];
				final int ny = y - DY[dir];
				if (outside(nx, ny) || cost[index(nx, ny)] >= 0
					|| (flags[nx][ny] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0
					|| !walkable(flags, null, nx, ny, x, y, dir))
				{
					continue;
				}
				cost[index(nx, ny)] = cost[current] + 1;
				queue.add(index(nx, ny));
			}
		}
		return cost;
	}

	private static int[] floodFromPlayer(int[][] flags, int fromX, int fromY)
	{
		return flood(flags, null, fromX, fromY);
	}

	/** Walking cost to every tile reachable from one, or -1 where it is not. */
	static int[] flood(int[][] flags, int[][] doors, int fromX, int fromY)
	{
		if (outside(fromX, fromY))
		{
			return null;
		}
		final int[] cost = new int[SCENE * SCENE];
		Arrays.fill(cost, -1);
		final Deque<Integer> queue = new ArrayDeque<>();
		final int start = index(fromX, fromY);
		cost[start] = 0;
		queue.add(start);

		// Never seed neighbouring tiles: the first player step must respect collision just like every later step.
		int visited = 0;
		while (!queue.isEmpty() && visited++ < MAX_VISITED)
		{
			final int current = queue.poll();
			final int x = current % SCENE;
			final int y = current / SCENE;
			for (int dir = 0; dir < DX.length; dir++)
			{
				final int nx = x + DX[dir];
				final int ny = y + DY[dir];
				if (outside(nx, ny) || cost[index(nx, ny)] >= 0)
				{
					continue;
				}
				if (!walkable(flags, doors, x, y, nx, ny, dir))
				{
					continue;
				}
				cost[index(nx, ny)] = cost[current] + 1;
				queue.add(index(nx, ny));
			}
		}
		return cost;
	}

	/** What {@link #flood} says about one tile. */
	static int costAt(int[] flood, int x, int y)
	{
		return flood == null || outside(x, y) ? -1 : flood[index(x, y)];
	}

	private static boolean closer(int candidate, int candidateCost,
		int best, int bestGap, int bestCost, PathTarget target)
	{
		final int away = target.gap(candidate % SCENE, candidate / SCENE);
		if (away != bestGap)
		{
			return away < bestGap;
		}
		if (candidateCost != bestCost)
		{
			return candidateCost < bestCost;
		}
		final int x = candidate % SCENE;
		final int bestX = best % SCENE;
		if (x != bestX)
		{
			return x < bestX;
		}
		return candidate / SCENE < best / SCENE;
	}

	/** One step's legality, for a test. */
	public static boolean walkableForTest(int[][] flags, int[][] doors,
		int x, int y, int nx, int ny, int dir)
	{
		return walkable(flags, doors, x, y, nx, ny, dir);
	}

	/**
	 * Whether a step from one tile to its neighbour is legal.
	 *
	 * <p>The rules are Shortest Path's (BSD 2-Clause, see NOTICE.md), read from
	 * its {@code CollisionMap} and expressed against the client's live flags
	 * rather than its own prebuilt map. Two of them this did not have.
	 *
	 * <p><b>A diagonal is two ways round the corner, and the game requires
	 * both.</b> Going north-east means north-then-east <em>and</em>
	 * east-then-north must each be clear. Checking only "can I leave north" and
	 * "can I leave east" misses a wall on the far side of the corner, and the
	 * route then walks the player into it.
	 *
	 * <p>Shortest Path has a second rule -- a tile with no traversable direction
	 * still yields its neighbours -- and that one is <b>not</b> ported. Porting
	 * it was a mistake that shipped. Their map stores what <em>is</em>
	 * traversable, so a tile with nothing set is one their map does not cover.
	 * The client's flags are the opposite polarity: a tile with every direction
	 * blocked is a tile with walls on all four sides. The same rule therefore
	 * read as "walk through them", and the route did.
	 */
	private static boolean walkable(int[][] flags, int[][] doors,
		int x, int y, int nx, int ny, int dir)
	{
		final int dx = DX[dir];
		final int dy = DY[dir];

		if (dir < 4)
		{
			return passable(flags, doors, x, y, dx, dy);
		}

		return passable(flags, doors, x, y, dx, 0)
			&& passable(flags, doors, x + dx, y, 0, dy)
			&& passable(flags, doors, x, y, 0, dy)
			&& passable(flags, doors, x, y + dy, dx, 0)
			&& diagonalDestinationClear(flags, nx, ny, dx, dy);
	}

	private static boolean diagonalDestinationClear(int[][] flags,
		int x, int y, int dx, int dy)
	{
		final int corner = dx > 0
			? (dy > 0 ? CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST
				: CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST)
			: (dy > 0 ? CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST
				: CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST);
		return (flags[x][y] & (CollisionDataFlag.BLOCK_MOVEMENT_FULL | corner)) == 0;
	}

	private static boolean passable(int[][] flags, int[][] doors, int x, int y, int dx, int dy)
	{
		if (outside(x, y))
		{
			return false;
		}
		final int nx = x + dx;
		final int ny = y + dy;
		if (outside(nx, ny))
		{
			return false;
		}
		final int movement = dx > 0 ? CollisionDataFlag.BLOCK_MOVEMENT_EAST
			: dx < 0 ? CollisionDataFlag.BLOCK_MOVEMENT_WEST
			: dy > 0 ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH
			: CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
		if (door(doors, x, y, nx, ny, movement))
		{
			return true;
		}

		// RuneLite's WorldArea movement contract reads the tile being entered: moving north is blocked by SOUTH on
		// the northern tile, east by WEST on the eastern tile, and so on.
		final int destinationMask = CollisionDataFlag.BLOCK_MOVEMENT_FULL
			| opposite(movement);
		return (flags[nx][ny] & destinationMask) == 0;
	}

	private static boolean door(int[][] doors, int x, int y, int nx, int ny, int blocking)
	{
		return doors != null
			&& ((doors[x][y] & blocking) != 0 || (doors[nx][ny] & opposite(blocking)) != 0);
	}

	private static int opposite(int blocking)
	{
		switch (blocking)
		{
			case CollisionDataFlag.BLOCK_MOVEMENT_NORTH:
				return CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
			case CollisionDataFlag.BLOCK_MOVEMENT_SOUTH:
				return CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
			case CollisionDataFlag.BLOCK_MOVEMENT_EAST:
				return CollisionDataFlag.BLOCK_MOVEMENT_WEST;
			default:
				return CollisionDataFlag.BLOCK_MOVEMENT_EAST;
		}
	}

	private static List<Point> reconstruct(int[] cameFrom, int start, int goal)
	{
		final List<Point> path = new ArrayList<>();
		int at = goal;
		while (at != start)
		{
			path.add(new Point(at % SCENE, at / SCENE));
			at = cameFrom[at];
		}
		path.add(new Point(start % SCENE, start / SCENE));
		Collections.reverse(path);
		return path;
	}

	private static boolean outside(int x, int y)
	{
		return x < 0 || y < 0 || x >= SCENE || y >= SCENE;
	}

	private static int index(int x, int y)
	{
		return y * SCENE + x;
	}
}
