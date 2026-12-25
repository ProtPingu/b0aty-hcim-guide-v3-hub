// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.look.Look;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import net.runelite.client.ui.FontManager;

/** Rings a rectangle in the highlight colour: a translucent wash inside, a solid border just outside it. */
public final class Ring
{
	private static final int FILL_ALPHA = 60;
	private static final int TAG_ALPHA = 215;
	private static final int TAG_PAD = 3;

	private Ring()
	{
	}

	/**
	 * @param padding how far outside {@code bounds} the border sits; inventory icons sit closer together than
	 * spell icons do
	 */
	public static void draw(Graphics2D graphics, Rectangle bounds, Color colour, int padding)
	{
		graphics.setColor(
			new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), FILL_ALPHA));
		graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
		graphics.setColor(colour);
		graphics.drawRect(
			bounds.x - padding, bounds.y - padding,
			bounds.width + padding, bounds.height + padding);
	}

	/** Along the bottom of the slot: the top left corner is where the game puts the stack size. */
	public static void drawWord(Graphics2D graphics, Rectangle bounds, String word, Color colour)
	{
		if (word.isEmpty())
		{
			return;
		}
		tag(graphics, word, bounds.x + bounds.width / 2, bounds.y + bounds.height, colour,
			FontManager.getRunescapeSmallFont());
	}

	/** A word on a dark tag, so it reads over whatever is behind it. */
	static void tag(Graphics2D graphics, String word, int middle, int baseline, Color colour, Font font)
	{
		final Font before = graphics.getFont();
		graphics.setFont(font);
		final FontMetrics metrics = graphics.getFontMetrics();
		final int width = metrics.stringWidth(word);
		final int x = middle - width / 2;
		final int tall = metrics.getAscent() + 1;
		final Graphics2D smooth = Look.smooth(graphics);
		smooth.setColor(Look.fade(Look.NIGHT, TAG_ALPHA));
		smooth.fillRoundRect(x - TAG_PAD, baseline - metrics.getAscent(), width + 2 * TAG_PAD, tall + 1, 6, 6);
		smooth.dispose();
		graphics.setColor(colour);
		graphics.drawString(word, x, baseline);
		graphics.setFont(before);
	}
}
