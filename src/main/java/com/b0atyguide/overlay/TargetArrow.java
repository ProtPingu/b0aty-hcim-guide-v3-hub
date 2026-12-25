// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import net.runelite.api.Point;

/** A downward chevron floating above whatever the current step points at. */
final class TargetArrow
{
	private static final int WIDTH = 14;
	private static final int HEIGHT = 12;
	private static final int BOB = 3;
	private static final int BOB_PERIOD_MS = 1200;

	private TargetArrow()
	{
	}

	/** @param anchor point just above the target, in canvas space */
	static void draw(Graphics2D graphics, Point anchor, Color color)
	{
		draw(graphics, anchor, color, 1.0f);
	}

	/** @param anchor point just above the target, in canvas space */
	static void draw(Graphics2D graphics, Point anchor, Color color, float scale)
	{
		if (anchor == null)
		{
			return;
		}
		final int width = Math.max(4, Math.round(WIDTH * scale));
		final int height = Math.max(4, Math.round(HEIGHT * scale));

		// A slow bob draws the eye without the strobing that a fast blink causes.
		final double phase = (System.currentTimeMillis() % BOB_PERIOD_MS) / (double) BOB_PERIOD_MS;
		final int offset = (int) Math.round(BOB * Math.sin(phase * 2 * Math.PI));

		final int x = anchor.getX();
		final int y = anchor.getY() + Math.round(offset * scale);

		final Polygon arrow = new Polygon(
			new int[]{x - width / 2, x + width / 2, x},
			new int[]{y - height, y - height, y},
			3);

		final Object priorHint = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

		graphics.setColor(new Color(0, 0, 0, 130));
		graphics.fillPolygon(new Polygon(
			new int[]{x - width / 2 - 1, x + width / 2 + 1, x},
			new int[]{y - height - 1, y - height - 1, y + 2},
			3));

		graphics.setColor(opaque(color));
		graphics.fillPolygon(arrow);
		graphics.setColor(Color.WHITE);
		graphics.drawPolygon(arrow);

		if (priorHint != null)
		{
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, priorHint);
		}
	}

	private static Color opaque(Color color)
	{
		return new Color(color.getRed(), color.getGreen(), color.getBlue());
	}
}
