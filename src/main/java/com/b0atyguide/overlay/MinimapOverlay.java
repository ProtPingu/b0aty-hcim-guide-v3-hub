// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Target;
import com.b0atyguide.path.RealPoint;
import com.b0atyguide.path.PathTracker;
import com.b0atyguide.path.RouteWatch;
import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Marks the current step's target on the minimap, in the same green as the world highlight. */
public class MinimapOverlay extends Overlay
{
	private static final float SCALE = 0.65f;

	private static final int MAX_DISTANCE = 6400;

	private static final int YAW_UNITS = 0x4000;
	private static final int YAW_MASK = YAW_UNITS - 1;

	private static final int EDGE_ARROW = 10;
	private static final int EDGE_INSET = 8;
	private static final Color POINTER_SHADOW = new Color(0, 0, 0, 140);
	private static final int ROUTE_WIDTH = 2;
	private static final Polygon POINTER = new Polygon(
		new int[]{0, -EDGE_ARROW / 2, EDGE_ARROW / 2},
		new int[]{-EDGE_ARROW, EDGE_ARROW / 2, EDGE_ARROW / 2}, 3);
	private static final int[] MINIMAP_WIDGETS = {
		InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP,
		InterfaceID.ToplevelPreEoc.MAP_MINIMAP,
		InterfaceID.Toplevel.MAPCONTAINER,
		InterfaceID.Toplevel.MINIMAP,
		InterfaceID.ToplevelOsrsStretch.MINIMAP,
		InterfaceID.ToplevelPreEoc.MINIMAP,
	};

	@Inject
	private Client client;

	@Inject
	private SceneTracker tracker;

	@Inject
	private PathTracker pathTracker;

	@Inject
	private RouteWatch routeWatch;

	@Inject
	private ApproachTracker approachTracker;

	@Inject
	private PingusHcimGuideConfig config;

	@Inject
	public MinimapOverlay()
	{
		setPosition(OverlayPosition.DYNAMIC);
		// The minimap is a widget, so anything drawn under this layer is hidden by it rather than on it.
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// Under the arrow, and there without it.
		if (config.showPath() && config.showMinimapPath()) { drawRoute(graphics); }
		if (!config.showMinimapArrow())
		{
			return null;
		}

		final Step step = tracker.getStep();
		if (step == null)
		{
			return null;
		}
		final Target target = step == null ? null : step.getTarget();
		if (tracker.getNavigationInstruction() == null && tracker.getActiveTravel() == null && target != null
			&& !target.isWikiBacked() && !config.highlightUnconfirmed())
		{
			return null;
		}

		final QuestHelperSteps.Instruction navigation = tracker.getNavigationInstruction();
		if (navigation != null && navigation.isInventoryOnly()) { return null; }
		// Its route says where to go; a straight pointer would cut through the maze.
		if (navigation != null && navigation.hasQuestRoute()) { return null; }
		final Point point = minimapPoint(target);
		if (point != null)
		{
			TargetArrow.draw(graphics, point, config.highlightColor(), SCALE);
			return null;
		}

		// Off the minimap.
		drawEdgeMarker(graphics, target);
		return null;
	}

	private void drawRoute(Graphics2D graphics)
	{
		if (!PathOverlay.isOurs(pathTracker, routeWatch)) { return; }
		final Widget widget = minimapDrawArea();
		final WorldView view = client.getTopLevelWorldView();
		if (widget == null || view == null) { return; }
		final Rectangle bounds = widget.getBounds();
		final Shape priorClip = graphics.getClip();
		graphics.clip(new Ellipse2D.Double(bounds.x, bounds.y, bounds.width, bounds.height));
		PathOverlay.draw(graphics, PathOverlay.line(pathTracker.getPath(), PathOverlay.drawn(pathTracker), tile ->
		{
			final LocalPoint local = tile.x < 0 || tile.y < 0 ? null
				: LocalPoint.fromScene(tile.x, tile.y, view);
			return local == null ? null : Perspective.localToMinimap(client, local);
		}), config.highlightColor(), ROUTE_WIDTH);
		graphics.setClip(priorClip);
	}

	private void drawEdgeMarker(Graphics2D graphics, Target target)
	{
		final Widget minimap = minimapDrawArea();
		if (minimap == null)
		{
			return;
		}

		final WorldPoint destination = firstPoint(target);
		final Player local = client.getLocalPlayer();
		if (destination == null || local == null)
		{
			return;
		}

		final WorldPoint from = RealPoint.of(client, local);
		final double dx = destination.getX() - from.getX();
		final double dy = destination.getY() - from.getY();
		if (dx == 0 && dy == 0)
		{
			return;
		}

		final Rectangle bounds = minimap.getBounds();
		final int cx = bounds.x + bounds.width / 2;
		final int cy = bounds.y + bounds.height / 2;
		final int radius = Math.min(bounds.width, bounds.height) / 2 - EDGE_INSET;

		final double bearing = screenBearing(dx, dy, client.getCameraYawTarget());
		final int x = cx + (int) Math.round(Math.sin(bearing) * radius);
		final int y = cy - (int) Math.round(Math.cos(bearing) * radius);

		drawPointer(graphics, x, y, bearing);
	}

	/** Which way the target lies, as an angle clockwise from the top of the minimap. */
	static double screenBearing(double dx, double dy, int cameraYaw)
	{
		final double camera = (cameraYaw & YAW_MASK) * (Math.PI * 2d / YAW_UNITS);
		return Math.atan2(dx, dy) + camera;
	}

	private void drawPointer(Graphics2D graphics, int x, int y, double bearing)
	{
		final Object prior = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		graphics.setRenderingHint(
			RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

		final AffineTransform priorTransform = graphics.getTransform();
		graphics.translate(x, y);
		// Screen y grows downward, which makes a positive Java2D rotation clockwise -- the same sense as a compass
		// bearing.
		graphics.rotate(bearing);

		graphics.setColor(POINTER_SHADOW);
		graphics.drawPolygon(POINTER);
		graphics.setColor(config.highlightColor());
		graphics.fillPolygon(POINTER);
		graphics.setColor(Color.WHITE);
		graphics.drawPolygon(POINTER);

		graphics.setTransform(priorTransform);
		if (prior != null)
		{
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, prior);
		}
	}

	private Widget minimapDrawArea()
	{
		// The *draw area* first, then the container.
		for (int id : MINIMAP_WIDGETS)
		{
			final Widget widget = client.getWidget(id);
			if (widget != null && !widget.isHidden())
			{
				return widget;
			}
		}
		return null;
	}

	private WorldPoint firstPoint(Target target)
	{
		if (tracker.getActiveTravel() != null)
		{
			return tracker.getActiveTravel().nearestOrigin(RealPoint.of(client, client.getLocalPlayer()));
		}
		// What the quest is waiting on beats what the step names: on a quest step the guide says "continue Rune
		// Mysteries" and Quest Helper says where.
		final QuestHelperSteps.Instruction instruction = tracker.getNavigationInstruction();
		if (instruction != null && (instruction.isInventoryOnly() || instruction.hasQuestRoute())) { return null; }
		if (instruction != null)
		{
			final List<Integer> at = instruction.getPoint();
			if (at.size() >= 3)
			{
				return new WorldPoint(at.get(0), at.get(1), at.get(2));
			}
		}

		if (target == null || target.isScattered())
		{
			return null;
		}
		for (List<Integer> raw : target.getPoints())
		{
			if (raw != null && raw.size() >= 3)
			{
				return new WorldPoint(raw.get(0), raw.get(1), raw.get(2));
			}
		}
		return null;
	}

	private Point minimapPoint(Target target)
	{
		// Point at the stairs, not at a spot on this floor under a target that is actually above it.
		final TileObject approach = approachTracker.getApproach();
		if (approach != null)
		{
			return approach.getMinimapLocation();
		}

		final List<NPC> npcs = tracker.getNpcs();
		if (!npcs.isEmpty())
		{
			final NPC led = pathTracker.getDestinationNpc();
			return (npcs.contains(led) ? led : npcs.get(0)).getMinimapLocation();
		}

		final List<TileObject> objects = tracker.getObjects();
		if (!objects.isEmpty())
		{
			final TileObject led = pathTracker.getDestinationObject();
			return (objects.contains(led) ? led : objects.get(0)).getMinimapLocation();
		}

		final WorldView view = client.getTopLevelWorldView();
		final WorldPoint world = firstPoint(target);
		if (view != null && world != null && world.getPlane() == view.getPlane())
		{
			final LocalPoint local = LocalPoint.fromWorld(view, world);
			if (local != null)
			{
				// Returns null once the point falls outside the minimap, which is the clipping we would otherwise
				// have to do by hand.
				return Perspective.localToMinimap(client, local, MAX_DISTANCE);
			}
		}
		return null;
	}
}
