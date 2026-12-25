// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Target;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** What to say to the person a step sends the player to, as the quests under way have it. */
final class PersonAnswers
{
	private static final int MAX_NESTING = 8;

	private PersonAnswers()
	{
	}

	/** Whose answers count: the one being talked to, if the step names them. */
	static Set<Integer> who(Step step, Set<Integer> talkingTo)
	{
		final Target target = step == null || step.isQuestStep() ? null : step.getTarget();
		if (target == null || !Target.KIND_NPC.equals(target.getKind()))
		{
			return Collections.emptySet();
		}
		final Set<Integer> named = new HashSet<>(target.getIds());
		if (target.getNames().size() < 2)
		{
			return named;
		}
		named.retainAll(talkingTo);
		return named;
	}

	/** Every option the quests under way have for this person at the stage they are at. */
	static Set<String> of(Set<Integer> who, Collection<QuestHelperSteps> quests,
		ToIntFunction<QuestHelperSteps.Var> progress)
	{
		final Set<String> said = new LinkedHashSet<>();
		if (who.isEmpty())
		{
			return said;
		}
		for (QuestHelperSteps quest : quests)
		{
			final int value = quest.getVar() == null ? 0 : progress.applyAsInt(quest.getVar());
			// Nothing at 0: the guide says so itself where it wants a quest started.
			if (value > 0)
			{
				collect(quest.at(value), who, said, 0);
			}
		}
		return said;
	}

	private static void collect(QuestHelperSteps.Instruction instruction, Set<Integer> who, Set<String> said,
		int depth)
	{
		if (instruction == null || depth > MAX_NESTING)
		{
			return;
		}
		if (instruction.isNpc() && !Collections.disjoint(instruction.getIds(), who))
		{
			said.addAll(instruction.getDialogue());
		}
		for (QuestHelperSteps.Instruction branch : instruction.getWhenIn())
		{
			collect(branch, who, said, depth + 1);
		}
	}

	/** The one option on screen that is among them, or null if it is none or more than one. */
	static String only(List<String> visible, Set<String> said)
	{
		String found = null;
		for (String shown : visible)
		{
			if (said.stream().noneMatch(wanted -> DialogueHighlighter.sameWords(shown, wanted)))
			{
				continue;
			}
			if (found != null && !DialogueHighlighter.sameWords(found, shown))
			{
				return null;
			}
			found = shown;
		}
		return found;
	}
}
