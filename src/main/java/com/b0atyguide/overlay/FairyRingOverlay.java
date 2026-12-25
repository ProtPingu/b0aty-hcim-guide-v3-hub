// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.path.QuickRoute;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** At a fairy ring: the code to dial, and its line in the travel log to click instead. */
public class FairyRingOverlay extends Overlay
{
	private static final int PADDING = 2;
	private static final int GAP = 8;

	private final Client client;
	private final SceneTracker tracker;
	private final QuickRoute route;
	private final PingusHcimGuideConfig config;

	@Inject
	FairyRingOverlay(Client client, SceneTracker tracker, QuickRoute route, PingusHcimGuideConfig config)
	{
		this.client = client;
		this.tracker = tracker;
		this.route = route;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		final String code = config.quickestRoute() ? route.ringFor(tracker.getStep()) : null;
		if (code == null) { return null; }
		final Widget confirm = client.getWidget(InterfaceID.Fairyrings.CONFIRM);
		if (shown(confirm))
		{
			final Rectangle over = confirm.getBounds();
			Ring.tag(graphics, "Dial " + code, over.x + over.width / 2, over.y - GAP,
				config.highlightColor(), FontManager.getRunescapeBoldFont());
		}
		final Widget contents = client.getWidget(InterfaceID.FairyringsLog.CONTENTS);
		if (!shown(contents)) { return null; }
		final Widget row = row(contents, code);
		if (row == null) { return null; }
		if (!MinigameOverlay.inSight(row.getBounds(), contents.getBounds()))
		{
			final Widget scrollbar = client.getWidget(InterfaceID.FairyringsLog.SCROLLBAR);
			if (shown(scrollbar)) { Ring.draw(graphics, scrollbar.getBounds(), config.highlightColor(), PADDING); }
			return null;
		}
		final Shape before = graphics.getClip();
		final Rectangle window = contents.getBounds();
		graphics.clipRect(window.x - PADDING, window.y - PADDING,
			window.width + 2 * PADDING, window.height + 2 * PADDING);
		Ring.draw(graphics, row.getBounds(), config.highlightColor(), PADDING);
		graphics.setClip(before);
		return null;
	}

	private Widget row(Widget contents, String code)
	{
		// Four codes in a row is the fairy hideout, which has a line of its own.
		if (code.contains("-"))
		{
			final Widget hideout = client.getWidget(InterfaceID.FairyringsLog.HIDEOUT);
			return shown(hideout) ? hideout : null;
		}
		final Widget favourites = client.getWidget(InterfaceID.FairyringsLog.FAVES);
		for (Widget from : new Widget[]{favourites, contents})
		{
			if (!shown(from)) { continue; }
			for (Widget[] rows : new Widget[][]{from.getStaticChildren(), from.getDynamicChildren()})
			{
				if (rows == null) { continue; }
				for (Widget row : rows)
				{
					if (shown(row) && isCode(row.getText(), code)) { return row; }
				}
			}
		}
		return null;
	}

	/** Shortest Path writes in front of the code, so only its end is looked at. */
	static boolean isCode(String text, String code)
	{
		return text != null && text.replaceAll("<[^>]*>", "").trim().endsWith(code);
	}

	private static boolean shown(Widget widget)
	{
		return widget != null && !widget.isHidden() && widget.getBounds() != null && !widget.getBounds().isEmpty();
	}
}
