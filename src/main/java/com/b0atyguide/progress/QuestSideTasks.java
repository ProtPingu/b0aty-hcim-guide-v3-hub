// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Step;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Pending guide errands alongside a quest, without changing its active instruction. */
public final class QuestSideTasks
{
	private QuestSideTasks() { }

	public static List<Step> visible(Step current, List<Step> section, int questValue,
		Predicate<String> completed)
	{
		if (current == null || !current.isQuestStep()) { return Collections.emptyList(); }
		List<Step> result = new ArrayList<>();
		for (Step task : section)
		{
			if (current.getId().equals(task.getQuestSideTaskOf()) && !completed.test(task.getId())
				&& (task.getQuestSideTaskFrom() == null || questValue >= task.getQuestSideTaskFrom()))
			{
				result.add(task);
			}
		}
		return result;
	}

	/** Whether an errand's items are to be marked, and the errand ticked, while the quest runs. */
	public static boolean isWatched(Step task)
	{
		return task.getQuestSideTaskUses() != null && task.getItemGoal() != null
			&& !task.getItemGoal().getHave().isEmpty();
	}

	/** Whether what is carried covers the errand on top of what the quest has yet to use. */
	public static boolean isDone(Step task, int questValue, Map<Integer, Integer> held)
	{
		if (!isWatched(task)) { return false; }
		final int used = task.getQuestSideTaskUses().before(questValue);
		for (ItemRef item : task.getItemGoal().getHave())
		{
			if (HeldItems.heldCount(item, held) < item.getCount() + used) { return false; }
		}
		return true;
	}
}
