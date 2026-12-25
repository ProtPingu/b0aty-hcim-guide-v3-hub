// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.path;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/** Scene-scoped object transforms. */
public final class TransformState
{
	private final Map<Integer, Integer> definitions = new HashMap<>();
	private boolean pending;

	public void record(int rawId, int resolvedId)
	{
		definitions.put(rawId, resolvedId);
	}

	public void invalidate()
	{
		pending = true;
	}

	public boolean changed(IntUnaryOperator resolve)
	{
		if (!pending)
		{
			return false;
		}
		pending = false;
		for (Map.Entry<Integer, Integer> entry : definitions.entrySet())
		{
			if (resolve.applyAsInt(entry.getKey()) != entry.getValue())
			{
				return true;
			}
		}
		return false;
	}

	public void clear()
	{
		definitions.clear();
		pending = false;
	}
}
