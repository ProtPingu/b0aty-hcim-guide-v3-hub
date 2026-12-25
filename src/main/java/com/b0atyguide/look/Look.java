// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.look;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** The plugin's own colours and type, shared by the sidebar and what is drawn over the game. */
public final class Look
{
	/** Behind everything. */
	public static final Color NIGHT = new Color(0x0D141C);
	/** What lies on it: banks, the search box, the step you are on. */
	public static final Color FLOE = new Color(0x17222D);
	public static final Color FLOE_HOVER = new Color(0x20303E);
	/** The part of the route still to walk, and outlines. */
	public static final Color LINE = new Color(0x34495A);
	public static final Color SNOW = new Color(0xEAF2F7);
	public static final Color MIST = new Color(0x93A7B6);
	/** Where you are, and what to press. */
	public static final Color ICE = new Color(0x5CE1F0);
	/** Still to get. */
	public static final Color BEAK = new Color(0xFFA24A);
	public static final Color DONE = new Color(0x4FB58A);
	/** Text of a step that is behind you. */
	public static final Color PAST = new Color(0x71879A);

	private static final String FACE = face();

	private Look()
	{
	}

	private static String face()
	{
		final String wanted = "Segoe UI";
		return wanted.equals(new Font(wanted, Font.PLAIN, 12).getFamily()) ? wanted : Font.SANS_SERIF;
	}

	public static Font font(int size)
	{
		return new Font(FACE, Font.PLAIN, Math.max(size, 9));
	}

	public static Font bold(int size)
	{
		return new Font(FACE, Font.BOLD, Math.max(size, 9));
	}

	/** A copy to draw smooth shapes with. */
	public static Graphics2D smooth(Graphics graphics)
	{
		final Graphics2D copy = (Graphics2D) graphics.create();
		copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		copy.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		return copy;
	}

	public static Color fade(Color colour, int alpha)
	{
		return new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), alpha);
	}
}
