// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.Guide;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import javax.inject.Singleton;

/** Ticks a step when the quest it names moves forward while that step is current. */
@Singleton
public class QuestProgress
{
	private String watchedStepId;
	private int baseline;

	private int basePanel = Integer.MIN_VALUE;
	private boolean watching;

	/** Whether a step's completion can be read from quest progress at all. */
	public static boolean isEligible(Guide guide, Step step)
	{
		return step != null
			&& step.isQuestStep()
			&& guide != null
			&& guide.questHelperFor(step) != null;
	}

	public static boolean canCompleteFromQuestState(Step step)
	{
		// The finished-quest sweep visits the WHOLE guide, unlike milestone evaluation.
		return step != null && step.getQuestFinish().isEmpty()
			&& step.isQuestStep() && !step.isQuestStopUnresolved()
			&& step.getQuestStopItems().isEmpty() && step.getQuestStopValue() == null
			&& step.getQuestStopCondition() == null;
	}

	/** Whether the game's own quest list ends this step, with nothing else to check. */
	public static boolean finishedByQuests(Step step, Predicate<String> questFinished)
	{
		return step != null && !step.getQuestFinish().isEmpty() && !step.isQuestFinishManual()
			&& step.getItemGoal() == null && step.getQuestFinish().stream().allMatch(questFinished);
	}

	/** Forget the baseline. */
	public void clear()
	{
		watchedStepId = null;
		watching = false;
		baseline = 0;
	}

	/** Note where the quest stands, so later movement can be recognised. */
	public void watch(Guide guide, Step current, IntUnaryOperator varbit, IntUnaryOperator varp)
	{
		watch(guide, current, varbit, varp, null);
	}

	/** The same, told where Quest Helper stands as the step opens. */
	public void watch(Guide guide, Step current, IntUnaryOperator varbit,
		IntUnaryOperator varp, Integer panelNow)
	{
		if (!isEligible(guide, current))
		{
			clear();
			return;
		}
		if (watching && current.getId().equals(watchedStepId))
		{
			return;
		}
		watchedStepId = current.getId();
		baseline = read(guide, current, varbit, varp);
		basePanel = panelNow == null ? Integer.MIN_VALUE : panelNow;
		watching = true;
	}

	/** Whether the quest has got as far as this step was meant to take it. */
	public boolean hasAdvanced(Guide guide, Step current, IntUnaryOperator varbit,
		IntUnaryOperator varp)
	{
		return hasAdvanced(guide, current, varbit, varp, null);
	}

	/** The same, told where Quest Helper currently is in its own list of steps. */
	public boolean hasAdvanced(Guide guide, Step current, IntUnaryOperator varbit,
		IntUnaryOperator varp, Integer panelNow)
	{
		return hasAdvanced(guide, current, varbit, varp, panelNow, Collections.emptyMap());
	}

	/** Item milestones can occur without any quest var or sidebar movement. */
	public boolean hasAdvanced(Guide guide, Step current, IntUnaryOperator varbit,
		IntUnaryOperator varp, Integer panelNow, Map<Integer, Integer> carried)
	{
		if (!watching || current == null || !current.getId().equals(watchedStepId)
			|| !isEligible(guide, current))
		{
			return false;
		}
		if (current.isQuestStopUnresolved() || !current.getQuestFinish().isEmpty())
		{
			// A step that finishes a quest waits for the game to say so.
			return false;
		}
		if (!current.getQuestStopItems().isEmpty() || current.getQuestStopValue() != null
			|| current.getQuestStopCondition() != null)
		{
			// Owning the specified items is direct evidence.
			return explicitGoalSatisfied(guide, current, varbit, varp, carried);
		}

		final int now = read(guide, current, varbit, varp);
		if (current.isQuestStartOnly() && current.getQuestDoneAt() != null)
		{
			// Unlike an inferred later-visit boundary, starting is a precise objective.
			return now >= current.getQuestDoneAt();
		}

		// Where the guide hands the quest back to itself: run it to a stated point, go and do something else, come
		// back and finish it.
		final Integer handOver = current.getQuestDoneAtPanel();
		if (handOver != null)
		{
			// A missing/unproven panel is not permission to substitute the coarse var boundary.
			if (panelNow == null) { return false; }
			// Better information than the progress value, so it settles the question by itself: not yet there
			// means not yet done, and the value rules below are not consulted.
			return basePanel < handOver && panelNow >= handOver;
		}

		final Integer doneAt = current.getQuestDoneAt();
		if (doneAt != null)
		{
			// A boundary the quest had already passed when the step opened says nothing about this step, and
			// treating it as met ticks the step the instant it appears.
			return baseline < doneAt && now >= doneAt;
		}
		if (current.isQuestCompletes())
		{
			final QuestHelperSteps helper = guide.questHelperFor(current);
			return now > 0 && helper != null && helper.at(now) == null;
		}
		return now > baseline;
	}

	/** Direct evidence of the stated objective. */
	public static boolean explicitGoalSatisfied(Guide guide, Step step,
		IntUnaryOperator varbit, IntUnaryOperator varp, Map<Integer, Integer> carried)
	{
		if (step == null || step.isQuestStopUnresolved())
		{
			return false;
		}
		if (step.getQuestStopCondition() != null)
		{
			return step.getQuestStopCondition().milestoneSatisfied(new QuestHelperSteps.Vars()
			{
				public int varbit(int id) { return varbit.applyAsInt(id); }
				public int varplayer(int id) { return varp.applyAsInt(id); }
			});
		}
		return step.getQuestStopValue() != null
			? read(guide, step, varbit, varp) >= step.getQuestStopValue()
			: stopItemsSatisfied(step, carried);
	}

	/** Current inventory/equipment only; banked items do not mean 'received now'. */
	public static Map<Integer, Integer> guidanceInventory(Step step, Map<Integer, Integer> carried)
	{
		// QH may only require one ingredient; the guide may explicitly collect three before leaving.
		Map<Integer, Integer> adjusted = null;
		for (QuestHelperSteps.Need need : step.getQuestStopItems())
		{
			long count = 0;
			for (int id : need.getIds()) { count += Math.max(0, carried.getOrDefault(id, 0)); }
			if (count > 0 && count < need.getCount())
			{
				if (adjusted == null) { adjusted = new HashMap<>(carried); }
				for (int id : need.getIds()) { adjusted.remove(id); }
			}
		}
		return adjusted == null ? carried : adjusted;
	}

	/** Current inventory/equipment only; banked items do not mean 'received now'. */
	public static boolean stopItemsSatisfied(Step step, Map<Integer, Integer> carried)
	{
		if (step == null || step.getQuestStopItems().isEmpty() || carried == null)
		{
			return false;
		}
		for (QuestHelperSteps.Need need : step.getQuestStopItems())
		{
			long count = 0;
			for (Integer id : need.getIds())
			{
				count += Math.max(0, carried.getOrDefault(id, 0));
			}
			if (count < need.getCount())
			{
				return false;
			}
		}
		return true;
	}

	/** Whether the quest a step is inside is still to be followed; always, where nothing says how long. */
	public static boolean questLeads(Guide guide, Step step, IntUnaryOperator varbit,
		IntUnaryOperator varp, Map<Integer, Integer> carried)
	{
		return step.getQuestLead() == null || step.getQuestLead().leads(
			read(guide.getQuestHelpers().get(step.getQuestContext()), varbit, varp), carried);
	}

	private static int read(Guide guide, Step step, IntUnaryOperator varbit,
		IntUnaryOperator varp)
	{
		return read(guide.questHelperFor(step), varbit, varp);
	}

	private static int read(QuestHelperSteps helper, IntUnaryOperator varbit, IntUnaryOperator varp)
	{
		final QuestHelperSteps.Var var = helper == null ? null : helper.getVar();
		if (var == null)
		{
			return 0;
		}
		return var.isVarbit() ? varbit.applyAsInt(var.getId()) : varp.applyAsInt(var.getId());
	}
}
