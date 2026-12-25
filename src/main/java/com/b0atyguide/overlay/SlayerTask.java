// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.Step;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.NPC;
import net.runelite.client.plugins.slayer.SlayerPluginService;

/** The monsters of the player's Slayer task, for steps that say to do it. */
@Singleton
public class SlayerTask
{
	private final SlayerPluginService slayer;

	@Inject
	SlayerTask(SlayerPluginService slayer)
	{
		this.slayer = slayer;
	}

	public List<NPC> targets(Step step)
	{
		final List<NPC> targets = step == null || !step.isSlayerTask() ? null : slayer.getTargets();
		return targets == null ? Collections.emptyList() : new ArrayList<>(targets);
	}

	/** "43 Hill Giants", or null when the step is not about a task or none is known. */
	public String left(Step step)
	{
		final String task = step == null || !step.isSlayerTask() ? null : slayer.getTask();
		return task == null || task.isEmpty() || slayer.getRemainingAmount() <= 0
			? null : slayer.getRemainingAmount() + " " + task;
	}
}
