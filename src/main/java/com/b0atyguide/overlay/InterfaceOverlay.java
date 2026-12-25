// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
// Copyright (c) 2020, Zoinkwiz and Twinkle (cyclic-widget solver)
package com.b0atyguide.overlay;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.bank.WithdrawTracker;
import com.b0atyguide.data.InventoryAction;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Quiz;
import com.b0atyguide.data.Step;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;

/** Marks the part of an open interface the quest step is about. */
public class InterfaceOverlay extends Overlay
{
	private static final int PADDING = 1;

	private static final int MAX_DEPTH = 6;

	private final Client client;
	private final PingusHcimGuideConfig config;
	private final SceneTracker tracker;
	private final WithdrawTracker withdrawTracker;

	@Inject
	InterfaceOverlay(Client client, PingusHcimGuideConfig config, SceneTracker tracker,
		WithdrawTracker withdrawTracker)
	{
		this.client = client;
		this.config = config;
		this.tracker = tracker;
		this.withdrawTracker = withdrawTracker;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.highlightInterfaces())
		{
			return null;
		}
		markDestroyPrompt(graphics);
		markQuizAnswer(graphics);
		markWhatToMake(graphics);
		markButtons(graphics);
		final QuestHelperSteps.Instruction instruction = tracker.getInstruction();
		if (instruction == null)
		{
			return null;
		}

		for (QuestHelperSteps.WidgetMark mark : instruction.getWidgets())
		{
			final Widget root = client.getWidget(mark.getId());
			if (root == null || root.isHidden())
			{
				continue;
			}
			mark(graphics, root, mark, 0);
		}
		for (QuestHelperSteps.WidgetPuzzle puzzle : instruction.getWidgetPuzzles())
		{
			drawPuzzle(graphics, puzzle);
		}
		for (QuestHelperSteps.CombinationLock lock : instruction.getCombinationLocks())
		{
			drawCombinationLock(graphics, lock);
		}
		return null;
	}

	private void markDestroyPrompt(Graphics2D graphics)
	{
		final Widget item = client.getWidget(InterfaceID.Confirmdestroy.ITEM);
		if (item != null && !item.isHidden() && isToBeDestroyed(tracker.getStep(), item.getItemId()))
		{
			markLeaf(graphics, client.getWidget(InterfaceID.Confirmdestroy.YES));
		}
	}

	private void markQuizAnswer(Graphics2D graphics)
	{
		final Step step = tracker.getStep();
		if (step == null || step.getQuiz().isEmpty()) { return; }
		final Widget question = client.getWidget(InterfaceID.VmNaturalHistory.VM_NATHIS_QUESTION);
		if (question == null || question.isHidden()) { return; }
		final List<Widget> answers = new ArrayList<>();
		final List<String> shown = new ArrayList<>();
		for (int id : QUIZ_ANSWERS)
		{
			final Widget answer = client.getWidget(id);
			if (answer == null || answer.isHidden()) { continue; }
			answers.add(answer);
			shown.add(answer.getText());
		}
		final int right = Quiz.right(step.getQuiz(), question.getText(), shown);
		if (right >= 0) { markLeaf(graphics, answers.get(right)); }
	}

	private static final int[][] MAKE_BUTTONS = {
		{InterfaceID.Skillmulti.A, InterfaceID.Skillmulti.R},
		{InterfaceID.Smithing.DAGGER, InterfaceID.Smithing.OTHER_6},
		{InterfaceID.CraftingGold.GOLD_RING, InterfaceID.CraftingGold.ZENYTE_BRACELET},
		{InterfaceID.SilverCrafting.OPAL_RING, InterfaceID.SilverCrafting.AGRITH_SIGIL},
		{InterfaceID.PohFurnitureCreation._01, InterfaceID.PohFurnitureCreation._31},
	};

	private void markButtons(Graphics2D graphics)
	{
		final Step step = tracker.getStep();
		if (step == null) { return; }
		for (int id : step.getButtons())
		{
			final Widget button = client.getWidget(id);
			if (button != null && !button.isHidden()) { markLeaf(graphics, button); }
		}
	}

	private static String wordsOn(Widget button)
	{
		final String name = Text.removeTags(button.getName() == null ? "" : button.getName());
		if (!name.isEmpty() || button.getChildren() == null) { return name; }
		final StringBuilder words = new StringBuilder();
		for (Widget part : button.getChildren())
		{
			if (part != null && part.getText() != null) { words.append(Text.removeTags(part.getText())).append('\n'); }
		}
		return words.toString();
	}

	private void markWhatToMake(Graphics2D graphics)
	{
		for (int[] menu : MAKE_BUTTONS)
		{
			final Widget first = client.getWidget(menu[0]);
			if (first == null) { continue; }
			final MakeMenu.Wanted wanted = MakeMenu.wanted(tracker.getStep(), withdrawTracker.carried(),
				client.getBoostedSkillLevel(Skill.CRAFTING));
			if (wanted.isEmpty()) { return; }
			final List<Widget> buttons = new ArrayList<>();
			final List<String> names = new ArrayList<>();
			boolean found = false;
			for (int id = menu[0]; id <= menu[1]; id++)
			{
				final Widget button = client.getWidget(id);
				if (button == null || button.isHidden()) { continue; }
				buttons.add(button);
				names.add(wordsOn(button));
				if (shows(button, wanted))
				{
					markLeaf(graphics, button);
					found = true;
				}
			}
			final int named = found ? -1 : wanted.only(names);
			if (named >= 0) { markLeaf(graphics, buttons.get(named)); }
		}
	}

	private static boolean shows(Widget button, MakeMenu.Wanted wanted)
	{
		if (wanted.has(button.getItemId())) { return true; }
		// Not its fixed children: at the furnace those are other buttons, under a heading.
		final Widget[] parts = button.getChildren();
		if (parts == null) { return false; }
		for (Widget part : parts)
		{
			if (part != null && wanted.has(part.getItemId())) { return true; }
		}
		return false;
	}

	private static final int[] QUIZ_ANSWERS = {InterfaceID.VmNaturalHistory.VM_NATHIS_ANSWER_01,
		InterfaceID.VmNaturalHistory.VM_NATHIS_ANSWER_02, InterfaceID.VmNaturalHistory.VM_NATHIS_ANSWER_03};

	static boolean isToBeDestroyed(Step step, int itemId)
	{
		if (step == null) { return false; }
		final InventoryAction action = step.getInventoryAction();
		return step.getDrops().stream().anyMatch(item -> item.getIds().contains(itemId))
			|| action != null && action.getHighlightIds().contains(itemId)
				&& step.getText().toLowerCase(java.util.Locale.ROOT).contains("destroy");
	}

	private void drawCombinationLock(Graphics2D graphics, QuestHelperSteps.CombinationLock lock)
	{
		if (!lock.isValid())
		{
			return;
		}
		Widget submit = client.getWidget(lock.getSubmit());
		Widget parent = client.getWidget(lock.getParent());
		if (submit == null || submit.isHidden() || parent == null || parent.isHidden())
		{
			return;
		}
		// Nothing partial: every arrow has to be on screen before any is drawn, so a half-loaded interface cannot
		// produce half an answer.
		for (QuestHelperSteps.Dial dial : lock.getCycles())
		{
			final int current = client.getVarcIntValue(dial.getVarc());
			if (current < 0 || current >= lock.getSize())
			{
				return;
			}
			if (parent.getChild(dial.getDown()) == null || parent.getChild(dial.getUp()) == null)
			{
				return;
			}
		}

		boolean solved = true;
		for (QuestHelperSteps.Dial dial : lock.getCycles())
		{
			final int current = client.getVarcIntValue(dial.getVarc());
			final int child = dial.arrow(current, lock.getSize());
			if (child < 0)
			{
				continue;
			}
			solved = false;
			final Widget arrow = parent.getChild(child);
			if (arrow == null || arrow.isHidden())
			{
				continue;
			}
			markLeaf(graphics, arrow);
			final Rectangle bounds = arrow.getBounds();
			if (bounds == null || bounds.isEmpty())
			{
				continue;
			}
			drawCount(graphics, bounds, Integer.toString(dial.clicks(current, lock.getSize())));
		}
		if (solved)
		{
			markLeaf(graphics, submit);
		}
	}

	private void drawPuzzle(Graphics2D graphics, QuestHelperSteps.WidgetPuzzle puzzle)
	{
		if (puzzle.getCycles().size() < 2 || puzzle.getCycles().size() > 8 || puzzle.getSubmit() <= 0)
		{
			return;
		}
		Widget submit = client.getWidget(puzzle.getSubmit());
		if (submit == null || submit.isHidden())
		{
			return;
		}
		// Require the complete visible interface before drawing any partial hint.
		for (QuestHelperSteps.WidgetCycle cycle : puzzle.getCycles())
		{
			if (cycle.getVarbit() < 0)
			{
				return;
			}
			Widget left = client.getWidget(cycle.getLeft());
			Widget right = client.getWidget(cycle.getRight());
			if (left == null || right == null || left.isHidden() || right.isHidden()
				|| cycle.button(client.getVarbitValue(cycle.getVarbit())) < 0)
			{
				return;
			}
		}
		boolean solved = true;
		for (QuestHelperSteps.WidgetCycle cycle : puzzle.getCycles())
		{
			int current = client.getVarbitValue(cycle.getVarbit());
			int button = cycle.button(current);
			if (button == 0)
			{
				continue;
			}
			solved = false;
			Widget widget = client.getWidget(button);
			markLeaf(graphics, widget);
			Rectangle bounds = widget.getBounds();
			if (bounds == null || bounds.isEmpty())
			{
				continue;
			}
			drawCount(graphics, bounds, Integer.toString(cycle.distance(current)));
		}
		if (solved)
		{
			markLeaf(graphics, submit);
		}
	}

	private static final int COUNT_GAP = 4;

	private void drawCount(Graphics2D graphics, Rectangle bounds, String count)
	{
		final Font previous = graphics.getFont();
		graphics.setFont(FontManager.getRunescapeBoldFont().deriveFont(Font.BOLD, 16f));
		final FontMetrics metrics = graphics.getFontMetrics();
		final int width = metrics.stringWidth(count);

		int x = bounds.x - COUNT_GAP - width;
		if (x < 0)
		{
			x = bounds.x + bounds.width + COUNT_GAP;
		}
		// Centred on the control by the glyphs themselves, not by the line box, which is taller than the digits
		// and would sit them low.
		final int y = bounds.y + (bounds.height + metrics.getAscent() - metrics.getDescent()) / 2;

		graphics.setColor(Color.BLACK);
		graphics.drawString(count, x + 1, y + 1);
		graphics.setColor(config.highlightColor());
		graphics.drawString(count, x, y);
		graphics.setFont(previous);
	}

	private void mark(Graphics2D graphics, Widget widget,
		QuestHelperSteps.WidgetMark wanted, int depth)
	{
		if (widget == null || depth > MAX_DEPTH)
		{
			return;
		}

		// Step into the named child, once, and mark that.
		final Integer child = wanted.getChild();
		if (child != null)
		{
			final Widget[] children = widget.getChildren();
			if (children != null && child >= 0 && child < children.length)
			{
				markLeaf(graphics, children[child]);
			}
			return;
		}

		if (wanted.searchesChildren())
		{
			walk(graphics, widget.getChildren(), wanted, depth);
			walk(graphics, widget.getStaticChildren(), wanted, depth);
		}

		if (widget.isHidden() || !wanted.accepts(
			widget.getItemId(), widget.getModelId(), widget.getSpriteId(), widget.getText(), widget.getName()))
		{
			return;
		}
		markLeaf(graphics, widget);
	}

	private void markLeaf(Graphics2D graphics, Widget widget)
	{
		if (widget == null || widget.isHidden())
		{
			return;
		}
		final Rectangle bounds = widget.getBounds();
		if (bounds == null || bounds.isEmpty())
		{
			return;
		}
		Ring.draw(graphics, bounds, config.highlightColor(), PADDING);
	}

	private void walk(Graphics2D graphics, Widget[] children,
		QuestHelperSteps.WidgetMark wanted, int depth)
	{
		if (children == null)
		{
			return;
		}
		for (Widget child : children)
		{
			mark(graphics, child, wanted, depth + 1);
		}
	}
}
