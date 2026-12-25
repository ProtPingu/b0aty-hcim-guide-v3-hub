// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** How a step says to get somewhere: "Ardy Cloak -&gt; CKS". */
public class Teleport
{
	private String via;
	private List<Integer> ids;
	private String collection;

	/** The method as the guide writes it, e.g. "Ardy Cloak". */
	public String getVia()
	{
		return via == null ? "" : via;
	}

	/** Every item that would do, best tier first, or empty when it is not an item. */
	public List<Integer> getIds()
	{
		return ids == null ? Collections.emptyList() : ids;
	}

	/** The item collection this came from, for logs and for diffing the data. */
	public String getCollection()
	{
		return collection;
	}

	public boolean isItem()
	{
		return !getIds().isEmpty();
	}
}
