// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** The scenery to use to reach a target on another floor. */
public class Approach
{
	private List<Integer> ids;
	private List<Integer> point;
	private String constant;
	private String source;

	public List<Integer> getIds()
	{
		return ids == null ? Collections.emptyList() : ids;
	}

	public List<Integer> getPoint()
	{
		return point == null ? Collections.emptyList() : point;
	}

	/** The RuneLite ObjectID constant name, for logs and for diffing the data. */
	public String getConstant()
	{
		return constant;
	}

	public String getSource()
	{
		return source;
	}
}
