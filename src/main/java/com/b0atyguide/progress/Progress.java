// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.Guide;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.Step;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Which steps a player has ticked off. */
public class Progress
{
	private final Set<String> completed;

	private final Set<String> manual;

	public Progress()
	{
		this(Collections.emptySet(), Collections.emptySet());
	}

	public Progress(Set<String> completed, Set<String> manual)
	{
		this.completed = new LinkedHashSet<>(completed);
		// A manual id that is not completed is meaningless, and could only come from hand-edited config.
		this.manual = new LinkedHashSet<>(manual);
		this.manual.retainAll(this.completed);
	}

	public synchronized boolean isManual(String stepId)
	{
		return manual.contains(stepId);
	}

	public synchronized Set<String> manualIds()
	{
		return Collections.unmodifiableSet(new LinkedHashSet<>(manual));
	}

	/** Tick or untick every step in a section. */
	public synchronized boolean setSectionComplete(Section section, boolean complete)
	{
		boolean changed = false;
		for (Step step : section.getSteps())
		{
			final String id = step.getId();
			if (complete)
			{
				changed |= completed.add(id);
			}
			else if (!manual.contains(id))
			{
				changed |= completed.remove(id);
			}
		}
		return changed;
	}

	/** How many steps in this section would survive un-completing the bank. */
	public synchronized int manualIn(Section section)
	{
		int count = 0;
		for (Step step : section.getSteps())
		{
			if (manual.contains(step.getId()))
			{
				count++;
			}
		}
		return count;
	}

	public synchronized boolean isComplete(String stepId)
	{
		return completed.contains(stepId);
	}

	/** Ticking a single step records it as manual; unticking forgets that. */
	public synchronized void setComplete(String stepId, boolean complete)
	{
		if (complete)
		{
			completed.add(stepId);
			manual.add(stepId);
		}
		else
		{
			completed.remove(stepId);
			manual.remove(stepId);
		}
	}

	/**
	 * Tick these without counting them as the player's own, as a whole bank is.
	 *
	 * @return the ones that were not ticked yet, for taking it back
	 */
	public synchronized Set<String> completeAll(Collection<String> stepIds)
	{
		final Set<String> added = new LinkedHashSet<>(stepIds);
		added.removeAll(completed);
		completed.addAll(added);
		return added;
	}

	/** Take back what {@link #completeAll} did, but for what the player has ticked since. */
	public synchronized void takeBack(Collection<String> stepIds)
	{
		for (String id : stepIds)
		{
			if (!manual.contains(id)) { completed.remove(id); }
		}
	}

	public synchronized Set<String> completedIds()
	{
		return Collections.unmodifiableSet(new LinkedHashSet<>(completed));
	}

	public synchronized int count()
	{
		return completed.size();
	}

	public synchronized void clear()
	{
		completed.clear();
		manual.clear();
	}

	/** Rewrite saved ids through the guide's migration map. */
	public synchronized int applyMigrations(Map<String, String> migrations)
	{
		if (migrations.isEmpty() || completed.isEmpty())
		{
			return 0;
		}

		final Set<String> migrated = new LinkedHashSet<>();
		int changed = 0;

		for (String id : completed)
		{
			final String current = follow(migrations, id);
			if (!current.equals(id))
			{
				changed++;
			}
			migrated.add(current);
		}

		final Set<String> migratedManual = new LinkedHashSet<>();
		for (String id : manual)
		{
			migratedManual.add(follow(migrations, id));
		}

		completed.clear();
		completed.addAll(migrated);
		manual.clear();
		manual.addAll(migratedManual);
		manual.retainAll(completed);
		return changed;
	}

	private static String follow(Map<String, String> migrations, String id)
	{
		String current = id;
		final Set<String> visited = new LinkedHashSet<>();
		visited.add(current);
		String next = migrations.get(current);
		while (next != null && visited.add(next))
		{
			current = next;
			next = migrations.get(current);
		}
		return current;
	}

	/** Drop ticks for steps the guide no longer contains. */
	public synchronized int prune(Guide guide)
	{
		final Set<String> known = new LinkedHashSet<>();
		for (Section section : guide.getSections())
		{
			for (Step step : section.getSteps())
			{
				known.add(step.getId());
			}
		}
		final int before = completed.size();
		completed.retainAll(known);
		manual.retainAll(known);
		return before - completed.size();
	}

	public synchronized int completedIn(Section section)
	{
		int done = 0;
		for (Step step : section.getSteps())
		{
			if (completed.contains(step.getId()))
			{
				done++;
			}
		}
		return done;
	}

	public synchronized boolean isSectionComplete(Section section)
	{
		return !section.getSteps().isEmpty()
			&& completedIn(section) == section.getSteps().size();
	}

	/** The first step the player has not ticked, or null when the guide is done. */
	public synchronized Step firstIncompleteStep(Guide guide)
	{
		for (Section section : guide.getSections())
		{
			for (Step step : section.getSteps())
			{
				if (!completed.contains(step.getId()))
				{
					return step;
				}
			}
		}
		return null;
	}

	public Section sectionOf(Guide guide, Step target)
	{
		if (target == null)
		{
			return null;
		}
		for (Section section : guide.getSections())
		{
			for (Step step : section.getSteps())
			{
				if (step.getId().equals(target.getId()))
				{
					return section;
				}
			}
		}
		return null;
	}
}
