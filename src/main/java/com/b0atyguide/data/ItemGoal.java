// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.List;

/** What the inventory looks like once a step is done, read by a person. */
public final class ItemGoal
{
	private List<ItemRef> have;
	private List<ItemRef> gone;
	private boolean deposit;
	private boolean empty;
	private boolean afterBank;

	/** Carried, each in the number asked for. */
	public List<ItemRef> getHave() { return have == null ? Collections.emptyList() : have; }

	/** Carried no longer, or no more than {@link ItemRef#getKeep()} of it: sold, dropped or banked. */
	public List<ItemRef> getGone() { return gone == null ? Collections.emptyList() : gone; }

	/** Whether banking the {@link #getGone()} items is the point, rather than something else. */
	public boolean isDeposit() { return deposit; }

	/** "Deposit all": the inventory emptied at a bank. */
	public boolean isEmpty() { return empty; }

	/** Judged only with the bank closed, when the player has finished taking things out. */
	public boolean isAfterBank() { return afterBank; }

	/** A goal that asks for nothing, or for an item nobody identified, would tick at once or never. */
	public boolean isValid()
	{
		if (getHave().isEmpty() && getGone().isEmpty() && !empty) { return false; }
		if (deposit && getGone().isEmpty()) { return false; }
		return getHave().stream().allMatch(ItemRef::isResolved)
			&& getGone().stream().allMatch(ItemRef::isResolved);
	}
}
