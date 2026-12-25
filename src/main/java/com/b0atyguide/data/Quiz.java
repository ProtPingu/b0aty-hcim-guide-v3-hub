// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** One question the game asks in a window of its own, with every option and the right one. */
public final class Quiz
{
	private String question;
	private List<String> options;
	private String answer;

	/** Which of the options on screen is right, or -1. */
	public static int right(List<Quiz> quiz, String asked, List<String> shown)
	{
		final List<String> offered = new ArrayList<>();
		for (String option : shown) { offered.add(words(option)); }
		for (Quiz one : quiz)
		{
			if (!words(asked).isEmpty() && words(one.question).equals(words(asked)))
			{
				return offered.indexOf(words(one.answer));
			}
		}
		final List<String> set = sorted(offered);
		for (Quiz one : quiz)
		{
			final List<String> known = new ArrayList<>();
			for (String option : one.options) { known.add(words(option)); }
			if (sorted(known).equals(set)) { return offered.indexOf(words(one.answer)); }
		}
		return -1;
	}

	private static List<String> sorted(List<String> words)
	{
		final List<String> sorted = new ArrayList<>(words);
		Collections.sort(sorted);
		return sorted;
	}

	private static String words(String text)
	{
		return text == null ? ""
			: text.replaceAll("<[^>]*>", "").replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT);
	}
}
