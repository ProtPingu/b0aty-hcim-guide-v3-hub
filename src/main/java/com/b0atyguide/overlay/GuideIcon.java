// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

/** The plugin's icon, and the sizes it is drawn at. */
public final class GuideIcon
{
	public static final String RESOURCE = "/com/b0atyguide/guide_icon.png";
	public static final String BANK_RESOURCE = "/com/b0atyguide/guide_icon_bank.png";

	/** RuneLite's sidebar buttons are small squares; larger overflows the button. */
	public static final int SIDEBAR = 20;

	/** Deliberately larger than the game's own map icons. */
	public static final int WORLD_MAP = 32;

	private GuideIcon()
	{
	}
}
