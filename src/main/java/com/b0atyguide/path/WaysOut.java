// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import com.b0atyguide.data.Step;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import net.runelite.api.coords.WorldPoint;

/** The ladders, stairs and exits that lead back outside. */
public final class WaysOut
{
	private static final String RESOURCE = "/com/b0atyguide/ways-out.tsv";

	private static final int SURFACE_END = 4160;

	private static final int SAME_BUILDING = 64;

	private static final int SAME_DUNGEON = 256;

	private static final int FAR = 100;

	private static final Pattern BY_TELEPORT = Pattern.compile(
		"^(minigame |home |poh )?tele|->|^(ardy|ardougne) (cape|cloak)|^chronicle"
			+ "|^games necklace|^ring of duel|^salve graveyard",
		Pattern.CASE_INSENSITIVE);

	private static final List<Way> WAYS = load();

	private WaysOut()
	{
	}

	/** One thing to click, the tile to click it from, and where that comes out. */
	public static final class Way
	{
		private final WorldPoint from;
		private final WorldPoint to;
		private final String action;
		private final int id;

		Way(WorldPoint from, WorldPoint to, String action, int id)
		{
			this.from = from;
			this.to = to;
			this.action = action;
			this.id = id;
		}

		public WorldPoint getFrom()
		{
			return from;
		}

		public WorldPoint getTo()
		{
			return to;
		}

		/** The menu's own words, "Climb-up Ladder". */
		public String getAction()
		{
			return action;
		}

		public int getId()
		{
			return id;
		}
	}

	static List<Way> all()
	{
		return WAYS;
	}

	/** Below ground, or in one of the places the map keeps off to the north. */
	public static boolean underground(WorldPoint at)
	{
		return at.getY() >= SURFACE_END && !(at.getX() >= 3136 && at.getX() < 3392
			&& at.getY() >= 5952 && at.getY() < 6208);
	}

	public static boolean outside(WorldPoint at)
	{
		return at.getPlane() == 0 && !underground(at);
	}

	/** Whether getting there starts with getting out of here. */
	public static boolean leaving(WorldPoint from, WorldPoint to)
	{
		if (from == null || to == null || outside(from))
		{
			return false;
		}
		return outside(to)
			|| from.distanceTo2D(to) > (underground(from) ? SAME_DUNGEON : SAME_BUILDING);
	}

	/** Whether the step is done by teleporting, from wherever the player stands. */
	public static boolean teleports(Step step)
	{
		return step.getTeleport() != null || step.getSpell() != null
			|| (step.getText() != null && BY_TELEPORT.matcher(step.getText()).find());
	}

	/** Whether somebody could be killed for being there. */
	static boolean wilderness(WorldPoint at)
	{
		return outside(at) && at.getX() >= 2944 && at.getX() < 3392
			&& at.getY() >= 3525 && at.getY() < 3970;
	}

	/** The way out to take, or null when none is known. */
	static Way choose(WorldPoint here, ToIntFunction<WorldPoint> walk, boolean toWilderness)
	{
		return choose(here, walk, at -> 0, toWilderness);
	}

	/** The same, by the whole of the walk: down the nearest stairs again is no way to the courtyard behind them. */
	static Way choose(WorldPoint here, ToIntFunction<WorldPoint> walk, ToIntFunction<WorldPoint> onward, boolean toWilderness)
	{
		final Predicate<Way> safe = way -> toWilderness || !wilderness(way.to);
		Way best = null;
		int closest = Integer.MAX_VALUE;
		Way far = null;
		int furthest = FAR + 1;
		for (Way way : WAYS)
		{
			final int away = way.from.getPlane() != here.getPlane() ? Integer.MAX_VALUE
				: way.from.distanceTo2D(here);
			if (away > FAR || !safe.test(way))
			{
				continue;
			}
			final int steps = walk.applyAsInt(way.from);
			final int rest = steps < 0 ? 0 : onward.applyAsInt(way.to);
			final int whole = steps + (rest < 0 ? NO_WAY_ON : rest);
			if (steps >= 0 && whole < closest)
			{
				closest = whole;
				best = way;
			}
			if (away < furthest)
			{
				furthest = away;
				far = way;
			}
		}
		// Upstairs, the building next door has stairs too; a cave goes on.
		return best != null || !underground(here) ? best : far;
	}

	/** The ways from a cave to the open that are anywhere near, at most as many as a byte can tell apart. */
	static List<Way> outOfCave(WorldPoint here, boolean toWilderness)
	{
		final List<Way> near = new ArrayList<>();
		for (Way way : WAYS)
		{
			if (way.from.getPlane() == here.getPlane() && underground(way.from) && outside(way.to)
				&& way.from.distanceTo2D(here) <= CAVE && (toWilderness || !wilderness(way.to))) { near.add(way); }
		}
		near.sort(Comparator.comparingInt(way -> way.from.distanceTo2D(here)));
		return near.size() > 255 ? new ArrayList<>(near.subList(0, 255)) : near;
	}

	private static final int CAVE = 250;

	private static final int NO_WAY_ON = 100_000;

	private static final int SAME_FLOOR = 24;

	/** Where the stairs up to a place start from outside: where the nearest way out of there ends. */
	static WorldPoint wayUp(WorldPoint to)
	{
		Way best = null;
		if (outside(to) || underground(to)) { return null; }
		for (Way way : WAYS)
		{
			if (way.from.getPlane() == to.getPlane() && outside(way.to) && way.from.distanceTo2D(to) <= SAME_FLOOR
				&& (best == null || way.from.distanceTo2D(to) < best.from.distanceTo2D(to))) { best = way; }
		}
		return best == null ? null : best.to;
	}

	/** Whether something to climb here comes up in the Wilderness. */
	public static boolean leadsToWilderness(WorldPoint object)
	{
		for (Way way : WAYS)
		{
			if (wilderness(way.to) && way.from.distanceTo(object) <= 3)
			{
				return true;
			}
		}
		return false;
	}

	/** Where the player will be once out, for judging what is near. */
	static WorldPoint surface(WorldPoint here, Way way)
	{
		if (outside(here))
		{
			return here;
		}
		if (way != null && outside(way.to))
		{
			return way.to;
		}
		final int y = here.getY();
		return new WorldPoint(here.getX(), underground(here) && y >= 6400 ? y - 6400 : y, 0);
	}

	private static List<Way> load()
	{
		final InputStream stream = WaysOut.class.getResourceAsStream(RESOURCE);
		if (stream == null)
		{
			throw new IllegalStateException("missing " + RESOURCE);
		}
		final List<Way> ways = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(
			new InputStreamReader(stream, StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = reader.readLine()) != null)
			{
				if (line.isEmpty() || line.charAt(0) == '#')
				{
					continue;
				}
				final String[] fields = line.split("\\t");
				final int id = fields[2].lastIndexOf(' ');
				ways.add(new Way(point(fields[0]), point(fields[1]),
					fields[2].substring(0, id), Integer.parseInt(fields[2].substring(id + 1))));
			}
		}
		catch (IOException ex)
		{
			throw new IllegalStateException("could not read " + RESOURCE, ex);
		}
		return Collections.unmodifiableList(ways);
	}

	private static WorldPoint point(String text)
	{
		final String[] numbers = text.split(" ");
		return new WorldPoint(Integer.parseInt(numbers[0]), Integer.parseInt(numbers[1]),
			Integer.parseInt(numbers[2]));
	}
}
