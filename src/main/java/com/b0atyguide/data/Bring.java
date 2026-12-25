// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

/** Something to have along, or on, before a step can be done. */
public final class Bring extends ItemRef
{
	private boolean wear;

	/** Whether carrying it is not enough. */
	public boolean isWear() { return wear; }
}
