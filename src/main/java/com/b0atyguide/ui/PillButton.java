// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import javax.swing.BorderFactory;
import javax.swing.JButton;

/** A round-ended button: filled for the thing to do, outlined for the rest. */
class PillButton extends JButton
{
	private final boolean filled;

	PillButton(String text, boolean filled, Font font)
	{
		super(text);
		this.filled = filled;
		setFont(font);
		setOpaque(false);
		setContentAreaFilled(false);
		setBorderPainted(false);
		setFocusPainted(false);
		setMargin(new Insets(0, 0, 0, 0));
		setBorder(BorderFactory.createEmptyBorder(3, 10, 4, 10));
		setForeground(filled ? Look.NIGHT : Look.SNOW);
		setCursor(new Cursor(Cursor.HAND_CURSOR));
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		final Graphics2D g = Look.smooth(graphics);
		final int arc = getHeight();
		final boolean lit = getModel().isRollover() || isFocusOwner();
		if (filled)
		{
			g.setColor(lit ? Look.SNOW : Look.ICE);
			g.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
		}
		else
		{
			final Color edge = lit ? Look.ICE : Look.LINE;
			g.setColor(edge);
			g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
		}
		g.dispose();
		super.paintComponent(graphics);
	}
}
