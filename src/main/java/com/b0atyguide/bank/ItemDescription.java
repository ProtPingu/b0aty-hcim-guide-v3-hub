// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import net.runelite.client.util.Text;

/** An instruction as a tooltip: RuneLite draws one line per {@code </br>} and never wraps. */
final class ItemDescription
{
	private static final int LINE = 48;
	private static final int MAX_LINES = 6;

	private ItemDescription()
	{
	}

	static String wrap(String text)
	{
		final StringBuilder out = new StringBuilder();
		int width = 0;
		int lines = 1;
		for (String word : text.trim().split("\\s+"))
		{
			if (width > 0 && width + 1 + word.length() > LINE)
			{
				if (lines == MAX_LINES)
				{
					return out.append("...").toString();
				}
				out.append("</br>");
				lines++;
				width = 0;
			}
			else if (width > 0)
			{
				out.append(' ');
				width++;
			}
			// The guide writes "->" and "<-", which the tooltip would read as a tag.
			out.append(Text.escapeJagex(word));
			width += word.length();
		}
		return out.toString();
	}
}
