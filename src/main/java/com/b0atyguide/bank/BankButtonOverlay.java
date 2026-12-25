// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.SetupPart;
import com.b0atyguide.overlay.Ring;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Rings the bank's buttons and slots: deposit inventory, the placeholder lock, where to drop the coins, and the
 * way through the PIN settings.
 */
public class BankButtonOverlay extends Overlay
{
	private static final int PADDING = 1;

	private static final int[] DEPOSIT = {
		InterfaceID.Bankmain.DEPOSITINV, InterfaceID.BankDepositbox.DEPOSIT_INV,
	};

	private static final int[] PIN = {
		InterfaceID.BankpinSettings.SET, InterfaceID.BankpinSettings.WARNING_YES_CONTAINER,
	};

	private final Client client;
	private final PingusHcimGuideConfig config;
	private final BankHelper helper;

	@Inject
	BankButtonOverlay(Client client, PingusHcimGuideConfig config, BankHelper helper)
	{
		this.client = client;
		this.config = config;
		this.helper = helper;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		final BankAdvice advice = helper.getAdvice();
		if (config.markDeposits() && advice != null && advice.isDepositInventory())
		{
			for (int button : DEPOSIT) { ring(graphics, client.getWidget(button), ""); }
		}

		final SetupPart part = helper.getPart();
		if (part == null || !config.highlightInterfaces())
		{
			return null;
		}
		if (part.getClick() > 0)
		{
			ring(graphics, client.getWidget(part.getClick()), "Click");
		}
		if (part.isPin())
		{
			for (int button : PIN) { ring(graphics, client.getWidget(button), "Click"); }
		}
		final Widget bank = helper.getMoveTo() < 0 ? null : client.getWidget(InterfaceID.Bankmain.ITEMS);
		if (bank != null)
		{
			ring(graphics, bank.getChild(helper.getMoveTo()), "Here");
		}
		return null;
	}

	private void ring(Graphics2D graphics, Widget widget, String word)
	{
		final Rectangle bounds = widget == null || widget.isHidden() ? null : widget.getBounds();
		if (bounds == null || bounds.isEmpty())
		{
			return;
		}
		Ring.draw(graphics, bounds, config.highlightColor(), PADDING);
		if (config.describeHighlightedItems())
		{
			Ring.drawWord(graphics, bounds, word, config.highlightColor());
		}
	}
}
