// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Target;
import com.b0atyguide.path.PathTracker;
import com.b0atyguide.path.QuickRoute;
import java.awt.image.BufferedImage;
import net.runelite.client.game.ItemManager;
import java.awt.Dimension;
import java.awt.Polygon;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.ItemLayer;
import net.runelite.api.TileItem;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import javax.inject.Inject;
import net.runelite.api.Actor;
import net.runelite.api.NPC;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

/** Draws the current step's target where it stands. */
public class HighlightOverlay extends Overlay
{
	private static final int OUTLINE_WIDTH = 2;
	private static final int OUTLINE_FEATHER = 4;
	private static final int ARROW_GAP = 30;
	private static final int DOOR_ARROW_GAP = 220;

	private static final int ICON_HEIGHT = 120;

	private static final float APPROACH_ARROW_SCALE = 0.75f;

	@Inject
	private SceneTracker tracker;

	@Inject
	private Client client;

	@Inject
	private PathTracker pathTracker;

	@Inject
	private GroundItemTracker groundItems;

	@Inject
	private ApproachTracker approachTracker;

	@Inject
	private BankTracker bankTracker;

	@Inject
	private SlayerTask slayerTask;

	@Inject
	private QuickRoute quickRoute;

	@Inject
	private PingusHcimGuideConfig config;

	@Inject
	private ModelOutlineRenderer outlineRenderer;

	@Inject
	private ItemManager itemManager;

	@Inject
	public HighlightOverlay()
	{
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// The ground items belong in this test.
		final QuestHelperSteps.Instruction instruction = tracker.getNavigationInstruction();
		final boolean somewhereToMark = instruction != null
			&& (!instruction.getTiles().isEmpty() || instruction.getPoint().size() >= 3);
		if (!tracker.isTracking() && !bankTracker.isTracking() && !somewhereToMark
			&& slayerTask.targets(tracker.getStep()).isEmpty()
			&& groundItems.getPiles().isEmpty() && approachTracker.getApproach() == null
			&& pathTracker.getEntrance() == null)
		{
			return null;
		}

		// On the quickest route the next thing to click is Shortest Path's to show: a teleport, not these stairs.
		if (!quickRoute.isLeading()) { drawApproach(graphics); }
		drawBanks(graphics);
		for (NPC npc : slayerTask.targets(tracker.getStep()))
		{
			outlineRenderer.drawOutline(npc, OUTLINE_WIDTH, config.highlightColor(), OUTLINE_FEATHER);
		}
		drawGroundItems(graphics);
		drawTarget(graphics);
		if (!quickRoute.isLeading()) { drawEntrance(graphics); }
		drawDestinationTile(graphics);
		return null;
	}

	private void drawDestinationTile(Graphics2D graphics)
	{
		if (!tracker.getNpcs().isEmpty() || !tracker.getObjects().isEmpty())
		{
			return;
		}
		final QuestHelperSteps.Instruction instruction = tracker.getNavigationInstruction();
		if (instruction == null)
		{
			return;
		}
		// The tiles Quest Helper marks itself come first and are always drawn: a safespot is the instruction, not
		// a hint about where it is.
		for (List<Integer> marked : instruction.getTiles())
		{
			markTile(graphics, marked, "marked tile");
		}
		if (instruction.getTiles().isEmpty())
		{
			markTile(graphics, instruction.getPoint(), "destination tile");
		}
	}

	private void markTile(Graphics2D graphics, List<Integer> at, String what)
	{
		if (at.size() < 3)
		{
			return;
		}
		final WorldPoint tile = new WorldPoint(at.get(0), at.get(1), at.get(2));
		if (tile.getPlane() != client.getTopLevelWorldView().getPlane() || itemMarkedAt(tile))
		{
			return;
		}
		final LocalPoint local = LocalPoint.fromWorld(client.getTopLevelWorldView(), tile);
		if (local == null)
		{
			return;
		}
		final Polygon poly = Perspective.getCanvasTilePoly(client, local);
		if (poly == null)
		{
			return;
		}
		final Color colour = config.highlightColor();
		graphics.setColor(colour);
		graphics.drawPolygon(poly);
		graphics.setColor(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 40));
		graphics.fillPolygon(poly);
	}

	private void drawEntrance(Graphics2D graphics)
	{
		final WorldPoint at = pathTracker.getEntrance();
		if (at == null)
		{
			return;
		}
		// The object standing on that tile, when one is loaded: its clickbox is what the player has to click.
		final TileObject object = pathTracker.getEntranceObject();
		if (object != null)
		{
			drawDoor(graphics, object);
			if (pathTracker.getEntranceOtherHalf() != null)
			{
				drawDoor(graphics, pathTracker.getEntranceOtherHalf());
			}
			TargetArrow.draw(graphics, object.getCanvasLocation(DOOR_ARROW_GAP), config.highlightColor());
		}
		else
		{
			markTile(graphics, Arrays.asList(at.getX(), at.getY(), at.getPlane()),
				"the way in");
		}
	}

	private void drawDoor(Graphics2D graphics, TileObject door)
	{
		outlineRenderer.drawOutline(door, OUTLINE_WIDTH, config.highlightColor(), OUTLINE_FEATHER);
		drawBox(graphics, door);
		drawObject(graphics, door);
	}

	private void drawApproach(Graphics2D graphics)
	{
		final TileObject approach = approachTracker.getApproach();
		// One thing to click at a time: the door on the way there comes first.
		if (approach == null || pathTracker.getEntranceObject() != null)
		{
			return;
		}
		drawDoor(graphics, approach);
		TargetArrow.draw(graphics, approach.getCanvasLocation(ARROW_GAP),
			config.highlightColor(), APPROACH_ARROW_SCALE);
	}

	private void drawBanks(Graphics2D graphics)
	{
		if (!config.highlightBanks())
		{
			return;
		}
		for (NPC banker : bankTracker.getNpcs())
		{
			outlineRenderer.drawOutline(
				banker, OUTLINE_WIDTH, config.highlightColor(), OUTLINE_FEATHER);
		}
		for (TileObject booth : bankTracker.getObjects())
		{
			drawObject(graphics, booth);
		}
	}

	private void drawGroundItems(Graphics2D graphics)
	{
		if (client.getLocalPlayer() == null)
		{
			return;
		}

		final Color colour = config.highlightColor();
		for (GroundItemTracker.Pile pile : groundItems.getPiles())
		{
			final LocalPoint at = pile.getTile().getLocalLocation();
			if (at == null)
			{
				continue;
			}
			final ItemLayer layer = pile.getTile().getItemLayer();
			final int height = layer == null ? 0 : layer.getHeight();
			boolean outlined = false;
			for (TileItem item : pile.getStacks())
			{
				if (layer != null && item.getModel() != null)
				{
					outlineRenderer.drawOutline(layer, item, OUTLINE_WIDTH, colour, OUTLINE_FEATHER);
					outlined = true;
				}
			}
			final Polygon poly = outlined ? null : Perspective.getCanvasTilePoly(client, at);
			if (poly != null)
			{
				graphics.setColor(colour);
				graphics.drawPolygon(poly);
			}

			// One line for each item, stacked upwards from the pile.
			final int line = graphics.getFontMetrics().getHeight();
			int up = 0;
			Point top = null;
			for (Map.Entry<Integer, Integer> item : pile.getItems().entrySet())
			{
				final String name = pickUp(
					itemManager.getItemComposition(item.getKey()).getName(), item.getValue());
				final Point text = Perspective.getCanvasTextLocation(
					client, graphics, at, name, height + ARROW_GAP);
				if (text == null)
				{
					continue;
				}
				final Point placed = new Point(text.getX(), text.getY() - up);
				OverlayUtil.renderTextLocation(graphics, placed, name, colour);
				top = new Point(
					placed.getX() + graphics.getFontMetrics().stringWidth(name) / 2, placed.getY() - line);
				up += line;
			}
			if (top != null && config.showTargetArrow())
			{
				TargetArrow.draw(graphics, top, colour);
			}
		}
	}

	private boolean itemMarkedAt(WorldPoint tile)
	{
		for (GroundItemTracker.Pile pile : groundItems.getPiles())
		{
			if (tile.equals(pile.getTile().getWorldLocation()))
			{
				return true;
			}
		}
		return false;
	}

	static String pickUp(String name, int count)
	{
		return "Take " + name + (count > 1 ? " x" + count : "");
	}

	private void drawTarget(Graphics2D graphics)
	{
		final Step step = tracker.getStep();
		final Target target = step == null ? null : step.getTarget();
		final QuestHelperSteps.Instruction instruction = tracker.getNavigationInstruction();
		final boolean fromQuest = instruction != null && !instruction.getIds().isEmpty();

		// A name the wiki could not confirm is opt-in.
		if (!fromQuest && tracker.getActiveTravel() == null
			&& (target == null || (!target.isWikiBacked() && !config.highlightUnconfirmed())))
		{
			return;
		}

		// One instruction uses the same icon on every matched entity.
		final BufferedImage sprite = instruction == null || !instruction.hasIcon()
			? null : itemManager.getImage(instruction.getIcon());

		if (config.highlightNpcs())
		{
			for (NPC npc : tracker.getNpcs())
			{
				outlineRenderer.drawOutline(
					npc, OUTLINE_WIDTH, config.highlightColor(), OUTLINE_FEATHER);
				if (config.showTargetArrow())
				{
					// An empty string still measures a text box, which is what positions the point; the arrow is
					// drawn, not written.
					TargetArrow.draw(
						graphics,
						npc.getCanvasTextLocation(graphics, "", npc.getLogicalHeight() + ARROW_GAP),
						config.highlightColor());
				}
				drawIcon(graphics, sprite, npc);
			}
		}

		final boolean course = step != null && step.getCourse() != null && config.highlightCourses();
		if (config.highlightObjects() || course)
		{
			for (TileObject object : tracker.getObjects())
			{
				// A gap or a roof's edge is hard to see, so the box is filled in as well.
				if (course) { drawBox(graphics, object); }
				drawObject(graphics, object);
				if (config.showTargetArrow())
				{
					TargetArrow.draw(
						graphics, object.getCanvasLocation(ARROW_GAP), config.highlightColor());
				}
				if (sprite != null)
				{
					drawIcon(graphics, sprite, object.getCanvasLocation(ICON_HEIGHT));
				}
			}
		}
	}

	private void drawIcon(Graphics2D graphics, BufferedImage sprite, Actor actor)
	{
		if (sprite == null)
		{
			return;
		}
		final Point at = actor.getCanvasImageLocation(sprite, actor.getLogicalHeight());
		if (at != null)
		{
			graphics.drawImage(sprite, at.getX(), at.getY(), null);
		}
	}

	private void drawIcon(Graphics2D graphics, BufferedImage sprite, Point at)
	{
		if (sprite == null || at == null)
		{
			return;
		}
		graphics.drawImage(sprite, at.getX(), at.getY(), null);
	}

	private void drawBox(Graphics2D graphics, TileObject object)
	{
		final Shape box = object.getClickbox();
		if (box == null) { return; }
		final Color colour = config.highlightColor();
		graphics.setColor(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), colour.getAlpha() * 90 / 255));
		graphics.fill(box);
	}

	private void drawObject(Graphics2D graphics, TileObject object)
	{
		final Shape hull = object.getClickbox();
		if (hull != null)
		{
			OverlayUtil.renderPolygon(graphics, hull, config.highlightColor());
			return;
		}
		// Some scenery has no clickbox; fall back to a marker on its tile.
		final Point canvas = object.getCanvasLocation();
		if (canvas != null)
		{
			OverlayUtil.renderTextLocation(graphics, canvas, "*", config.highlightColor());
		}
	}
}
