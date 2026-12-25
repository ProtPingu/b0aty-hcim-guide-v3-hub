// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

/** The spellbook entry a step says to cast. */
public class Spell
{
	private String name;
	private int widget;

	/** The RuneLite MagicSpellbook constant, for logs and for diffing the data. */
	public String getName()
	{
		return name;
	}

	/** The widget id to outline. */
	public int getWidget()
	{
		return widget;
	}

	public boolean isUsable()
	{
		return widget > 0;
	}
}
