// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import javax.swing.AbstractButton;
import javax.swing.Icon;

/** How much of a bank is done, as a ring that closes and then becomes a tick. */
class BankRing implements Icon
{
	private static final int SIZE = 18;
	private static final BasicStroke RING = new BasicStroke(2.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND);

	private int done;
	private int total;
	private boolean here;

	/** @return whether that is news */
	boolean set(int done, int total, boolean here)
	{
		if (done == this.done && total == this.total && here == this.here) { return false; }
		this.done = done;
		this.total = total;
		this.here = here;
		return true;
	}

	@Override
	public void paintIcon(Component c, Graphics graphics, int x, int y)
	{
		final Graphics2D g = Look.smooth(graphics);
		g.translate(x, y);
		final boolean full = total > 0 && done == total;
		final Color colour = full ? Look.DONE : here ? Look.ICE : Look.MIST;
		if (full)
		{
			g.setColor(colour);
			g.fillOval(1, 1, SIZE - 2, SIZE - 2);
		}
		else
		{
			g.setStroke(RING);
			g.setColor(Look.LINE);
			g.drawOval(2, 2, SIZE - 4, SIZE - 4);
			if (done > 0)
			{
				g.setColor(colour);
				g.draw(new Arc2D.Double(2, 2, SIZE - 4, SIZE - 4, 90, -360.0 * done / total, Arc2D.OPEN));
			}
		}
		final boolean over = c instanceof AbstractButton && ((AbstractButton) c).getModel().isRollover();
		if (full || over)
		{
			// The tick shows what a click does before it is clicked.
			if (!full) { g.setComposite(AlphaComposite.SrcOver.derive(0.7f)); }
			tick(g, SIZE / 2.0, SIZE / 2.0, full ? Look.NIGHT : Look.SNOW);
		}
		g.dispose();
	}

	static void tick(Graphics2D g, double x, double y, Color colour)
	{
		g.setColor(colour);
		g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		final Path2D path = new Path2D.Double();
		path.moveTo(x - 3.2, y + 0.2);
		path.lineTo(x - 0.9, y + 2.6);
		path.lineTo(x + 3.4, y - 2.6);
		g.draw(path);
	}

	@Override
	public int getIconWidth() { return SIZE; }

	@Override
	public int getIconHeight() { return SIZE; }
}
