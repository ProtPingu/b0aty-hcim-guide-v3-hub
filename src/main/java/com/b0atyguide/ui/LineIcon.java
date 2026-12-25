// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import javax.swing.Icon;

/** The small line drawings of the sidebar. */
class LineIcon implements Icon
{
	enum Kind { SEARCH, DOWN, UP, RIGHT }

	private final Kind kind;
	private final int size;
	private final Color colour;

	LineIcon(Kind kind, int size, Color colour)
	{
		this.kind = kind;
		this.size = size;
		this.colour = colour;
	}

	@Override
	public void paintIcon(Component c, Graphics graphics, int x, int y)
	{
		final Graphics2D g = Look.smooth(graphics);
		g.translate(x, y);
		g.scale(size / 12.0, size / 12.0);
		g.setColor(colour);
		g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		final Path2D path = new Path2D.Double();
		switch (kind)
		{
			case SEARCH:
				g.drawOval(1, 1, 7, 7);
				path.moveTo(7.4, 7.4);
				path.lineTo(11, 11);
				break;
			case DOWN:
				path.moveTo(2, 4);
				path.lineTo(6, 8);
				path.lineTo(10, 4);
				break;
			case UP:
				path.moveTo(2, 8);
				path.lineTo(6, 4);
				path.lineTo(10, 8);
				break;
			default:
				path.moveTo(4, 2);
				path.lineTo(8, 6);
				path.lineTo(4, 10);
				break;
		}
		g.draw(path);
		g.dispose();
	}

	@Override
	public int getIconWidth() { return size; }

	@Override
	public int getIconHeight() { return size; }
}
