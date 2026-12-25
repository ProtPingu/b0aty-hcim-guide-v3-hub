// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.Destination;
import com.b0atyguide.data.QuestHelperSteps;
import java.util.Collections;
import java.util.ArrayList;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Target;
import java.awt.image.BufferedImage;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import net.runelite.client.util.ImageUtil;

/** Marks where the current step happens on the world map. */
@Singleton
public class WorldMapMarker
{
	@Inject
	private WorldMapPointManager manager;

	@Inject
	private PingusHcimGuideConfig config;

	private static final int RING = 2;

	private BufferedImage icon;

	private Color drawnIn;
	private static final int MAX_MARKERS = 6;

	private final List<GuideWorldMapPoint> placed = new ArrayList<>();

	/** Put the marker where this step happens, or take it away. */
	public void setStep(Step step)
	{
		setStep(step, null);
	}

	/** The step, and the Quest Helper instruction chosen for it. */
	public void setStep(Step step, QuestHelperSteps.Instruction instruction)
	{
		clear();
		if (!config.showWorldMapPoint() || step == null)
		{
			return;
		}

		final List<WorldPoint> points = locate(step, instruction);
		if (points.isEmpty())
		{
			return;
		}

		final Color colour = config.highlightColor();
		if (icon == null || !colour.equals(drawnIn))
		{
			final BufferedImage source =
				ImageUtil.loadImageResource(WorldMapMarker.class, GuideIcon.RESOURCE);
			if (source == null)
			{
				return;
			}
			icon = ringed(
				ImageUtil.resizeImage(source, GuideIcon.WORLD_MAP, GuideIcon.WORLD_MAP),
				colour);
			drawnIn = colour;
		}

		// Several coordinates means the data could not say which one.
		final boolean several = points.size() > 1;
		for (WorldPoint point : points)
		{
			final GuideWorldMapPoint marker = new GuideWorldMapPoint(point, icon);
			marker.setName("B0aty Guide");
			marker.setTooltip(several
				? step.getText() + " (one of " + points.size() + " possible places)"
				: step.getText());
			placed.add(marker);
			manager.add(marker);
		}
	}

	public void clear()
	{
		for (GuideWorldMapPoint marker : placed)
		{
			manager.remove(marker);
		}
		placed.clear();
		// Belt and braces: a marker left behind by a crashed shutdown would otherwise sit on the map for the rest
		// of the session.
		manager.removeIf(p -> p instanceof GuideWorldMapPoint);
	}

	/** Where the step happens. */
	public static List<WorldPoint> locate(Step step, QuestHelperSteps.Instruction chosen)
	{
		// Quest Helper first, unless the step names something of its own.
		final QuestHelperSteps.Instruction instruction = step.navigationInstruction(chosen);
		if (instruction != null && instruction.isInventoryOnly()) { return Collections.emptyList(); }
		if (instruction != null)
		{
			final List<WorldPoint> exact =
				all(Collections.singletonList(instruction.getPoint()));
			if (!exact.isEmpty())
			{
				return exact;
			}
		}

		final Destination destination = step.getDestination();
		if (destination != null && !destination.isAmbiguous())
		{
			final List<WorldPoint> places = all(destination.getPoints());
			if (!places.isEmpty())
			{
				return places;
			}
		}

		final Target target = step.getTarget();
		final List<WorldPoint> fromTarget =
			target == null || target.isScattered()
				? Collections.emptyList() : all(target.getPoints());
		if (!fromTarget.isEmpty())
		{
			return fromTarget;
		}

		// Last, and only into silence: where the item lies on the ground.
		final List<List<Integer>> lying = new ArrayList<>();
		for (Step.Spawn spawn : step.getSpawns())
		{
			lying.addAll(spawn.getPoints());
		}
		return all(lying);
	}

	private static List<WorldPoint> all(List<List<Integer>> points)
	{
		final List<WorldPoint> out = new ArrayList<>();
		for (List<Integer> raw : points)
		{
			if (raw != null && raw.size() >= 3)
			{
				out.add(new WorldPoint(raw.get(0), raw.get(1), raw.get(2)));
			}
			if (out.size() >= MAX_MARKERS)
			{
				break;
			}
		}
		return out;
	}

	private static BufferedImage ringed(BufferedImage icon, Color colour)
	{
		final int size = icon.getWidth() + RING * 4;
		final BufferedImage out =
			new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D graphics = out.createGraphics();
		graphics.setRenderingHint(
			RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

		// A dark disc behind it, so the ring reads against pale coastline and dark dungeon alike.
		graphics.setColor(new Color(0, 0, 0, 150));
		graphics.fillOval(0, 0, size - 1, size - 1);

		graphics.drawImage(icon, RING * 2, RING * 2, null);

		graphics.setColor(colour);
		graphics.setStroke(new BasicStroke(RING));
		graphics.drawOval(RING / 2, RING / 2, size - RING - 1, size - RING - 1);
		graphics.dispose();
		return out;
	}

}
