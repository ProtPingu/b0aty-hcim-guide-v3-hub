// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.progress;

import com.b0atyguide.data.Guide;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import java.util.Collections;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;

/** The obstacle to click next on an agility step. */
@Singleton
public final class CourseProgress
{
	private QuestHelperSteps.Instruction course;
	private QuestHelperSteps.Instruction last;

	/** Null when the step is not laps of a course. */
	public QuestHelperSteps.Instruction next(Guide guide, Step step, WorldPoint at)
	{
		final QuestHelperSteps.Instruction now = guide == null || step == null || step.getCourse() == null
			? null : guide.getCourses().get(step.getCourse());
		if (now == null)
		{
			course = null;
			last = null;
			return null;
		}
		if (now != course) { last = now; }
		course = now;
		final QuestHelperSteps.Instruction part = now.now(at, Collections.emptyMap(), null);
		if (part != now || at == null || at.getPlane() == 0) { last = part; }
		return last;
	}
}
