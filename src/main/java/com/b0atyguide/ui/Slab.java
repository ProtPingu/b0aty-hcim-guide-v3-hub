// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import javax.swing.JPanel;

/** A panel with round corners, and an outline when it has one. */
class Slab extends JPanel
{
	private static final int ARC = 12;

	private Color fill;
	private Color edge;

	Slab(LayoutManager layout, Color fill)
	{
		super(layout);
		this.fill = fill;
		setOpaque(false);
	}

	void setFill(Color fill)
	{
		if (this.fill == fill) { return; }
		this.fill = fill;
		repaint();
	}

	/** Null for none. */
	void setEdge(Color edge)
	{
		if (this.edge == edge) { return; }
		this.edge = edge;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		if (fill == null && edge == null) { return; }
		final Graphics2D g = Look.smooth(graphics);
		if (fill != null)
		{
			g.setColor(fill);
			g.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
		}
		if (edge != null)
		{
			g.setColor(edge);
			g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
		}
		g.dispose();
	}
}
