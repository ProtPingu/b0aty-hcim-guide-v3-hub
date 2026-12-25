// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.overlay.GuideIcon;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.SoundEffectID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.game.SpriteOverride;

/** The button in the bank that switches between the step's items and everything. */
@Singleton
public class BankFilterButton
{
	private static final int X = 381;
	private static final int Y = 5;
	private static final int SIZE = 25;
	private static final int INSET = 3;
	private static final int BUTTON = 195;
	private static final int BUTTON_PRESSED = 196;
	private static final String NAME = "<col=ff9040>Pingu's guide</col>";

	private static final String ACTION = "View tag tab";

	private static final int ICON = -0xB0A7;

	private static final class Icon implements SpriteOverride
	{
		@Override
		public int getSpriteId() { return ICON; }

		@Override
		public String getFileName() { return GuideIcon.BANK_RESOURCE; }
	}

	private final SpriteOverride[] icons = {new Icon()};

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private SpriteManager sprites;

	private Widget background;
	private Widget icon;
	private boolean iconLoaded;
	private Runnable onPress;

	/** Each tick the bank is open: put the button there if it is not, and show its state. */
	public void update(boolean pressed, Runnable whenPressed)
	{
		onPress = whenPressed;
		final Widget parent = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		if (parent == null) { return; }
		if (!isIn(parent, background))
		{
			if (!iconLoaded)
			{
				sprites.addSpriteOverrides(icons);
				iconLoaded = true;
			}
			background = add(parent, X, Y, SIZE, BUTTON);
			background.setName(NAME);
			background.setAction(1, ACTION);
			// Later, not now: this runs inside the game's own script for the click.
			background.setOnOpListener((JavaScriptCallback) event -> clientThread.invokeLater(this::press));
			background.setHasListener(true);
			icon = add(parent, X + INSET, Y + INSET, SIZE - 2 * INSET, ICON);
		}
		final int sprite = pressed ? BUTTON_PRESSED : BUTTON;
		if (background.getSpriteId() != sprite)
		{
			background.setSpriteId(sprite);
			background.revalidate();
		}
	}

	private void press()
	{
		if (onPress == null) { return; }
		client.playSoundEffect(SoundEffectID.UI_BOOP);
		onPress.run();
	}

	private static boolean isIn(Widget parent, Widget child)
	{
		return child != null && parent.getChild(child.getIndex()) == child;
	}

	private static Widget add(Widget parent, int x, int y, int size, int sprite)
	{
		final Widget widget = parent.createChild(-1, WidgetType.GRAPHIC);
		widget.setOriginalX(x);
		widget.setOriginalY(y);
		widget.setOriginalWidth(size);
		widget.setOriginalHeight(size);
		widget.setSpriteId(sprite);
		widget.revalidate();
		return widget;
	}

	public void remove()
	{
		onPress = null;
		if (background != null)
		{
			background.setHidden(true);
			icon.setHidden(true);
			background = null;
			icon = null;
		}
	}

	public void shutDown()
	{
		remove();
		if (iconLoaded)
		{
			sprites.removeSpriteOverrides(icons);
			iconLoaded = false;
		}
	}
}
