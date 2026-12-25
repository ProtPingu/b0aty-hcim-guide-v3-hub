// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Insets;
import java.util.Locale;
import javax.swing.JTextArea;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;
import javax.swing.text.View;

/** Read-only text that genuinely reflows to whatever width it is given. */
class WrappedText extends JTextArea
{
	private static final Highlighter.HighlightPainter MATCH_PAINTER =
		new DefaultHighlighter.DefaultHighlightPainter(Look.fade(Look.BEAK, 120));

	WrappedText(String text, Color foreground)
	{
		super(text);
		setLineWrap(true);
		setWrapStyleWord(true);
		setEditable(false);
		setOpaque(false);
		setFocusable(false);
		setBorder(null);
		// A JTextArea carries its own margin on top of its border, so clearing the border alone still leaves the
		// text inset from where it should sit.
		setMargin(new Insets(0, 0, 0, 0));
		setForeground(foreground);
		// A JTextArea reports a preferred width wide enough for its longest line until something constrains it.
		setMinimumSize(new Dimension(0, 0));
	}

	private int wrapWidth;

	/** Say how wide this will be before it is laid out. */
	boolean setWrapWidth(int width)
	{
		if (width == wrapWidth) { return false; }
		wrapWidth = width;
		return true;
	}

	@Override
	public Dimension getPreferredSize()
	{
		if (wrapWidth <= 0) { return super.getPreferredSize(); }
		final Insets insets = getInsets();
		final View view = getUI().getRootView(this);
		view.setSize(Math.max(1, wrapWidth - insets.left - insets.right), Integer.MAX_VALUE);
		return new Dimension(wrapWidth,
			(int) Math.ceil(view.getPreferredSpan(View.Y_AXIS)) + insets.top + insets.bottom);
	}

	void highlightMatches(String filter)
	{
		final Highlighter highlighter = getHighlighter();
		highlighter.removeAllHighlights();
		if (filter == null || filter.isEmpty())
		{
			return;
		}

		final String haystack = getText().toLowerCase(Locale.ROOT);
		int at = haystack.indexOf(filter);
		while (at >= 0)
		{
			try
			{
				highlighter.addHighlight(at, at + filter.length(), MATCH_PAINTER);
			}
			catch (BadLocationException e)
			{
				// Offsets come from this component's own text, so this cannot happen; if it somehow does, a
				// missing highlight is not worth failing a render for.
				return;
			}
			at = haystack.indexOf(filter, at + filter.length());
		}
	}
}
