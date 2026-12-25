// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** Reads guide.json and refuses anything it cannot render. */
public class GuideLoader
{
	public static final int SUPPORTED_SCHEMA_VERSION = 1;
	// Package-qualified, not "/guide.json".
	private static final String BUNDLED_PATH = "/com/b0atyguide/guide.json";

	private final Gson gson;

	public GuideLoader(Gson gson)
	{
		this.gson = gson;
	}

	/** Thrown when guide.json is absent, unparseable, or structurally unusable. */
	public static class GuideLoadException extends Exception
	{
		public GuideLoadException(String message)
		{
			super(message);
		}

		public GuideLoadException(String message, Throwable cause)
		{
			super(message, cause);
		}
	}

	public Guide loadBundled() throws GuideLoadException
	{
		// getResourceAsStream, not a file URL: once deployed to the plugin hub this resource lives inside a jar.
		try (InputStream stream = GuideLoader.class.getResourceAsStream(BUNDLED_PATH))
		{
			if (stream == null)
			{
				throw new GuideLoadException("guide.json is missing from the plugin resources");
			}
			return load(stream);
		}
		catch (IOException e)
		{
			throw new GuideLoadException("could not read the bundled guide.json", e);
		}
	}

	public Guide load(InputStream stream) throws GuideLoadException
	{
		final Guide guide;
		try
		{
			guide = gson.fromJson(
				new InputStreamReader(stream, StandardCharsets.UTF_8), Guide.class);
		}
		catch (JsonSyntaxException e)
		{
			throw new GuideLoadException("guide.json is not valid JSON", e);
		}

		if (guide == null)
		{
			throw new GuideLoadException("guide.json was empty");
		}
		// Before validate, so its duplicate-id check sees the sections the renderer will actually be handed.
		guide.foldContinuations();
		validate(guide);
		guide.shareRings();
		guide.markDiaryRoutes();
		return guide;
	}

	private void validate(Guide guide) throws GuideLoadException
	{
		if (guide.getSchemaVersion() != SUPPORTED_SCHEMA_VERSION)
		{
			throw new GuideLoadException(
				"guide.json is schema version " + guide.getSchemaVersion()
					+ " but this plugin understands version " + SUPPORTED_SCHEMA_VERSION
					+ ". Update the plugin.");
		}

		if (guide.getSections().isEmpty())
		{
			throw new GuideLoadException("guide.json contains no sections");
		}

		final Set<String> stepIds = new HashSet<>();
		for (Section section : guide.getSections())
		{
			if (section.getId() == null || section.getSlug() == null)
			{
				throw new GuideLoadException("a section is missing its id or slug");
			}
			for (Step step : section.getSteps())
			{
				if (step.getId() == null)
				{
					throw new GuideLoadException(
						"a step in " + section.getSlug() + " is missing its id");
				}
				if (!stepIds.add(step.getId()))
				{
					// Progress is keyed by step id, so a collision would tick two unrelated steps together.
					throw new GuideLoadException("duplicate step id " + step.getId());
				}
				if (step.getInventoryAction() != null && !step.getInventoryAction().isValid())
				{
					throw new GuideLoadException("invalid inventory action on " + step.getId());
				}
				if (step.getCompletion() != null && !step.getCompletion().isValid())
				{
					throw new GuideLoadException("invalid completion on " + step.getId());
				}
				if (step.getItemGoal() != null && !step.getItemGoal().isValid())
				{
					throw new GuideLoadException("invalid item goal on " + step.getId());
				}
				if (step.getDoneWhen() != null && !step.getDoneWhen().isValid())
				{
					throw new GuideLoadException("invalid finish on " + step.getId());
				}
				if (step.getBankPlan() != null && !step.getBankPlan().isValid())
				{
					throw new GuideLoadException("invalid bank plan on " + step.getId());
				}
				if (!step.getBring().stream().allMatch(ItemRef::isResolved)
					|| !step.getPutOn().stream().allMatch(ItemRef::isResolved))
				{
					throw new GuideLoadException("invalid item to bring on " + step.getId());
				}
				if (!step.getSetup().stream().allMatch(SetupPart::isValid))
				{
					throw new GuideLoadException("invalid setup on " + step.getId());
				}
				validateMilestone(guide, step);
				validateLead(guide, step);
			}
		}
	}

	private static void validateLead(Guide guide, Step step) throws GuideLoadException
	{
		final Step.QuestLead lead = step.getQuestLead();
		if (lead == null) { return; }
		final QuestHelperSteps quest = step.getQuestContext() == null
			? null : guide.getQuestHelpers().get(step.getQuestContext());
		if (step.isQuestStep() || quest == null || !lead.isBounded()
			|| (lead.getUntil() != null && lead.getUntil() > quest.getLastValue()))
		{
			throw new GuideLoadException("invalid quest lead on " + step.getId());
		}
	}

	private static void validateMilestone(Guide guide, Step step) throws GuideLoadException
	{
		final boolean items = !step.getQuestStopItems().isEmpty();
		final boolean value = step.getQuestStopValue() != null;
		final boolean condition = step.getQuestStopCondition() != null;
		if (!items && !value && !condition && !step.isQuestStopUnresolved() && !step.isQuestStartOnly()
			&& !step.isQuestFollow())
		{
			return;
		}
		if (!step.isQuestStep() || guide.questHelperFor(step) == null
			|| (step.isQuestStartOnly() && (step.getQuestDoneAt() == null
				|| step.getQuestDoneAt() <= 0 || step.getQuestDoneAtPanel() != null))
			|| ((items || value || condition || step.isQuestStopUnresolved()) && (step.isQuestStartOnly()
				|| step.getQuestDoneAt() != null || step.getQuestDoneAtPanel() != null
				|| step.isQuestCompletes()))
			|| (items && step.isQuestStopUnresolved())
			|| (value && (step.getQuestStopValue() <= 0
				|| step.getQuestStopValue() > guide.questHelperFor(step).getLastValue()
				|| items || step.isQuestStopUnresolved()))
			|| (condition && (value || items || step.isQuestStopUnresolved()
				|| !step.getQuestStopCondition().isMilestoneCondition())))
		{
			throw new GuideLoadException("conflicting quest milestone on " + step.getId());
		}
		final Set<Integer> used = new HashSet<>();
		for (QuestHelperSteps.Need need : step.getQuestStopItems())
		{
			if (need == null || need.getIds().isEmpty())
			{
				throw new GuideLoadException("unresolved quest item on " + step.getId());
			}
			for (Integer id : need.getIds())
			{
				// A repeated ID would count one carried item twice towards a goal.
				if (id == null || id < 0 || !used.add(id))
				{
					throw new GuideLoadException("invalid quest item IDs on " + step.getId());
				}
			}
		}
	}
}
