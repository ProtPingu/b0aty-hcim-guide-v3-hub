// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.Guide;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.Step;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The lines of the guide that say something and ask for nothing. */
public final class Tips
{
	private Tips() { }

	/** What the tips next to a step say, in the guide's order. */
	public static List<String> about(Guide guide, Step current)
	{
		if (guide == null || current == null || current.isTip()) { return Collections.emptyList(); }
		final List<Step> steps = new ArrayList<>();
		for (Section section : guide.getSections()) { steps.addAll(section.getSteps()); }
		final int at = steps.indexOf(current);
		final List<String> said = new ArrayList<>();
		if (at < 0) { return said; }
		int first = at;
		while (first > 0 && steps.get(first - 1).isTip()) { first--; }
		for (int i = first; i < at; i++)
		{
			if (steps.get(i).isTipBelow()) { said.add(steps.get(i).getText()); }
		}
		for (int i = at + 1; i < steps.size() && steps.get(i).isTip(); i++)
		{
			if (steps.get(i).isTipAbove()) { said.add(steps.get(i).getText()); }
		}
		return said;
	}

	/** Tick every tip the guide has come to; says whether there was any. */
	public static boolean tick(Progress progress, Guide guide)
	{
		boolean any = false;
		Step step = progress.firstIncompleteStep(guide);
		while (step != null && step.isTip())
		{
			progress.setComplete(step.getId(), true);
			any = true;
			step = progress.firstIncompleteStep(guide);
		}
		return any;
	}
}
