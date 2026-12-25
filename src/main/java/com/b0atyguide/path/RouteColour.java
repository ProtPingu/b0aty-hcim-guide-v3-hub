// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import java.awt.Color;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import javax.inject.Singleton;
import net.runelite.client.events.PluginMessage;

/** Has Shortest Path draw its line in the guide's highlight colour. */
@Singleton
public final class RouteColour
{
	private static final String NAMESPACE = "shortestpath";
	private static final String CONFIG = "config";
	private static final String PATH = "colourPath";
	private static final String CALCULATING = "colourPathCalculating";
	private static final String CLICK = "colourBankPickupHighlight";
	private static final int AGAIN_TICKS = 5;

	private Map<Object, Object> others = Collections.emptyMap();
	private PluginMessage sent;
	private int wait;
	private boolean active;

	/** Every message on the bus, this one's own included. */
	public void onMessage(PluginMessage message)
	{
		if (message == sent || !NAMESPACE.equals(message.getNamespace())) { return; }
		if ("clear".equals(message.getName()))
		{
			others = Collections.emptyMap();
			wait = 0;
		}
		else if ("path".equals(message.getName()) && message.getData() != null
			&& message.getData().get(CONFIG) instanceof Map)
		{
			others = new HashMap<>((Map<?, ?>) message.getData().get(CONFIG));
			wait = 0;
		}
	}

	/** Once a tick. */
	public PluginMessage tick(Color colour, Map<String, Color> own)
	{
		if (colour == null) { return restore(own); }
		if (active && --wait > 0) { return null; }
		active = true;
		wait = AGAIN_TICKS;
		final Map<Object, Object> settings = new HashMap<>(others);
		settings.putIfAbsent(PATH, colour);
		// It turns this one for a moment each time it works a route out.
		settings.putIfAbsent(CALCULATING, colour);
		settings.putIfAbsent(CLICK, colour);
		return message(settings);
	}

	/** Its own colours again, or null when they were never changed. */
	public PluginMessage restore(Map<String, Color> own)
	{
		if (!active) { return null; }
		active = false;
		wait = 0;
		final Map<Object, Object> settings = new HashMap<>(own);
		settings.putAll(others);
		return settings.isEmpty() ? null : message(settings);
	}

	/** Send at once, for a colour just picked. */
	public void changed() { wait = 0; }

	private PluginMessage message(Map<Object, Object> settings)
	{
		final Map<String, Object> data = new HashMap<>();
		// No route is asked for, which it reads as leaving the one there is.
		data.put("start", null);
		data.put("target", null);
		data.put(CONFIG, settings);
		sent = new PluginMessage(NAMESPACE, "path", data);
		return sent;
	}
}
