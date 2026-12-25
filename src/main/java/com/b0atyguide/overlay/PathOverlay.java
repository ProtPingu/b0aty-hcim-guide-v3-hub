// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.path.PathTracker;
import com.b0atyguide.path.RouteWatch;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.function.Function;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Draws the walkable route to the current target along the ground. */
public class PathOverlay extends Overlay
{
	private static final int WIDTH = 3;
	private static final int MAX_TILES_DRAWN = 60;
	private static final int GLOW = 80;

	@Inject
	private Client client;

	@Inject
	private PathTracker pathTracker;

	@Inject
	private SceneTracker tracker;

	@Inject
	private PingusHcimGuideConfig config;

	@Inject
	private RouteWatch routeWatch;

	@Inject
	public PathOverlay()
	{
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showPath())
		{
			return null;
		}

		final List<java.awt.Point> path = pathTracker.getPath();
		if (!isOurs(pathTracker, routeWatch))
		{
			return null;
		}

		draw(graphics, line(path, drawn(pathTracker), this::canvas), config.highlightColor(), WIDTH);
		return null;
	}

	/** Whether the line on the ground is this plugin's to draw; the minimap's goes with it. */
	static boolean isOurs(PathTracker tracker, RouteWatch routes)
	{
		// One line to a place: Shortest Path's when it is already going there.
		return tracker.getPath().size() >= 2 && (!routes.isCovering() || tracker.hasAuthoredRoute());
	}

	static int drawn(PathTracker tracker)
	{
		return tracker.hasAuthoredRoute() ? tracker.getPath().size()
			: Math.min(tracker.getPath().size(), MAX_TILES_DRAWN);
	}

	/** One shape, so that the see-through halo does not double up at the joints. */
	static Path2D line(List<java.awt.Point> path, int drawn, Function<java.awt.Point, Point> place)
	{
		final Path2D line = new Path2D.Float();
		Point previous = null;
		boolean joined = false;
		for (java.awt.Point tile : path.subList(0, Math.min(drawn, path.size())))
		{
			final Point current = place.apply(tile);
			if (previous != null && current != null)
			{
				if (!joined) { line.moveTo(previous.getX(), previous.getY()); }
				line.lineTo(current.getX(), current.getY());
				joined = true;
			}
			else
			{
				joined = false;
			}
			previous = current;
		}
		return line;
	}

	/** The line and the halo round it. */
	static void draw(Graphics2D graphics, Path2D line, Color colour, int width)
	{
		final Object prior = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		final Stroke priorStroke = graphics.getStroke();
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setStroke(new BasicStroke(width * 3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		graphics.setColor(glow(colour));
		graphics.draw(line);
		graphics.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		graphics.setColor(colour);
		graphics.draw(line);
		graphics.setStroke(priorStroke);
		if (prior != null)
		{
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, prior);
		}
	}

	private Point canvas(java.awt.Point tile)
	{
		if (tile.x < 0 || tile.y < 0) { return null; }
		final LocalPoint local = LocalPoint.fromScene(
			tile.x, tile.y, client.getTopLevelWorldView());
		return local == null ? null : Perspective.localToCanvas(client, local, 0);
	}

	/** The halo round the line; the picked colour's own see-through is kept. */
	static Color glow(Color colour)
	{
		return new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), colour.getAlpha() * GLOW / 255);
	}
}
