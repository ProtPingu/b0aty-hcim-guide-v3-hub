// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import net.runelite.api.coords.WorldPoint;
import com.b0atyguide.data.Completion;
import com.b0atyguide.data.Guide;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.Step;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Ticking steps the game itself says are finished. */
public final class AutoTick
{
	/** Arrival is data-driven; extra work can never be completed by proximity. */
	public static boolean arrived(Step step, WorldPoint at, int radius)
	{
		if (step == null || at == null || step.isQuestStep() || step.isAdvice()
			|| step.getCompletion() != null)
		{
			return false;
		}
		for (WorldPoint where : step.getArrivals())
		{
			if (at.getPlane() == where.getPlane() && at.distanceTo(where) <= radius) { return true; }
		}
		return false;
	}

	private AutoTick()
	{
	}

	/** Tick every step all of whose recorded conditions now hold. */
	public static int completions(Guide guide, Progress progress,
		IntUnaryOperator varp, ToIntFunction<String> level)
	{
		return completions(guide, progress, varp, level, (String) null);
	}

	public static int completions(Guide guide, Progress progress,
		IntUnaryOperator varp, ToIntFunction<String> level, String onlyKind)
	{
		return completions(guide, progress, varp, id -> 0, level, onlyKind);
	}

	public static int completions(Guide guide, Progress progress,
		IntUnaryOperator varp, IntUnaryOperator varbit, ToIntFunction<String> level, String onlyKind)
	{
		return completions(guide, progress, varp, varbit, level, onlyKind, step -> false);
	}

	/** @param heldBack asked last, of a step that is otherwise done; see {@link RewardWatch} */
	public static int completions(Guide guide, Progress progress, IntUnaryOperator varp,
		IntUnaryOperator varbit, ToIntFunction<String> level, String onlyKind, Predicate<Step> heldBack)
	{
		if (guide == null)
		{
			return 0;
		}

		int count = 0;
		for (Section section : guide.getSections())
		{
			for (Step step : section.getSteps())
			{
				if (progress.isComplete(step.getId()))
				{
					continue;
				}
				final Completion completion = step.getCompletion();
				if (completion == null || step.isAcquires() || step.isCompletionManual()
					|| (onlyKind != null && !completion.hasKind(onlyKind)))
				{
					continue;
				}
				if (completion.isSatisfiedBy(varp, varbit, level) && !heldBack.test(step))
				{
					progress.setComplete(step.getId(), true);
					count++;
				}
			}
		}
		return count;
	}
}
