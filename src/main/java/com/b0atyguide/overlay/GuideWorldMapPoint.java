// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import java.awt.image.BufferedImage;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;

/** The current step's destination, marked on the world map. */
public class GuideWorldMapPoint extends WorldMapPoint
{
	GuideWorldMapPoint(WorldPoint point, BufferedImage image)
	{
		super(point, image);
		// Snapping keeps the marker on the edge of the map when the target is off it, which is the case that
		// actually needs pointing at.
		setSnapToEdge(true);
		setJumpOnClick(true);
	}
}
