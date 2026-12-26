// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The whole guide, as loaded from guide.json. */
public class Guide
{
	private int schemaVersion;
	private String sourcePage;
	private Integer sourceRevid;
	private String contentHash;
	private String generatedAt;
	private Map<String, String> migrations;
	private List<Episode> episodes;
	private String sourceRevisionAt;
	private List<Section> sections;
	private Map<String, QuestHelperSteps> questHelpers;
	private Map<String, QuestHelperSteps.Instruction> diaryTasks;
	private Map<String, QuestHelperSteps.Instruction> courses;
	private Map<String, String> imageHashes;
	private List<String> preamble;
	private List<List<Integer>> fairyRings;

	/** Every fairy ring there is to walk to: what it is, and where it stands. */
	public List<List<Integer>> getFairyRings()
	{
		return fairyRings == null ? Collections.emptyList() : fairyRings;
	}

	/** Told once, when the guide is read, so no step carries the whole list. */
	void shareRings()
	{
		getSections().forEach(section -> section.getSteps().forEach(step -> step.useRings(getFairyRings())));
	}

	public int getSchemaVersion()
	{
		return schemaVersion;
	}

	public String getSourcePage()
	{
		return sourcePage;
	}

	public Integer getSourceRevid()
	{
		return sourceRevid;
	}

	public String getContentHash()
	{
		return contentHash;
	}

	public String getGeneratedAt()
	{
		return generatedAt;
	}

	public Map<String, String> getMigrations()
	{
		return migrations == null ? Collections.emptyMap() : migrations;
	}

	public List<Episode> getEpisodes()
	{
		return episodes == null ? Collections.emptyList() : episodes;
	}

	/** Quest Helper's step lists, stored once and referenced by {@link Step#getQuestHelper()}. */
	public Map<String, QuestHelperSteps> getQuestHelpers()
	{
		return questHelpers == null ? Collections.emptyMap() : questHelpers;
	}

	/** Agility courses: the obstacle to click, by where the player stands. */
	public Map<String, QuestHelperSteps.Instruction> getCourses()
	{
		return courses == null ? Collections.emptyMap() : courses;
	}

	/** The sha256 a screenshot had when the guide was built, or null. */
	public String imageHashFor(String url)
	{
		return imageHashes == null ? null : imageHashes.get(url);
	}

	private transient Map<String, List<Step>> errands;

	/** The steps to do while this one's quest runs, in guide order; one of them can be in the next bank. */
	public List<Step> errandsDuring(Step step)
	{
		if (errands == null)
		{
			final Map<String, List<Step>> found = new java.util.HashMap<>();
			for (Section section : getSections())
			{
				for (Step task : section.getSteps())
				{
					if (task.getQuestSideTaskOf() == null) { continue; }
					found.computeIfAbsent(task.getQuestSideTaskOf(), id -> new java.util.ArrayList<>()).add(task);
				}
			}
			errands = found;
		}
		return step == null ? Collections.emptyList() : errands.getOrDefault(step.getId(), Collections.emptyList());
	}

	public QuestHelperSteps questHelperFor(Step step)
	{
		final String key = step == null ? null : step.getQuestHelper();
		return key == null ? null : getQuestHelpers().get(key);
	}

	/** What Quest Helper does for a diary task, keyed by the task's own bit. */
	public Map<String, QuestHelperSteps.Instruction> getDiaryTasks()
	{
		return diaryTasks == null ? Collections.emptyMap() : diaryTasks;
	}

	public QuestHelperSteps.Instruction diaryTaskFor(Step step)
	{
		final String key = step == null ? null : step.getDiaryTask();
		return key == null ? null : getDiaryTasks().get(key);
	}

	/** Diary errands below ground whose own task ends at the very thing the step names, and says how to get there. */
	void markDiaryRoutes()
	{
		for (Section section : getSections())
		{
			for (Step step : section.getSteps())
			{
				final QuestHelperSteps.Instruction task = step.isDiaryErrand() ? diaryTaskFor(step) : null;
				final Target target = step.getTarget();
				if (task == null || target == null || !target.getPoints().stream().allMatch(at -> at.size() == 3
					&& com.b0atyguide.path.WaysOut.underground(new net.runelite.api.coords.WorldPoint(at.get(0), at.get(1), at.get(2)))))
				{
					continue;
				}
				step.setDiaryRoute(!target.getPoints().isEmpty() && task.getWhenIn().stream()
					.anyMatch(one -> !java.util.Collections.disjoint(one.getIds(), target.getIds())));
			}
		}
	}

	/** The episode a section belongs to, or null. */
	public Episode episodeFor(Section section)
	{
		if (section == null)
		{
			return null;
		}
		for (Episode episode : getEpisodes())
		{
			if (episode.getSectionIds().contains(section.getId()))
			{
				return episode;
			}
		}
		return null;
	}

	/** When the wiki page was last edited, ISO-8601, or null. */
	public String getSourceRevisionAt()
	{
		return sourceRevisionAt;
	}

	public List<Section> getSections()
	{
		return sections == null ? Collections.emptyList() : sections;
	}

	/** Fold each continuation section into the bank it continues. */
	void foldContinuations()
	{
		if (sections == null)
		{
			return;
		}

		// Maps every section id -- including a folded one -- to the section it now lives in, so a bank split three
		// ways still lands in one place.
		final Map<String, Section> host = new HashMap<>();
		final List<Section> kept = new ArrayList<>(sections.size());
		for (Section section : sections)
		{
			final Section into = section.isContinuation()
				? host.get(section.getContinuationOf()) : null;
			if (into != null)
			{
				into.absorb(section);
				host.put(section.getId(), into);
				continue;
			}
			host.put(section.getId(), section);
			kept.add(section);
		}
		sections = kept;
	}

	public List<String> getPreamble()
	{
		return preamble == null ? Collections.emptyList() : preamble;
	}

	public int getStepCount()
	{
		int total = 0;
		for (Section section : getSections())
		{
			total += section.getSteps().size();
		}
		return total;
	}

}
