// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.Guide;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.SetupPart;
import com.b0atyguide.data.Step;
import java.util.Collections;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModelType;

/** Colours the dialogue option the guide says to pick. */
@Singleton
@Slf4j
public class DialogueHighlighter
{
	private static final int TICKS_UNTIL_OVER = 5;

	private final Client client;
	private final PingusHcimGuideConfig config;
	private final SceneTracker tracker;

	private int answered;

	private boolean ledByWords;

	private int shutFor = TICKS_UNTIL_OVER;

	private String countingFor;
	private String lastMenuDiagnostic;

	private Guide guide;

	private int lastHead = -1;

	@Inject
	DialogueHighlighter(Client client, PingusHcimGuideConfig config, SceneTracker tracker)
	{
		this.client = client;
		this.config = config;
		this.tracker = tracker;
	}

	public void setGuide(Guide guide)
	{
		this.guide = guide;
	}

	/** Called each game tick, on the client thread. */
	public void onTick()
	{
		final Widget options = client.getWidget(InterfaceID.Chatmenu.OPTIONS);
		final boolean open = options != null && !options.isHidden();
		if (!open)
		{
			lastMenuDiagnostic = null;
			final boolean talking = talking();
			shutFor = shutAfterTick(shutFor, talking);
			final Widget head = client.getWidget(InterfaceID.ChatLeft.HEAD);
			if (!talking)
			{
				lastHead = -1;
			}
			else if (head != null && !head.isHidden() && head.getModelType() == WidgetModelType.NPC_CHATHEAD)
			{
				lastHead = head.getModelId();
			}
			return;
		}

		if (!config.highlightDialogue())
		{
			shutFor = 0;
			return;
		}

		final SetupPart setup = tracker.getStep() == null ? null : tracker.getStep().getSetupNow();
		if (setup != null && !setup.getDialogue().isEmpty())
		{
			shutFor = 0;
			colourMatching(options, setup.getDialogue());
			return;
		}

		// Quest Helper's own words first, where it has them: it stores the text on the option rather than its
		// position, and matches whichever visible option says it.
		final QuestHelperSteps.Instruction instruction = tracker.getInstruction();
		List<String> said =
			instruction == null ? Collections.emptyList() : instruction.getDialogue();
		if (instruction != null && !instruction.getDialogueRules().isEmpty())
		{
			List<String> visible = new ArrayList<>();
			visibleTexts(options.getChildren(), visible);
			visibleTexts(options.getNestedChildren(), visible);
			said = new ArrayList<>(said);
			for (QuestHelperSteps.DialogueRule rule : instruction.getDialogueRules())
			{
				if (rule.allowed(visible)) { said.add(rule.getText()); }
			}
		}
		if (!said.isEmpty() || (instruction != null && !instruction.getDialogueRules().isEmpty()))
		{
			// Never both.
			diagnoseMenu(options, instruction, said);
			final boolean marked = colourMatching(options, said);
			// Quest Helper's way through a conversation need not be the guide's: "(3,1)" to Romeo against its
			// first option.
			ledByWords |= marked;
			shutFor = 0;
			if (!marked) { colourForPerson(options); }
			return;
		}

		final Step step = tracker.getStep();
		if (step != null && !step.getAnswers().isEmpty() && colourMatching(options, step.getAnswers()))
		{
			shutFor = 0;
			return;
		}
		if (step == null || step.getDialogue().isEmpty())
		{
			if (!colourForPerson(options)) { diagnoseMenu(options, instruction, said); }
			shutFor = 0;
			return;
		}

		if (shutFor >= TICKS_UNTIL_OVER || !step.getId().equals(countingFor))
		{
			// A conversation that has been shut long enough is a new one.
			answered = 0;
			ledByWords = false;
			countingFor = step.getId();
		}
		else if (shutFor > 0)
		{
			// The box closed and came straight back: that is the next question, so the answer before it has been
			// given.
			answered++;
		}
		shutFor = 0;
		if (ledByWords) { return; }

		final Integer due = optionDue(step.getDialogue());
		if (due == null)
		{
			return;
		}

		final Widget[] rows = options.getChildren();
		if (rows == null || due < 0 || due >= rows.length)
		{
			return;
		}
		colour(rows[due]);
	}

	private boolean colourForPerson(Widget options)
	{
		final Set<Integer> who = guide == null ? Collections.emptySet()
			: PersonAnswers.who(tracker.getStep(), talkingTo());
		if (who.isEmpty()) { return false; }
		final Set<String> said = PersonAnswers.of(who, guide.getQuestHelpers().values(), var -> var.isVarbit()
			? client.getVarbitValue(var.getId()) : client.getVarpValue(var.getId()));
		if (said.isEmpty()) { return false; }
		final List<String> visible = new ArrayList<>();
		visibleTexts(options.getChildren(), visible);
		visibleTexts(options.getNestedChildren(), visible);
		final String answer = PersonAnswers.only(visible, said);
		return answer != null && colourMatching(options, Collections.singletonList(answer));
	}

	private Set<Integer> talkingTo()
	{
		final Set<Integer> ids = new HashSet<>();
		final Actor facing = client.getLocalPlayer() == null ? null : client.getLocalPlayer().getInteracting();
		if (facing instanceof NPC)
		{
			final NPC npc = (NPC) facing;
			ids.add(npc.getId());
			final NPCComposition now = npc.getTransformedComposition();
			if (now != null) { ids.add(now.getId()); }
		}
		else if (lastHead != -1)
		{
			ids.add(lastHead);
		}
		return ids;
	}

	/** How long the options have been shut, one tick on. */
	static int shutAfterTick(int shutFor, boolean talking)
	{
		if (shutFor >= TICKS_UNTIL_OVER)
		{
			return shutFor;
		}
		return talking ? 1 : shutFor + 1;
	}

	/** Whether the chat box is showing dialogue of any kind. */
	public boolean talking()
	{
		final Widget modal = client.getWidget(InterfaceID.Chatbox.CHATMODAL);
		return modal != null && !modal.isHidden()
			&& modal.getNestedChildren() != null && modal.getNestedChildren().length > 0;
	}

	private Integer optionDue(List<List<Integer>> dialogue)
	{
		int seen = 0;
		for (List<Integer> sequence : dialogue)
		{
			for (Integer option : sequence)
			{
				if (seen == answered)
				{
					return option;
				}
				seen++;
			}
		}
		return null;
	}

	private boolean colourMatching(Widget options, List<String> said)
	{
		// Quest Helper reads both, and some option boxes put their lines in the nested set -- checkWidgets is
		// called twice there for that reason.
		return colourMatching(options.getChildren(), said, false)
			|| colourMatching(options.getNestedChildren(), said, false)
			|| colourMatching(options.getChildren(), said, true)
			|| colourMatching(options.getNestedChildren(), said, true);
	}

	private boolean colourMatching(Widget[] rows, List<String> said, boolean wordsOnly)
	{
		if (rows == null)
		{
			return false;
		}
		for (Widget row : rows)
		{
			if (row == null || row.isHidden() || row.getText() == null)
			{
				continue;
			}
			final String shown = unnumbered(row.getText().trim());
			for (String wanted : said)
			{
				if (wordsOnly ? sameWords(shown, wanted) : shown.equalsIgnoreCase(wanted.trim()))
				{
					colour(row);
					return true;
				}
			}
		}
		return false;
	}

	/** Whether two options say the same thing, ignoring case, spacing and punctuation. */
	static boolean sameWords(String shown, String wanted)
	{
		final String words = words(shown);
		return !words.isEmpty() && words.equals(words(wanted));
	}

	private static String words(String text)
	{
		return text.replaceAll("<[^>]*>", "").replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT);
	}

	private void diagnoseMenu(Widget options, QuestHelperSteps.Instruction instruction, List<String> wanted)
	{
		if (!log.isDebugEnabled()) { return; }
		List<String> visible = new ArrayList<>();
		visibleTexts(options.getChildren(), visible);
		visibleTexts(options.getNestedChildren(), visible);
		Step step = tracker.getStep();
		String state = "step=" + (step == null ? "none" : step.getId())
			+ " instruction=" + (instruction == null ? "none" : instruction.getText())
			+ " wanted=" + wanted + " visible=" + visible;
		if (!state.equals(lastMenuDiagnostic))
		{
			lastMenuDiagnostic = state;
			log.debug("Dialogue menu {}", state);
		}
	}

	private static void visibleTexts(Widget[] rows, List<String> result)
	{
		if (rows == null) { return; }
		for (Widget row : rows)
		{
			if (row != null && !row.isHidden() && row.getText() != null)
			{
				result.add(unnumbered(row.getText().trim()));
			}
		}
	}

	/** Strip QH's added option number so both plugins can still match its words. */
	static String unnumbered(String shown)
	{
		if (shown.length() < 4 || shown.charAt(0) != '[' || !Character.isDigit(shown.charAt(1)))
		{
			return shown;
		}
		final int close = shown.indexOf(']');
		return close < 0 ? shown : shown.substring(close + 1).trim();
	}

	private void colour(Widget row)
	{
		if (row == null || row.isHidden())
		{
			return;
		}
		final int rgb = config.highlightColor().getRGB();
		row.setTextColor(rgb);
		// Hovering resets the colour, so put it back on the way out.
		row.setOnMouseLeaveListener((JavaScriptCallback) e -> row.setTextColor(rgb));
	}

	/** Forget where we were in a conversation. */
	public void clear()
	{
		answered = 0;
		ledByWords = false;
		shutFor = TICKS_UNTIL_OVER;
		countingFor = null;
		lastMenuDiagnostic = null;
		lastHead = -1;
	}
}
