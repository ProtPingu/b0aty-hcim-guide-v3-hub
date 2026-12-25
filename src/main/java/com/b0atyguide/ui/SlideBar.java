// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import com.b0atyguide.look.Penguin;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JComponent;

/** How far through the guide, with the penguin sliding along it. */
class SlideBar extends JComponent
{
	private static final int TRACK = 5;
	private static final int PENGUIN = 15;
	private static final int HEIGHT = PENGUIN + 4;

	private double part;

	SlideBar()
	{
		setAlignmentX(LEFT_ALIGNMENT);
		setMinimumSize(new Dimension(0, HEIGHT));
		setPreferredSize(new Dimension(100, HEIGHT));
		setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
	}

	/** @param part from 0, not started, to 1, finished */
	void setPart(double part)
	{
		this.part = Math.max(0, Math.min(1, part));
		repaint();
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		final Graphics2D g = Look.smooth(graphics);
		final int y = getHeight() - TRACK - 1;
		final double length = Penguin.slideWidth(PENGUIN);
		final double at = part * (getWidth() - length);
		g.setColor(Look.LINE);
		g.fillRoundRect(0, y, getWidth(), TRACK, TRACK, TRACK);
		g.setColor(Look.ICE);
		g.fillRoundRect(0, y, (int) Math.round(at + length / 2), TRACK, TRACK, TRACK);
		Penguin.slide(g, at, y - PENGUIN + 3, PENGUIN);
		g.dispose();
	}
}
