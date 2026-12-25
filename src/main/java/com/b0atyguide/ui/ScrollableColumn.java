// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;

/** A vertical column that is never wider than the viewport showing it. */
class ScrollableColumn extends JPanel implements Scrollable
{
	/** A thin bar in the plugin's own colours. */
	static void slim(JScrollPane pane)
	{
		pane.getVerticalScrollBar().putClientProperty("FlatLaf.style",
			"track: #0D141C; thumb: #34495A; hoverThumbColor: #5CE1F0; pressedThumbColor: #5CE1F0; "
				+ "hoverTrackColor: #0D141C; width: 7; thumbArc: 999; showButtons: false");
	}

	/** The text inside is told its width first, so the heights added up here are the real ones. */
	@Override
	public Dimension getPreferredSize()
	{
		if (getParent() instanceof JViewport && getParent().getWidth() > 0)
		{
			fit(this, getParent().getWidth());
		}
		return super.getPreferredSize();
	}

	private static boolean fit(Component component, int width)
	{
		if (component instanceof WrappedText) { return ((WrappedText) component).setWrapWidth(width); }
		if (!(component instanceof Container) || !component.isVisible()) { return false; }
		final Container container = (Container) component;
		final Insets insets = container.getInsets();
		final int inside = width - insets.left - insets.right;
		int middle = inside;
		Component west = null;
		Component east = null;
		if (container.getLayout() instanceof BorderLayout)
		{
			final BorderLayout layout = (BorderLayout) container.getLayout();
			west = layout.getLayoutComponent(BorderLayout.WEST);
			east = layout.getLayoutComponent(BorderLayout.EAST);
			for (Component side : new Component[]{west, east})
			{
				if (side != null && side.isVisible()) { middle -= side.getPreferredSize().width + layout.getHgap(); }
			}
		}
		boolean changed = false;
		for (Component child : container.getComponents())
		{
			if (child == west || child == east) { continue; }
			final boolean across = container.getLayout() instanceof BorderLayout
				&& ((BorderLayout) container.getLayout()).getConstraints(child) != BorderLayout.CENTER;
			changed |= fit(child, Math.max(1, across ? inside : middle));
		}
		// Each layout remembers the sizes it was told before, so each has to forget them.
		if (changed) { container.invalidate(); }
		return changed;
	}

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return orientation == SwingConstants.VERTICAL
			? visibleRect.height
			: visibleRect.width;
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		// False, or the column would be squashed to the viewport and never scroll.
		return false;
	}
}
