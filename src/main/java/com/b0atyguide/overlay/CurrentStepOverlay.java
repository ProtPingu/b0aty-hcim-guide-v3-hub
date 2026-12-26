// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import java.util.Map;
import com.b0atyguide.plan.BagCheck;
import com.b0atyguide.plan.Planner;
import com.b0atyguide.progress.HeldItems;
import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.StepBoxSize;
import com.b0atyguide.bank.BankAdvice;
import com.b0atyguide.bank.BankHelper;
import com.b0atyguide.bank.Fetch;
import com.b0atyguide.bank.WithdrawTracker;
import com.b0atyguide.data.Guide;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.SetupPart;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Teleport;
import com.b0atyguide.data.Target;
import com.b0atyguide.look.Look;
import com.b0atyguide.path.PathTracker;
import com.b0atyguide.path.QuickRoute;
import com.b0atyguide.progress.SetupProgress;
import com.b0atyguide.progress.Tips;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Shows the current step over the game, so the guide can be followed without the side panel open. */
public class CurrentStepOverlay extends OverlayPanel
{

	/** What the box should not grow over: the chat, the side panel and the minimap. */
	static final int[] TAKEN = {
		InterfaceID.Chatbox.CHATAREA,
		// Fixed mode, where the panels are part of the frame and have names of their own.
		InterfaceID.Toplevel.CHAT_CONTAINER,
		InterfaceID.Toplevel.SIDE,
		InterfaceID.Toplevel.SIDE_TOP_CONTAINER,
		InterfaceID.Toplevel.SIDE_BOTTOM_CONTAINER,
		InterfaceID.Toplevel.MAPCONTAINER,
		// Resizable, classic and modern.
		InterfaceID.ToplevelOsrsStretch.SIDE_BACKGROUND,
		InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP,
		InterfaceID.ToplevelPreEoc.SIDE_BACKGROUND,
		InterfaceID.ToplevelPreEoc.SIDE_MOVABLE,
		InterfaceID.ToplevelPreEoc.MAP_MINIMAP,
	};
	private static final int MAX_UNIDENTIFIED_SHOWN = 3;

	private static final int MAX_QUEST_ITEMS_SHOWN = 6;

	private static final int MAX_MISSING_SHOWN = 8;

	private static final int LEAST_DRAGGED = 120;

	private final SceneTracker tracker;
	private final PingusHcimGuideConfig config;
	private final Client client;
	private final WithdrawTracker withdrawTracker;
	private final com.b0atyguide.progress.BuyProgress buyProgress;
	private final BankHelper bankHelper;
	private final SetupProgress setupProgress;
	private final ApproachTracker approachTracker;
	private final PathTracker pathTracker;
	private final QuickRoute quickRoute;
	private final SlayerTask slayerTask;
	private final Planner planner;

	/** Where the player put the box and how big it was then. Not a setting to see. */
	public static final String PUT_KEY = "stepBoxPut";
	private static final int FRAMES_TO_SAVE = 100;
	/** The heading and one line: for a box put somewhere before its size was noted. */
	private static final int SMALLEST_HEIGHT = 45;

	private final ConfigManager configManager;
	private final StepCard card = new StepCard();
	private Dimension drawn;
	/** RuneLite's own place for the box, which only changes when the player moves it. */
	private Point putAt;
	private Dimension putSize;
	private Dimension putScreen;
	private Point putCorner;
	private int framesPut;
	/** The items last looked for in the step's text, and where they were. */
	private Step namesFor;
	private Set<String> namesLooked = Collections.emptySet();
	private Map<String, int[]> namesAt = Collections.emptyMap();
	private Step placed;
	private int at;
	private int of;

	private Guide guide;
	private QuestHelperSteps.Instruction needsFor;
	private String needsText = "";
	private List<Step> sideTasks = Collections.emptyList();
	private String sideTaskText = "";
	private String sideTasksFor;

	private Step tipsFor;
	private String tipText = "";
	private volatile String questStatusFor;
	private volatile String questStatusText = "";
	private volatile boolean questMustFinish;

	/** Which quests the step still needs finished, or the one it only does a part of. */
	public void setQuestStatus(Step step, List<String> unfinished, String part)
	{
		questStatusText = questStatus(step, unfinished, part);
		questMustFinish = !unfinished.isEmpty();
		questStatusFor = step.getId();
	}

	/** What to put on now that all of it is carried, or null while some still has to be got. */
	static String toWear(Step step, Map<Integer, Integer> held)
	{
		final List<String> names = new ArrayList<>();
		for (ItemRef item : step.getWears())
		{
			if (HeldItems.heldCount(item, held) < 1) { return null; }
			names.add(item.getName());
		}
		return names.isEmpty() ? null : String.join(", ", names);
	}

	static String questStatus(Step step, List<String> unfinished, String part)
	{
		if (!unfinished.isEmpty())
		{
			final String quests = (unfinished.size() > 1 ? "s: " : ": ") + String.join(" and ", unfinished);
			if (step.getText() != null && step.getText().regionMatches(true, 0, "optional", 0, 8))
			{
				return "Optional quest" + quests + ". Press Done in the sidebar to skip it.";
			}
			return "Complete the quest" + quests + ". The guide waits here until "
				+ (unfinished.size() > 1 ? "they are" : "it is") + " done.";
		}
		if (step.isQuestFinishManual())
		{
			return "Quest complete. Tick this step once you have done the rest of it.";
		}
		if (part == null)
		{
			return "";
		}
		return "Part of " + part + (step.isQuestStopUnresolved() && step.getDoneWhen() == null
			? ". Tick this step yourself where it says to stop."
			: ". The guide carries on by itself where this step stops.");
	}

	private void renderTips(Step step)
	{
		if (step != tipsFor)
		{
			tipsFor = step;
			tipText = String.join("\n", Tips.about(guide, step));
		}
		if (tipText.isEmpty()) { return; }
		card.say("Good to know", tipText, Look.SNOW);
	}

	/** Only what is in the bag. How the fight goes is the guide's to say. */
	private void renderRisk(Step step)
	{
		final BagCheck bag = planner.getBag();
		if (!step.isRisky() || bag == null || !config.riskySteps()) { return; }
		card.say("Risky step", bag.getText(), bag.isLacking() ? Look.BEAK : Look.SNOW);
	}

	private void renderQuestStatus(Step step)
	{
		if (!step.getId().equals(questStatusFor) || questStatusText.isEmpty()) { return; }
		card.text(questStatusText, questMustFinish ? config.highlightColor() : Look.MIST);
	}

	public void setSideTasks(Step current, List<Step> tasks)
	{
		sideTasksFor = current == null ? null : current.getId();
		if (!sideTasks.equals(tasks))
		{
			sideTasks = new ArrayList<>(tasks);
			List<String> text = new ArrayList<>();
			for (Step task : tasks) { text.add(task.getText()); }
			sideTaskText = String.join("\n", text);
		}
	}

	@Inject
	CurrentStepOverlay(SceneTracker tracker, PingusHcimGuideConfig config, Client client,
		WithdrawTracker withdrawTracker, BankHelper bankHelper, SetupProgress setupProgress,
		ApproachTracker approachTracker, PathTracker pathTracker, QuickRoute quickRoute, SlayerTask slayerTask,
		com.b0atyguide.progress.BuyProgress buyProgress, Planner planner, ConfigManager configManager)
	{
		this.tracker = tracker;
		this.config = config;
		this.client = client;
		this.withdrawTracker = withdrawTracker;
		this.bankHelper = bankHelper;
		this.setupProgress = setupProgress;
		this.approachTracker = approachTracker;
		this.pathTracker = pathTracker;
		this.quickRoute = quickRoute;
		this.slayerTask = slayerTask;
		this.buyProgress = buyProgress;
		this.planner = planner;
		this.configManager = configManager;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	public void setGuide(Guide guide)
	{
		this.guide = guide;
		placed = null;
		needsFor = null;
		needsText = "";
		tipsFor = null;
		tipText = "";
		setSideTasks(null, Collections.emptyList());
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showStepOverlay())
		{
			drawn = null;
			return null;
		}

		final Step step = tracker.getStep();
		if (step == null)
		{
			drawn = null;
			return null;
		}
		if (step != placed) { place(step); }
		final String heading = tracker.getSectionLabel();
		card.start(heading == null ? "B0aty Guide" : heading, at, of);
		final BankAdvice advice = bankHelper.getAdvice();
		final List<String> stillNeed = renderStepText(step, advice);
		renderRisk(step);
		renderQuestStatus(step);
		renderFetch();
		renderWhereTo(step);
		renderQuestStep(step);
		renderSetup(step);
		renderTeleport(step);
		renderQuickRoute(step);
		names("Still need", stillNeed, MAX_MISSING_SHOWN, Look.BEAK);
		if (step.isBuying())
		{
			names("Still to buy", buyProgress.stillToBuy(step, withdrawTracker.unnoted()), MAX_MISSING_SHOWN, Look.BEAK);
		}
		if (advice != null)
		{
			card.text(verdict(advice, bankHelper.isBankOpen(), config.markDeposits()), config.highlightColor());
		}
		renderQuestItems();
		if (advice == null)
		{
			renderUnidentified();
		}
		if (step.getId().equals(sideTasksFor) && !sideTaskText.isEmpty())
		{
			card.say("Along the way", sideTaskText, Look.SNOW);
		}
		renderTips(step);
		final StepBoxSize size = config.stepBoxSize();
		graphics.setFont(size == StepBoxSize.SMALL ? FontManager.getRunescapeSmallFont() : FontManager.getRunescapeFont());
		// A width the player dragged it to is theirs.
		final int dragged = getPreferredSize() == null ? 0 : Math.max(LEAST_DRAGGED, getPreferredSize().width);
		final int least = dragged > 0 ? dragged : size.getLeast();
		final int most = dragged > 0 ? dragged : size.getMost();
		if (!stepAside(graphics, card.measure(graphics, least, most), least)) { return null; }
		drawn = card.draw(graphics, least, most, config.highlightColor());
		return drawn;
	}

	private List<String> renderStepText(Step step, BankAdvice advice)
	{
		final Map<String, String> needed = new LinkedHashMap<>();
		if (config.highlightWithdrawItems())
		{
			if (advice != null) { needed.putAll(advice.getStillNeeded()); }
			else
			{
				for (ItemRef item : withdrawTracker.getMissing()) { needed.put(item.getName(), item.getName()); }
			}
		}
		if (step != namesFor || !needed.keySet().equals(namesLooked))
		{
			namesFor = step;
			namesLooked = new HashSet<>(needed.keySet());
			final Set<String> all = new HashSet<>(needed.keySet());
			// With the rest of the list looked for too, "Bucket" is not taken for part of the "Bucket of water"
			// that is already in the bag.
			if (step.getBankPlan() != null)
			{
				for (ItemRef item : step.getBankPlan().getTake()) { all.add(item.getName()); }
			}
			namesAt = NamesInText.find(step.getText(), all);
			namesAt.keySet().retainAll(needed.keySet());
		}
		card.marked(step.getText(), Look.SNOW, namesAt.values(), Look.BEAK);
		final List<String> rest = new ArrayList<>();
		for (Map.Entry<String, String> item : needed.entrySet())
		{
			if (!namesAt.containsKey(item.getKey()) || advice != null && advice.isStarted(item.getKey()))
			{
				rest.add(item.getValue());
			}
		}
		return rest;
	}

	private void names(String label, List<String> names, int limit, Color colour)
	{
		if (names.isEmpty()) { return; }
		final int shown = Math.min(names.size(), limit);
		card.say(label, String.join(", ", names.subList(0, shown))
			+ (names.size() > shown ? " and " + (names.size() - shown) + " more" : ""), colour);
	}

	private void place(Step step)
	{
		placed = step;
		at = 0;
		of = 0;
		if (guide == null) { return; }
		for (Section section : guide.getSections())
		{
			int number = 0;
			for (Step other : section.getSteps())
			{
				number++;
				if (other.getId().equals(step.getId()))
				{
					at = number;
					of = section.getSteps().size();
					return;
				}
			}
		}
	}

	private void renderWhereTo(Step step)
	{
		final Color accent = config.highlightColor();
		final Target target = step.getTarget();
		final String wear = bankHelper.getPutOn() != null ? bankHelper.getPutOn()
			: toWear(step, withdrawTracker.carried());
		if (wear != null)
		{
			card.say("Now wear", wear, accent);
		}
		else if (slayerTask.left(step) != null)
		{
			card.say("Slayer task", slayerTask.left(step), accent);
		}
		else if (approachTracker.getLeavingBy() != null && !quickRoute.isLeading())
		{
			card.say("First", approachTracker.getLeavingBy(), accent);
		}
		else if (step.getJourney() != null && pathTracker.getEntranceName() != null)
		{
			card.say("Next door", pathTracker.getEntranceName(), accent);
		}
		// On a journey the place at its end is not what to look for yet.
		else if (canBeFound(target) && step.getJourney() == null
			&& !step.isQuestFollow())
		{
			final boolean visible = onScreen();
			card.say(visible ? "On screen" : "Looking for", target.getName(), visible ? accent : Look.SNOW);
		}
	}

	/**
	 * Hold the box where the player put it while its text changes, and off the chat and the panels.
	 *
	 * <p>Only where the player put it somewhere: RuneLite lays out the corners.
	 *
	 * @return false to draw nothing this once. RuneLite pushes a box in from the edge by the
	 *     size it had last, so only after a frame without one does it say where the box was put.
	 */
	private boolean stepAside(Graphics2D graphics, Dimension size, int least)
	{
		final Point preferred = getPreferredLocation();
		if (preferred == null)
		{
			putAt = null;
			return true;
		}
		final Dimension screen = client.getRealDimensions();
		final Point from = getBounds().getLocation();
		if (!preferred.equals(putAt))
		{
			final Dimension saved = sizeWhenPut(configManager.getConfiguration(PingusHcimGuideConfig.GROUP, PUT_KEY), preferred);
			final boolean moved = saved == null && putAt != null && drawn != null;
			putAt = new Point(preferred);
			putScreen = new Dimension(screen);
			putSize = saved != null ? saved : moved ? drawn : new Dimension(least, SMALLEST_HEIGHT);
			putCorner = moved ? from : null;
			framesPut = saved != null ? FRAMES_TO_SAVE : 0;
			if (!moved) { return false; }
		}
		else if (!screen.equals(putScreen))
		{
			putScreen = new Dimension(screen);
			putCorner = null;
			return false;
		}
		if (putCorner == null) { putCorner = from; }
		// While it is dragged it is put somewhere new every frame.
		if (framesPut < FRAMES_TO_SAVE && ++framesPut == FRAMES_TO_SAVE)
		{
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, PUT_KEY, putAs(putAt, putSize));
		}
		final List<Rectangle> taken = new ArrayList<>();
		for (int id : TAKEN)
		{
			final Widget widget = client.getWidget(id);
			if (widget != null && !widget.isHidden() && !widget.getBounds().isEmpty())
			{
				taken.add(widget.getBounds());
			}
		}
		final Point to = BoxPlacer.place(BoxPlacer.hold(new Rectangle(putCorner, putSize), size, screen),
			putCorner, new Rectangle(screen), taken);
		if (!to.equals(from))
		{
			graphics.translate(to.x - from.x, to.y - from.y);
			getBounds().setLocation(to);
		}
		return true;
	}

	static String putAs(Point at, Dimension size)
	{
		return at.x + "," + at.y + "," + size.width + "," + size.height;
	}

	/** How big the box was when it was put there, or null if that was not noted for this place. */
	static Dimension sizeWhenPut(String saved, Point at)
	{
		if (saved == null || !saved.matches("-?\\d{1,6},-?\\d{1,6},\\d{1,5},\\d{1,5}")) { return null; }
		final String[] part = saved.split(",");
		return Integer.parseInt(part[0]) == at.x && Integer.parseInt(part[1]) == at.y
			? new Dimension(Integer.parseInt(part[2]), Integer.parseInt(part[3])) : null;
	}

	private void renderTeleport(Step step)
	{
		final Teleport teleport = step.getTeleport();
		if (teleport == null || teleport.getVia().isEmpty())
		{
			return;
		}
		card.say("Travel by", teleport.getVia(),
			teleport.isItem() ? config.highlightColor() : Look.SNOW);
	}

	private void renderQuickRoute(Step step)
	{
		if (!config.quickestRoute()) { return; }
		final List<String> legs = quickRoute.getLegs();
		final String ring = quickRoute.ringFor(step);
		if (legs.isEmpty() && ring == null) { return; }
		final Color accent = config.highlightColor();
		if (legs.isEmpty())
		{
			card.say("Fairy ring", ring, accent);
			return;
		}
		card.say("Quickest way", numbered(legs), accent);
	}

	static String numbered(List<String> legs)
	{
		if (legs.size() == 1) { return legs.get(0); }
		final StringBuilder all = new StringBuilder();
		for (int i = 0; i < legs.size(); i++)
		{
			all.append(i == 0 ? "" : "\n").append(i + 1).append(". ").append(legs.get(i));
		}
		return all.toString();
	}

	private void renderSetup(Step step)
	{
		final SetupPart now = step.getSetupNow();
		if (now == null)
		{
			return;
		}
		int done = 0;
		for (int i = 0; i < step.getSetup().size(); i++)
		{
			if (setupProgress.isDone(step, i)) { done++; }
		}
		card.say("Do now (" + done + "/" + step.getSetup().size() + " done)", now.getSay(), config.highlightColor());
	}

	private void renderFetch()
	{
		final List<Fetch> wanted = bankHelper.getFetch();
		if (wanted.isEmpty() || !config.highlightWithdrawItems()) { return; }
		final List<String> names = new ArrayList<>();
		for (Fetch item : wanted) { names.add(item.getName()); }
		names("First, get from your bank", names, names.size(), Look.BEAK);
	}

	/** The one line that says whether the player can walk away. */
	static String verdict(BankAdvice advice, boolean bankOpen, boolean marksDeposits)
	{
		if (marksDeposits && advice.hasDeposits())
		{
			return "Deposit what is marked";
		}
		if (!advice.getOpen().isEmpty())
		{
			return "Check the list: " + String.join(", ", advice.getOpen());
		}
		if (!advice.isStocked())
		{
			return "";
		}
		return bankOpen ? "You have everything, close the bank" : "You have everything";
	}

	private void renderQuestItems()
	{
		final List<String> wanted = withdrawTracker.getQuestItems();
		names("Quest needs", wanted, MAX_QUEST_ITEMS_SHOWN, Look.BEAK);
	}

	private void renderUnidentified()
	{
		final List<String> unknown = withdrawTracker.getUnidentified();
		names("Not identified", unknown, MAX_UNIDENTIFIED_SHOWN, Look.MIST);
	}

	private void renderQuestStep(Step step)
	{
		final boolean course = step.getCourse() != null && config.highlightCourses();
		final boolean journey = step.getJourney() != null;
		if ((!config.showQuestSteps() && !course && !journey) || guide == null)
		{
			return;
		}

		// The tracker's, not a second lookup of its own.
		final QuestHelperSteps.Instruction instruction = tracker.getInstruction();
		if (instruction == null || instruction.getText().isEmpty())
		{
			// Twenty-one of Quest Helper's slots are a place with no sentence attached.
			return;
		}

		// A conditional default is Quest Helper's fallback branch, not the one its conditions would pick, so it is
		// dimmed rather than shown in the same weight as an instruction we can stand behind.
		card.say((journey ? "Do now" : course ? "Agility course" : "Quest step")
			+ (instruction.isConditional() ? " (varies)" : ""),
			instruction.getText(), instruction.isConditional() ? Look.MIST : Look.SNOW);

		// What this step of the quest needs in hand, the way Quest Helper lists it.
		if (instruction != needsFor)
		{
			needsFor = instruction;
			final String needs = needed(instruction);
			needsText = needs.isEmpty() ? "" : "Needs: " + needs;
		}
		card.text(needsText, Look.MIST);
	}

	private static String needed(QuestHelperSteps.Instruction instruction)
	{
		final StringBuilder line = new StringBuilder();
		for (QuestHelperSteps.Need need : instruction.getItems())
		{
			if (line.length() > 0)
			{
				line.append(", ");
			}
			if (need.getCount() > 1)
			{
				line.append(need.getCount()).append(" x ");
			}
			line.append(need.getName());
		}
		return line.toString();
	}

	/** Nothing in the game goes by some of these names: "Poisoned Sheep" is out of "Drop Poisoned Sheep feed". */
	static boolean canBeFound(Target target)
	{
		return target != null && target.getName() != null
			&& !(target.getIds().isEmpty() && target.getPoints().isEmpty());
	}

	private boolean onScreen()
	{
		return !tracker.getNpcs().isEmpty() || !tracker.getObjects().isEmpty();
	}
}
