// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.Spell;
import com.b0atyguide.data.Step;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Rings the spell a step says to cast. */
public class SpellOverlay extends Overlay
{
	private static final int PADDING = 2;

	@Inject
	private Client client;

	@Inject
	private SceneTracker tracker;

	@Inject
	private PingusHcimGuideConfig config;

	@Inject
	public SpellOverlay()
	{
		setPosition(OverlayPosition.DYNAMIC);
		// The spellbook is a widget, so anything under this layer is hidden by it rather than drawn on it.
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.highlightSpell())
		{
			return null;
		}

		final Step step = tracker.getStep();
		final Spell spell = step == null ? null : step.getSpell();
		if (spell == null || !spell.isUsable())
		{
			return null;
		}

		final Widget widget = client.getWidget(spell.getWidget());
		if (widget == null || widget.isHidden())
		{
			return null;
		}

		final Rectangle bounds = widget.getBounds();
		if (bounds == null || bounds.isEmpty())
		{
			return null;
		}

		Ring.draw(graphics, bounds, config.highlightColor(), PADDING);
		return null;
	}
}
