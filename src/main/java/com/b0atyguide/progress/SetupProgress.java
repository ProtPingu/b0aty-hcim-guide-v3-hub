// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.SetupPart;
import com.b0atyguide.data.Step;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntUnaryOperator;
import javax.inject.Singleton;

/** Which parts of a setup step are done: the bank slot, the toggle, the PIN. */
@Singleton
public final class SetupProgress
{
	/** The bank as the main tab shows it: plain item ids, slot by slot. */
	public static final class Bank
	{
		private final List<Integer> slots;
		private final Set<Integer> elsewhere;

		/** @param elsewhere items in the other tabs */
		public Bank(List<Integer> slots, Set<Integer> elsewhere)
		{
			this.slots = slots;
			this.elsewhere = elsewhere;
		}

		int slotOf(ItemRef item)
		{
			for (int i = 0; i < slots.size(); i++)
			{
				if (item.getIds().contains(slots.get(i))) { return i; }
			}
			return -1;
		}

		boolean hasElsewhere(ItemRef item)
		{
			return item.getIds().stream().anyMatch(elsewhere::contains);
		}
	}

	/** One item to drag and the main tab's slot to drop it on. */
	public static final class Move
	{
		private final ItemRef item;
		private final int slot;

		Move(ItemRef item, int slot)
		{
			this.item = item;
			this.slot = slot;
		}

		public ItemRef getItem() { return item; }

		public int getSlot() { return slot; }
	}

	private final Set<String> done = new TreeSet<>();
	private boolean dirty;

	public void load(Collection<String> remembered)
	{
		done.clear();
		if (remembered != null) { done.addAll(remembered); }
		dirty = false;
	}

	/** What to remember, or null when nothing changed since the last call. */
	public List<String> takeChanges()
	{
		if (!dirty) { return null; }
		dirty = false;
		return new ArrayList<>(done);
	}

	public boolean isDone(Step step, int part)
	{
		return done.contains(key(step, part));
	}

	/** @param bank null while it has not been opened since login */
	public SetupPart observe(Step step, IntUnaryOperator varbits, Bank bank, Set<Integer> carried, boolean pinSet)
	{
		SetupPart next = null;
		final List<SetupPart> parts = step.getSetup();
		for (int i = 0; i < parts.size(); i++)
		{
			final SetupPart part = parts.get(i);
			if (part.getVarbit() > 0)
			{
				mark(step, i, varbits.applyAsInt(part.getVarbit()) == part.getValue());
			}
			else if (part.isPin())
			{
				if (pinSet) { mark(step, i, true); }
			}
			else if (part.getNpc() == null && bank != null)
			{
				mark(step, i, nextMove(part, bank) == null && !putAway(part, bank, carried));
			}
			if (next == null && !isDone(step, i)) { next = part; }
		}
		return next;
	}

	/** Somebody spoke, in the game's "Speaker|words". */
	public void heard(Step step, String line)
	{
		final List<SetupPart> parts = step.getSetup();
		// A long line is broken over several rows, anywhere.
		final String words = line.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ");
		for (int i = 0; i < parts.size(); i++)
		{
			if (parts.get(i).getSaid().stream().anyMatch(words::contains)) { mark(step, i, true); }
		}
	}

	/** The next item out of place, or null when the bank is in order. */
	public static Move nextMove(SetupPart part, Bank bank)
	{
		int slot = 0;
		for (ItemRef item : part.getOrder())
		{
			// An item the player does not own has no slot to be in.
			final int at = bank.slotOf(item);
			if (at < 0 && !bank.hasElsewhere(item)) { continue; }
			if (at != slot) { return new Move(item, slot); }
			slot++;
		}
		for (ItemRef item : part.getRow())
		{
			final int at = bank.slotOf(item);
			if (at < 0 && !bank.hasElsewhere(item) || at >= 0 && at < part.getWithin()) { continue; }
			// The nearest slot not already holding one of the row, leaving the first alone: that is where the
			// coins go.
			for (int free = 1; free < part.getWithin(); free++)
			{
				final int candidate = free;
				if (part.getRow().stream().noneMatch(other -> bank.slotOf(other) == candidate))
				{
					return new Move(item, free);
				}
			}
		}
		return null;
	}

	private static boolean putAway(SetupPart part, Bank bank, Set<Integer> carried)
	{
		final List<ItemRef> items = new ArrayList<>(part.getOrder());
		items.addAll(part.getRow());
		return items.stream().anyMatch(item -> bank.slotOf(item) < 0 && !bank.hasElsewhere(item)
			&& item.getIds().stream().anyMatch(carried::contains));
	}

	private void mark(Step step, int part, boolean isDone)
	{
		dirty |= isDone ? done.add(key(step, part)) : done.remove(key(step, part));
	}

	private static String key(Step step, int part)
	{
		return step.getId() + ":" + part;
	}
}
