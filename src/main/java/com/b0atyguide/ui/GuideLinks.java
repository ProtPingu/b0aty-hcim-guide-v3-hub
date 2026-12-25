// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import net.runelite.client.util.LinkBrowser;
import okhttp3.HttpUrl;

/** Links out of the panel, and the rule for which ones are allowed. */
public final class GuideLinks
{
	private static final List<String> ALLOWED_HOSTS = Arrays.asList(
		"youtube.com", "www.youtube.com", "youtu.be",
		"oldschool.runescape.wiki");

	private GuideLinks()
	{
	}

	public static String youTubeUrl(String videoId)
	{
		return "https://www.youtube.com/watch?v=" + videoId;
	}

	/** Whether the panel is willing to open this address. */
	public static boolean isAllowed(String url)
	{
		final HttpUrl parsed = url == null ? null : HttpUrl.parse(url);
		if (parsed == null || !"https".equals(parsed.scheme()))
		{
			return false;
		}
		final String host = parsed.host().toLowerCase(Locale.ROOT);
		return ALLOWED_HOSTS.contains(host);
	}

	/** A clickable label. */
	public static JLabel link(String text, String url, String tooltip)
	{
		// LinkBrowser asks the player before opening a browser the first time.
		return isAllowed(url) ? action(text, tooltip == null ? url : tooltip, () -> LinkBrowser.browse(url)) : null;
	}

	/** Words to click that do something here, in the look of a link. */
	static JLabel action(String text, String tooltip, Runnable onClick)
	{
		final JLabel label = new JLabel(text);
		label.setForeground(Look.ICE);
		label.setCursor(new Cursor(Cursor.HAND_CURSOR));
		label.setToolTipText(tooltip);
		label.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		label.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				// LinkBrowser asks the player before opening a browser the first time, so this cannot surprise
				// anyone.
				onClick.run();
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				label.setForeground(Look.SNOW);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				label.setForeground(Look.ICE);
			}
		});
		return label;
	}
}
