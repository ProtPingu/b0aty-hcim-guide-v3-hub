// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
// Copyright (c) 2020, Zoinkwiz and Twinkle (cyclic-widget solver)
package com.b0atyguide.data;

import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import net.runelite.api.coords.WorldPoint;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Quest Helper's instructions for one quest, keyed by that quest's own progress value. */
public class QuestHelperSteps
{
	public static class Var
	{
		private String kind;
		private int id;
		private String constant;

		/** "varbit" or "varplayer" -- the two places quest progress is stored. */
		public String getKind()
		{
			return kind;
		}

		public int getId()
		{
			return id;
		}

		public String getConstant()
		{
			return constant;
		}

		public boolean isVarbit()
		{
			return "varbit".equals(kind);
		}
	}

	public static class Instruction
	{
		private static final int MAX_NESTING = 8;

		private String kind;
		private String constant;
		private List<Integer> point;
		private List<List<Integer>> tiles;
		private List<List<Integer>> linePoints;
		private boolean questRoute;
		private Integer panel;
		private List<WidgetMark> widgets;
		private List<WidgetPuzzle> widgetPuzzles;
		private List<CombinationLock> combinationLocks;
		private List<Integer> ids;
		private String text;
		private boolean conditional;
		private int branches;
		private List<Need> items;
		private Integer icon;
		private List<Integer> inventoryHighlightIds;
		private Map<String, List<Integer>> inventoryLabels;
		private boolean spread;
		private List<String> dialogue;
		private List<DialogueRule> dialogueRules;
		private List<Choice> choices;
		private Requirement when;
		private List<Instruction> whenIn;

		/** Whether every match counts, not only the one where the step points. */
		public boolean isSpread()
		{
			return spread;
		}

		/** The dialogue options Quest Helper says to pick, by their words. */
		public List<String> getDialogue()
		{
			return dialogue == null ? Collections.emptyList() : dialogue;
		}

		public List<DialogueRule> getDialogueRules()
		{
			return dialogueRules == null ? Collections.emptyList() : dialogueRules;
		}

		/** Options Quest Helper relabels to say where they lead. */
		public List<Choice> getChoices()
		{
			return choices == null ? Collections.emptyList() : choices;
		}

		/** One relabelled option, and what Quest Helper says choosing it means. */
		public static class Choice
		{
			private String option;
			private String note;

			public String getOption()
			{
				return option == null ? "" : option;
			}

			/** "side with Hazeel", as written on the option. */
			public String getNote()
			{
				return note == null ? "" : note;
			}
		}

		/** An item to draw over the thing this step names, or 0. */
		public List<Integer> getInventoryHighlightIds()
		{
			return inventoryHighlightIds == null ? Collections.emptyList() : inventoryHighlightIds;
		}

		/** What to do with the ringed items, "Use" or "Read", by the item. */
		public Map<String, List<Integer>> getInventoryLabels()
		{
			return inventoryLabels == null ? Collections.emptyMap() : inventoryLabels;
		}

		public int getIcon()
		{
			return icon == null ? 0 : icon;
		}

		/** Zero is Dwarf remains, not an absent icon. */
		public boolean hasIcon()
		{
			return icon != null && icon >= 0;
		}

		/** The branches this instruction has that turn on where the player is. */
		public Requirement getWhen() { return when; }

		/** Items a condition here counts in the bank as well as in the bag. */
		public void bankedItems(java.util.Collection<Integer> found)
		{
			if (when != null)
			{
				when.visit(part ->
				{
					if (part.item != null && part.item.bank) { found.addAll(part.item.getIds()); }
				});
			}
			for (Instruction child : getWhenIn()) { child.bankedItems(found); }
		}

		public List<Instruction> getWhenIn()
		{
			return whenIn == null ? Collections.emptyList() : whenIn;
		}

		/** This instruction, or the branch whose condition holds right now. */
		public Instruction now(WorldPoint at, Map<Integer, Integer> held, Vars vars)
		{
			return now(at, held, vars, 0);
		}

		/** A hint below an unreadable branch is not evidence of quest progress. */
		public Integer confirmedPanel(WorldPoint at, Map<Integer, Integer> held, Vars vars)
		{
			return confirmedPanel(at, held, vars, 0);
		}

		private Integer confirmedPanel(WorldPoint at, Map<Integer, Integer> held, Vars vars, int depth)
		{
			if (depth > MAX_NESTING) { return null; }
			for (Instruction branch : getWhenIn())
			{
				if (branch.when != null && branch.when.holds(at, held, vars))
				{
					// Keep uncertainty from ANY ancestor, even when its nested child looks unconditional in
					// isolation.
					return branch.conditional ? null : branch.confirmedPanel(at, held, vars, depth + 1);
				}
			}
			return conditional ? null : panel;
		}

		/**
		 * The same, but trusting a choice all of whose branches are here and turn only on where the player is
		 * and what the game keeps: "Go back to Sir Amik" varies by the floor of the castle and by nothing else.
		 */
		public Integer plainPanel(WorldPoint at, Map<Integer, Integer> held, Vars vars)
		{
			return plainPanel(at, held, vars, 0);
		}

		private Integer plainPanel(WorldPoint at, Map<Integer, Integer> held, Vars vars, int depth)
		{
			if (depth > MAX_NESTING || !isPlain()) { return null; }
			for (Instruction branch : getWhenIn())
			{
				// One without a number of its own is still inside this one.
				if (branch.when.holds(at, held, vars))
				{
					final Integer inside = branch.plainPanel(at, held, vars, depth + 1);
					return inside == null && branch.isPlain() && branch.panel == null ? panel : inside;
				}
			}
			return panel;
		}

		private boolean isPlain()
		{
			return !conditional || getWhenIn().size() == branches
				&& getWhenIn().stream().allMatch(branch -> branch.when != null && branch.when.isPlain());
		}

		private Instruction now(WorldPoint at, Map<Integer, Integer> held, Vars vars,
			int depth)
		{
			if (depth > MAX_NESTING)
			{
				return this;
			}
			for (Instruction branch : getWhenIn())
			{
				if (branch.when != null && branch.when.holds(at, held, vars))
				{
					return branch.now(at, held, vars, depth + 1);
				}
			}
			return this;
		}

		/** What this step of the quest needs in hand. */
		public List<Need> getItems()
		{
			return items == null ? Collections.emptyList() : items;
		}

		/** "npc", "object" or "walk". */
		public String getKind()
		{
			return kind;
		}

		public String getConstant()
		{
			return constant;
		}

		public List<List<Integer>> getLinePoints()
		{
			return linePoints == null ? Collections.emptyList() : linePoints;
		}

		public boolean hasQuestRoute()
		{
			return questRoute || !getLinePoints().isEmpty();
		}

		public boolean isInventoryOnly()
		{
			return getIds().isEmpty() && getPoint().isEmpty() && !hasQuestRoute()
				&& !getInventoryHighlightIds().isEmpty();
		}

		public List<Integer> getPoint()
		{
			return point == null ? Collections.emptyList() : point;
		}

		/** Parts of an open interface to mark for this step. */
		public List<WidgetMark> getWidgets()
		{
			return widgets == null ? Collections.emptyList() : widgets;
		}

		public List<CombinationLock> getCombinationLocks()
		{
			return combinationLocks == null ? Collections.emptyList() : combinationLocks;
		}

		public List<WidgetPuzzle> getWidgetPuzzles()
		{
			return widgetPuzzles == null ? Collections.emptyList() : widgetPuzzles;
		}

		/** Where this comes in the quest, in Quest Helper's own order. */
		public Integer getPanel()
		{
			return panel;
		}

		/** Tiles Quest Helper marks on the floor for this step. */
		public List<List<Integer>> getTiles()
		{
			return tiles == null ? Collections.emptyList() : tiles;
		}

		/** Game ids for the thing this instruction names, so it can be outlined. */
		public List<Integer> getIds()
		{
			return ids == null ? Collections.emptyList() : ids;
		}

		/** Whether this names something in the scene rather than a place to walk. */
		public boolean isNpc()
		{
			return "npc".equals(kind);
		}

		public boolean isObject()
		{
			return "object".equals(kind);
		}

		public String getText()
		{
			return text == null ? "" : text;
		}

		/**
		 * True when this is a Quest Helper ConditionalStep's <em>default</em> branch rather than the branch its
		 * conditions would pick.
		 */
		public boolean isConditional()
		{
			return conditional;
		}

		/** How many branches the real conditional had. */
		public int getBranches()
		{
			return branches;
		}
	}

	private Var var;
	private int lastValue;
	private List<Wanted> items;
	private Map<String, Instruction> steps;

	public Var getVar()
	{
		return var;
	}

	public Map<String, Instruction> getSteps()
	{
		return steps == null ? Collections.emptyMap() : steps;
	}

	private transient NavigableMap<Integer, Instruction> byValue;

	/** What Quest Helper says to do at this progress value. */
	public Instruction at(int value)
	{
		// Past the last value Quest Helper describes, the quest is over and there is nothing to say.
		if (lastValue > 0 && value > lastValue)
		{
			return null;
		}

		final NavigableMap<Integer, Instruction> byValue = byValue();
		final Map.Entry<Integer, Instruction> entry = byValue.floorEntry(value);
		return entry == null ? null : entry.getValue();
	}

	/** The highest progress value this quest's steps describe. */
	public int getLastValue()
	{
		return lastValue;
	}

	private NavigableMap<Integer, Instruction> byValue()
	{
		NavigableMap<Integer, Instruction> local = byValue;
		if (local == null)
		{
			local = new TreeMap<>();
			for (Map.Entry<String, Instruction> entry : getSteps().entrySet())
			{
				try
				{
					local.put(Integer.parseInt(entry.getKey().trim()), entry.getValue());
				}
				catch (NumberFormatException ignored)
				{
					// Not a progress value, so nothing can be at it.
				}
			}
			byValue = local;
		}
		return local;
	}

	/** A branch's condition, in the shapes that can be answered exactly. */
	public static class Requirement
	{
		private List<List<Integer>> zone;
		private Need item;
		private VarCheck var;
		private Present here;
		private Integer open;
		private Shown widget;
		private List<Requirement> all;
		private List<Requirement> any;
		private Requirement not;
		private Memory memory;
		private Memory once;
		private Dialog dialog;
		/** In a private copy of an area, as most quest fights are. */
		private Boolean instance;
		private SkillCheck skill;
		private WeightCheck weight;
		private String strongest;

		public Memory getMemory() { return memory; }
		public Memory getOnce() { return once; }
		public Dialog getDialog() { return dialog; }

		/** Dependencies first, so observations are captured before branch selection. */
		public void visit(Consumer<Requirement> visitor)
		{
			if (not != null) { not.visit(visitor); }
			if (all != null) { for (Requirement part : all) { part.visit(visitor); } }
			if (any != null) { for (Requirement part : any) { part.visit(visitor); } }
			if (memory != null && memory.when != null) { memory.when.visit(visitor); }
			if (once != null && once.when != null) { once.when.visit(visitor); }
			visitor.accept(this);
		}

		/**
		 * Completion accepts only explicit state predicates, not transient scene, interface or negation
		 * fallbacks.
		 */
		public boolean isMilestoneCondition()
		{
			if (memory != null || once != null || dialog != null
				|| zone != null || item != null || here != null || open != null || widget != null
				|| not != null || strongest != null || instance != null || skill != null || weight != null
				|| (var != null ? 1 : 0) + (all != null ? 1 : 0) + (any != null ? 1 : 0) != 1)
			{
				return false;
			}
			if (var != null)
			{
				return var.isValid();
			}
			List<Requirement> parts = all == null ? any : all;
			return !parts.isEmpty() && parts.stream().allMatch(p -> p != null && p.isMilestoneCondition());
		}

		public boolean milestoneSatisfied(Vars vars)
		{
			return holds(null, Collections.emptyMap(), vars);
		}

		private boolean isPlain()
		{
			if (not != null) { return not.isPlain(); }
			if (all != null) { return all.stream().allMatch(Requirement::isPlain); }
			if (any != null) { return any.stream().allMatch(Requirement::isPlain); }
			return memory == null && once == null && dialog == null && strongest == null && here == null
				&& instance == null && skill == null && weight == null
				&& open == null && widget == null && item == null && (var != null || zone != null);
		}

		public boolean holds(WorldPoint at, Map<Integer, Integer> held, Vars vars)
		{
			if (memory != null) { return vars != null && vars.remembered(memory.key, memory.getValue(), true); }
			if (once != null) { return vars != null && vars.remembered(once.key, "true", false); }
			if (dialog != null) { return vars != null && vars.dialogSeen(dialog); }
			if (strongest != null) { return vars != null && strongest.equals(vars.strongest()); }
			// Quest Helper's LogicHelper: not(x) and nor(a, b) are its NOR, which is "none of these".
			if (not != null)
			{
				return !not.holds(at, held, vars);
			}
			if (all != null)
			{
				for (Requirement part : all)
				{
					if (!part.holds(at, held, vars))
					{
						return false;
					}
				}
				return true;
			}
			if (any != null)
			{
				for (Requirement part : any)
				{
					if (part.holds(at, held, vars))
					{
						return true;
					}
				}
				return false;
			}
			if (var != null)
			{
				return vars != null && var.holds(vars);
			}
			if (instance != null) { return vars != null && instance == vars.inInstance(); }
			if (skill != null) { return vars != null && vars.level(skill.name, skill.by) >= skill.level; }
			if (weight != null) { return vars != null && compare(vars.weight(), weight.op, weight.value); }
			if (here != null && here.how != null)
			{
				return vars != null && vars.npc(here.how, here.getIds(), here.getZone());
			}
			if (here != null)
			{
				return vars != null && vars.here(here.kind, here.getIds(), here.getZone());
			}
			if (open != null)
			{
				return vars != null && vars.interfaceOpen(open);
			}
			if (widget != null)
			{
				return vars != null && vars.widgetShows(widget);
			}
			if (item != null)
			{
				long carried = 0;
				for (Integer id : item.getIds())
				{
					if (item.worn) { carried += vars == null ? 0 : Math.max(0, vars.worn(id)); continue; }
					final Integer some = held == null ? null : held.get(id);
					carried += some == null ? 0 : Math.max(0, some);
					if (item.bank && vars != null) { carried += Math.max(0, vars.banked(id)); }
				}
				return carried >= item.getCount();
			}
			return zone != null && at != null && isInside(zone, at);
		}
	}

	private static boolean compare(int now, String op, int value)
	{
		switch (op == null ? "==" : op)
		{
			case ">": return now > value;
			case "<": return now < value;
			case "<=": return now <= value;
			case ">=": return now >= value;
			case "!=": return now != value;
			default: return now == value;
		}
	}

	/** Whether a level is high enough: "real", "now" with boosts and drains, or "best" of the two. */
	public static class SkillCheck
	{
		private String name;
		private int level;
		private String by;
	}

	/** The weight carried, in kilograms. */
	public static class WeightCheck
	{
		private int value;
		private String op;
	}

	private static boolean isInside(List<List<Integer>> boxes, WorldPoint at)
	{
		return boxes.stream().anyMatch(box -> box != null && box.size() >= 6
			&& box.get(0) <= at.getX() && at.getX() <= box.get(3)
			&& box.get(1) <= at.getY() && at.getY() <= box.get(4)
			&& box.get(2) <= at.getPlane() && at.getPlane() <= box.get(5));
	}

	public static class Memory
	{
		private String key;
		private String value;
		private Requirement when;
		public String getKey() { return key; }
		public String getValue() { return value == null ? "true" : value; }
		public Requirement getWhen() { return when; }
	}

	public static class Dialog
	{
		private String speaker;
		private List<String> text;
		private boolean active;
		/** Set for a game message instead of somebody talking: the boxes the player has to be in when it comes. */
		private List<List<Integer>> game;
		public boolean isActive() { return active; }
		public String key()
		{
			return String.valueOf(speaker) + "|" + active + "|" + String.join("|", text) + (game == null ? "" : "|" + game);
		}
		/** Whether this is the game message waited for, heard in the right place. */
		public boolean matchesGame(String message, WorldPoint at)
		{
			return game != null && at != null && message != null && text != null
				&& isInside(game, at) && text.stream().anyMatch(message::contains);
		}
		public boolean matches(String message, String playerName)
		{
			String talker = "@player".equals(speaker) ? playerName : speaker;
			if (game != null || message == null || (speaker != null && (talker == null || !message.contains(talker + "|")))) { return false; }
			return text != null && text.stream().anyMatch(message::contains);
		}
	}

	/** QH suppresses a fallback if any visible row contains a source exclusion. */
	public static class DialogueRule
	{
		private String text;
		private List<String> unless;

		public String getText() { return text; }

		public boolean allowed(List<String> visible)
		{
			if (text == null || text.isEmpty() || unless == null || unless.isEmpty())
			{
				return false;
			}
			for (String exclusion : unless)
			{
				if (exclusion == null || exclusion.isEmpty()) { return false; }
				for (String row : visible)
				{
					if (row != null && row.contains(exclusion)) { return false; }
				}
			}
			return true;
		}
	}

	/** Independent cyclic controls, with targets and IDs supplied by extracted data. */
	public static class WidgetPuzzle
	{
		private List<WidgetCycle> cycles;
		private int submit;

		public List<WidgetCycle> getCycles()
		{
			return cycles == null ? Collections.emptyList() : cycles;
		}

		public int getSubmit()
		{
			return submit;
		}
	}

	public static class WidgetCycle
	{
		private int varbit;
		private int target;
		private int size;
		private int left;
		private int right;

		public int getVarbit() { return varbit; }
		public int getLeft() { return left; }
		public int getRight() { return right; }

		/** -1 means invalid data/state; zero means solved, otherwise a widget ID. */
		public int button(int current)
		{
			if (size < 2 || size > 128 || target < 1 || target > size
				|| current < 0 || current > size || varbit < 0 || left <= 0 || right <= 0)
			{
				return -1;
			}
			if (current == target)
			{
				return 0;
			}
			// QH's cyclic solver chooses right on equal distances.
			return Math.floorMod(current - target, size) < Math.floorMod(target - current, size)
				? left : right;
		}

		public int distance(int current)
		{
			return button(current) < 0 ? -1 : Math.min(Math.floorMod(current - target, size),
				Math.floorMod(target - current, size));
		}
	}

	/** A row of dials showing a code, one letter each. */
	public static class CombinationLock
	{
		private int parent;
		private int submit;
		private int size;
		private List<Dial> cycles;

		/** The widget whose children are the arrows. */
		public int getParent() { return parent; }
		/** The Confirm button, marked once every dial is right. */
		public int getSubmit() { return submit; }
		/** How many letters a dial cycles through. */
		public int getSize() { return size; }

		public List<Dial> getCycles()
		{
			return cycles == null ? Collections.emptyList() : cycles;
		}

		public boolean isValid()
		{
			if (parent <= 0 || submit <= 0 || size < 2 || size > 128
				|| getCycles().isEmpty() || getCycles().size() > 8)
			{
				return false;
			}
			for (Dial dial : getCycles())
			{
				if (!dial.isValid(size))
				{
					return false;
				}
			}
			return true;
		}
	}

	/** One dial: where it is now, where it has to be, and the two arrows. */
	public static class Dial
	{
		private int varc;
		private int target;
		private int down;
		private int up;

		/** The client int holding this dial's current value. */
		public int getVarc() { return varc; }
		/** Child index of the down arrow on the lock widget. */
		public int getDown() { return down; }
		/** Child index of the up arrow. */
		public int getUp() { return up; }

		public boolean isValid(int size)
		{
			return varc >= 0 && down >= 0 && up >= 0 && down != up
				&& target >= 0 && target < size;
		}

		/** The arrow to click, or -1 when this dial is already right. */
		public int arrow(int current, int size)
		{
			if (current == target)
			{
				return -1;
			}
			return Math.floorMod(current - target, size) < Math.floorMod(target - current, size)
				? down : up;
		}

		/** How many clicks, by the shorter way round. */
		public int clicks(int current, int size)
		{
			return Math.min(Math.floorMod(current - target, size),
				Math.floorMod(target - current, size));
		}
	}

	/**
	 * Which style the player is best at, the way Quest Helper's CyrisusArmourSet works it out: Attack and
	 * Strength together against one and a half times Ranged, and the same of Magic.
	 */
	public static String strongest(int attack, int strength, int ranged, int magic)
	{
		final double melee = attack + strength;
		if (melee >= ranged * 1.5)
		{
			return melee >= magic * 1.5 ? "melee" : "magic";
		}
		return ranged > magic ? "ranged" : "magic";
	}

	/** A WidgetHighlight's component, child selection and filters. */
	public static class WidgetMark
	{
		/** The packed component id, written by the pipeline as "interface". */
		@SerializedName("interface")
		private int id;
		private Integer child;
		private boolean children;
		private Integer item;
		private Integer model;
		private Integer sprite;
		private String says;
		private String named;

		/** The packed interface id, as {@code Client.getWidget(int)} takes it. */
		public int getId()
		{
			return id;
		}

		/** One child to descend into first, or null. */
		public Integer getChild()
		{
			return child;
		}

		/** Whether to search this widget's children rather than only itself. */
		public boolean searchesChildren()
		{
			return children;
		}

		/** Whether a widget passes every filter this mark carries. */
		public boolean accepts(int itemId, int modelId, int spriteId, String text, String name)
		{
			// An emote has no name of its own on screen, only its picture.
			if (sprite != null && spriteId != sprite)
			{
				return false;
			}
			if (item != null && itemId != item)
			{
				return false;
			}
			if (model != null && modelId != model)
			{
				return false;
			}
			if (says != null && (text == null || !text.contains(says)))
			{
				return false;
			}
			return named == null
				|| (name != null && !name.isEmpty() && name.contains(named));
		}
	}

	/** What the plugin can ask the running game on a condition's behalf. */
	public interface Vars
	{
		default boolean remembered(String key, String value, boolean persistent) { return false; }
		default boolean dialogSeen(Dialog dialog) { return false; }
		default int banked(int itemId) { return 0; }
		default int worn(int itemId) { return 0; }
		default boolean inInstance() { return false; }
		default int level(String skill, String by) { return 0; }
		default int weight() { return 0; }
		/** Whether the game's arrow is over one of these, or one of them is after the player. */
		default boolean npc(String how, List<Integer> ids, List<List<Integer>> zone) { return false; }
		default String strongest() { return null; }
		int varbit(int id);

		int varplayer(int id);

		/** Whether one of these is in the loaded scene, inside the box if given. */
		default boolean here(String kind, List<Integer> ids, List<List<Integer>> zone)
		{
			return false;
		}

		/** Whether that interface is on screen. */
		default boolean interfaceOpen(int id)
		{
			return false;
		}

		/** Whether an interface is showing particular words. */
		default boolean widgetShows(Shown shown)
		{
			return false;
		}
	}

	/** Words an interface has to be showing. */
	public static class Shown
	{
		private int group;
		private int child;
		private Integer index;
		private List<String> text;
		private boolean children;
		/** A picture to look for instead of words. */
		private Integer model;
		private Integer sprite;

		public Integer getModel() { return model; }
		public Integer getSprite() { return sprite; }

		public int getGroup() { return group; }
		public int getChild() { return child; }
		/** The child of the child to read, or null for the widget itself. */
		public Integer getIndex() { return index; }
		public List<String> getText() { return text == null ? Collections.emptyList() : text; }
		/** Whether to search the widget's static children as well. */
		public boolean isChildren() { return children; }
	}

	/** Something Quest Helper expects to find in the loaded scene. */
	public static class Present
	{
		private String kind;
		private List<Integer> ids;
		private List<List<Integer>> zone;
		/** For an npc, "arrow" when the game points at it, "facing" when it is after the player. */
		private String how;

		public String getKind()
		{
			return kind;
		}

		public List<Integer> getIds()
		{
			return ids == null ? Collections.emptyList() : ids;
		}

		/** Boxes to look in, or empty for anywhere in the scene. */
		public List<List<Integer>> getZone()
		{
			return zone == null ? Collections.emptyList() : zone;
		}
	}

	/** A comparison against one of the game's own numbers. */
	public static class VarCheck
	{
		private String kind;
		private Integer id;
		private Integer value;
		private String op;
		private Integer bit;
		private Boolean set;

		private boolean isValid()
		{
			return ("varbit".equals(kind) || "varplayer".equals(kind)) && id != null && id >= 0
				&& (bit != null
					? bit >= 0 && bit <= 31 && value == null && op == null
					: value != null && set == null && (op == null
						|| java.util.Arrays.asList("==", "!=", ">", ">=", "<", "<=").contains(op)));
		}

		boolean holds(Vars vars)
		{
			if (id == null) { return false; }
			final int now = "varbit".equals(kind) ? vars.varbit(id) : vars.varplayer(id);
			if (bit != null)
			{
				final boolean isSet = ((now >> bit) & 1) == 1;
				return isSet == (set == null || set);
			}
			if (value == null)
			{
				return false;
			}
			return compare(now, op, value);
		}
	}

	/** One item a single step of a quest needs, with every id that would do. */
	public static class Need
	{
		private boolean bank;
		/** Only counts while it is worn. */
		private boolean worn;
		private String name;
		private int count;
		private List<Integer> ids;

		public String getName()
		{
			return name == null ? "" : name;
		}

		/** How many, at least one. */
		public int getCount()
		{
			return Math.max(1, count);
		}

		public List<Integer> getIds()
		{
			return ids == null ? Collections.emptyList() : ids;
		}
	}

	/** One item a quest's helper says to bring. */
	public static class Wanted
	{
		private String name;
		private int id;

		public String getName()
		{
			return name;
		}

		public int getId()
		{
			return id;
		}
	}

	/** What this quest asks the player to bring. */
	public List<Wanted> getItems()
	{
		return items == null ? Collections.emptyList() : items;
	}
}
