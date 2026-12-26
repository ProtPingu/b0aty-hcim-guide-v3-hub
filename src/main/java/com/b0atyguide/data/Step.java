// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Collections;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;

/** One line of the guide, and everything the pipeline could resolve about it. */
public class Step
{
	private String id;
	private int ordinal;
	private int depth;
	private String kind;
	private String text;
	private Integer inventorySlots;
	private Target target;
	private List<Seller> sellers;

	/** Everyone who sells what this step says to buy. */
	public List<Seller> getSellers()
	{
		return sellers == null ? Collections.emptyList() : sellers;
	}

	/** One shopkeeper, with the ids to outline and where the wiki puts them. */
	public static class Seller
	{
		private String name;
		private List<Integer> ids;
		private List<List<Integer>> points;

		public String getName()
		{
			return name == null ? "" : name;
		}

		public List<Integer> getIds()
		{
			return ids == null ? Collections.emptyList() : ids;
		}

		public List<List<Integer>> getPoints()
		{
			return points == null ? Collections.emptyList() : points;
		}

		/** Whether somebody of this name stands where this shopkeeper does. */
		public boolean isAt(String who, net.runelite.api.coords.WorldPoint at, int reach)
		{
			if (who == null || at == null || !getName().replaceAll("\\s*\\(.*\\)$", "")
				.equalsIgnoreCase(who.replace('\u00a0', ' ').trim()))
			{
				return false;
			}
			for (List<Integer> point : getPoints())
			{
				if (point != null && point.size() >= 3 && point.get(2) == at.getPlane()
					&& Math.max(Math.abs(point.get(0) - at.getX()), Math.abs(point.get(1) - at.getY())) <= reach)
				{
					return true;
				}
			}
			return false;
		}
	}

	/** Where the step's items lie on the ground, from the wiki's spawn table. */
	public List<Spawn> getSpawns()
	{
		return spawns == null ? Collections.emptyList() : spawns;
	}

	/** One item, the ids to outline, and every tile the wiki puts it on. */
	public static class Spawn
	{
		private String name;
		private List<Integer> ids;
		private List<List<Integer>> points;
		private List<String> places;

		public String getName()
		{
			return name == null ? "" : name;
		}

		public List<Integer> getIds()
		{
			return ids == null ? Collections.emptyList() : ids;
		}

		public List<List<Integer>> getPoints()
		{
			return points == null ? Collections.emptyList() : points;
		}

		/** Readable locations, in the same order as {@link #getPoints()}. */
		public List<String> getPlaces()
		{
			return places == null ? Collections.emptyList() : places;
		}
	}

	private List<Spawn> spawns;
	private Travel travel;

	/** The vehicle a travelling step means, or null. */
	public Travel getTravel()
	{
		return travel;
	}

	private static final int RING_NEAR = 100;
	private static final int RING_BY_CLOAK = 64;
	private static final int RING_ARRIVED = 40;
	private static final int RING_TILE = 10;
	private static final WorldPoint CLOAK_LANDS = new WorldPoint(2606, 3221, 0);
	private static final java.util.regex.Pattern CLOAK =
		java.util.regex.Pattern.compile("\\b(?:ardy|ardougne) (?:cloak|cape)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

	private transient Travel ring;
	private final transient Map<WorldPoint, Travel> ringAt = new HashMap<>();
	private final transient Set<WorldPoint> ringShut = new HashSet<>();

	/** Every ring there is as a way to where this step's code comes out, when it is known which that is. */
	void useRings(List<List<Integer>> rings)
	{
		if (fairyRing == null || travel != null || text == null || text.contains("POH")) { return; }
		// "Take Edgeville Fairy ring to CIR" has the rings for its target already.
		if (target != null && Target.KIND_OBJECT.equals(target.getKind()) && !target.getIds().isEmpty()) { return; }
		final List<List<Integer>> to = getDestination() != null && !getDestination().isAmbiguous()
			? getDestination().getPoints() : Collections.emptyList();
		final List<WorldPoint> lands = getDoneWhenPlaces();
		final WorldPoint out = !to.isEmpty() && to.get(0).size() == 3
			? new WorldPoint(to.get(0).get(0), to.get(0).get(1), to.get(0).get(2))
			: lands.isEmpty() ? null : lands.get(0);
		if (out == null) { return; }
		final Travel by = new Travel();
		by.place = fairyRing;
		by.kind = "fairy_rings";
		by.departures = new ArrayList<>();
		for (List<Integer> one : rings)
		{
			final Travel.Departure from = new Travel.Departure();
			from.id = one.get(0);
			from.origin = one.subList(1, 4);
			if (from.point().getPlane() == out.getPlane() && from.point().distanceTo2D(out) <= RING_TILE)
			{
				by.destination = from.origin;
			}
			else { by.departures.add(from); }
		}
		if (by.destination != null) { ring = by; }
	}

	/** The ring to walk to from here, as a vehicle; null where the player is there, or nowhere near one. */
	public Travel getRingFrom(WorldPoint at)
	{
		if (ring == null || at == null || !com.b0atyguide.path.WaysOut.outside(at)) { return null; }
		final WorldPoint out = new WorldPoint(ring.destination.get(0), ring.destination.get(1), ring.destination.get(2));
		Travel.Departure best = null;
		for (Travel.Departure one : ring.departures)
		{
			if (one.point().getPlane() == at.getPlane() && !ringShut.contains(one.point())
				&& (best == null || one.point().distanceTo2D(at) < best.point().distanceTo2D(at))) { best = one; }
		}
		if (best == null) { return null; }
		final Travel.Departure chosen = best;
		final WorldPoint nearest = best.point();
		if (out.distanceTo2D(at) <= ringArrived(out)) { return null; }
		// With a cloak to use first, only once it has been used.
		final boolean cloak = CLOAK.matcher(text).find();
		if (nearest.distanceTo2D(at) > (cloak ? RING_BY_CLOAK : RING_NEAR)
			|| cloak && nearest.distanceTo2D(CLOAK_LANDS) > RING_BY_CLOAK) { return null; }
		return ringAt.computeIfAbsent(nearest, any ->
		{
			final Travel by = new Travel();
			by.place = ring.place;
			by.kind = ring.kind;
			by.destination = ring.destination;
			by.departures = new ArrayList<>();
			ring.departures.stream().filter(one -> one.point().equals(chosen.point())).forEach(by.departures::add);
			return by;
		});
	}

	private int ringArrived(WorldPoint out)
	{
		int reach = RING_ARRIVED;
		for (Travel.Departure one : ring.departures)
		{
			final int away = one.point().getPlane() == out.getPlane() ? one.point().distanceTo2D(out) : Integer.MAX_VALUE;
			if (away > RING_TILE) { reach = Math.min(reach, away / 2); }
		}
		return reach;
	}

	/** The one in Ardougne zoo is in with the unicorns: a ring nobody can walk to is left for the next nearest. */
	public void shutRing(WorldPoint at) { ringShut.add(at); }

	/** The same, wherever the player is; for a test. */
	public Travel getRingFromAnywhere() { return ring; }

	/** Whether a ring may have to be led to, now or further on. */
	public boolean isByRing() { return ring != null; }

	private List<List<Integer>> stops;
	private transient int stopsDone;

	/** The places of a step that has several, in the order the guide has them; empty where any will do. */
	public List<List<Integer>> getStops() { return stops == null ? Collections.emptyList() : stops; }

	public void setStopsDone(int done) { stopsDone = done; }

	/** The one of them that is next, or null. */
	public WorldPoint getStop()
	{
		if (getStops().isEmpty()) { return null; }
		final List<Integer> at = stops.get(Math.max(0, Math.min(stopsDone, stops.size() - 1)));
		return new WorldPoint(at.get(0), at.get(1), at.get(2));
	}

	/** A destination with independently identified departure vehicles. */
	public static class Travel
	{
		private String place;
		private String kind;
		private int id;
		private String action;
		private List<List<Integer>> origins;
		private List<Integer> destination;
		private List<Departure> departures;

		public List<Departure> getDepartures()
		{
			if (departures != null) { return departures; }
			// Compatibility with already-shipped data; new builds retain each ID.
			List<Departure> legacy = new ArrayList<>();
			if (origins != null && id > 0)
			{
				for (List<Integer> origin : origins)
				{
					Departure d = new Departure();
					d.id = id; d.origin = origin; d.action = action;
					legacy.add(d);
				}
			}
			return legacy;
		}

		public List<Integer> getIds()
		{
			List<Integer> ids = new ArrayList<>();
			for (Departure d : getDepartures()) { if (!ids.contains(d.id)) { ids.add(d.id); } }
			return ids;
		}

		public WorldPoint nearestOrigin(WorldPoint from)
		{
			if (from == null) { return null; }
			WorldPoint best = null;
			int distance = Integer.MAX_VALUE;
			for (Departure d : getDepartures())
			{
				WorldPoint point = d.point();
				if (point != null && point.getPlane() == from.getPlane()
					&& point.distanceTo2D(from) < distance)
				{
					best = point; distance = point.distanceTo2D(from);
				}
			}
			return best;
		}

		/** The source's arrival tile, not a town-centre marker. */
		public boolean atArrival(WorldPoint at)
		{
			if (at == null || destination == null || destination.size() != 3) { return false; }
			WorldPoint arrival = new WorldPoint(destination.get(0), destination.get(1), destination.get(2));
			return arrival.getPlane() == at.getPlane() && arrival.distanceTo2D(at) <= 8;
		}

		public boolean matchesDeparture(int entityId, WorldPoint point, int range)
		{
			if (point == null) { return false; }
			for (Departure d : getDepartures())
			{
				WorldPoint origin = d.point();
				if (d.id == entityId && origin != null && origin.getPlane() == point.getPlane()
					&& origin.distanceTo2D(point) <= range) { return true; }
			}
			return false;
		}

		public static class Departure
		{
			private int id;
			private String action;
			private List<Integer> origin;
			public int getId() { return id; }
			public String getAction() { return action; }
			private WorldPoint point()
			{
				return origin == null || origin.size() != 3 ? null
					: new WorldPoint(origin.get(0), origin.get(1), origin.get(2));
			}
		}

		/** Where the guide said it was going. */
		public String getPlace()
		{
			return place == null ? "" : place;
		}

		/** "boats", "minecarts", "magic_carpets" -- which table this came from. */
		public String getKind()
		{
			return kind == null ? "" : kind;
		}

		/** The npc or object to click. */
		public int getId()
		{
			return id;
		}

		/** "Rimmington Captain Barnaby": where it goes, and who takes you. */
		public String getAction()
		{
			return action == null ? "" : action;
		}

		/** Every place this vehicle can be boarded for that destination. */
		public List<List<Integer>> getOrigins()
		{
			List<List<Integer>> points = new ArrayList<>();
			for (Departure d : getDepartures()) { if (d.point() != null) { points.add(d.origin); } }
			return points;
		}

		public List<Integer> getDestination()
		{
			return destination == null ? Collections.emptyList() : destination;
		}
	}
	private Completion completion;
	private Approach approach;
	private String questHelper;
	private String diaryTask;
	private boolean questStep;
	private String questContext;
	private String questSideTaskOf;
	private Integer questSideTaskFrom;
	private QuestUses questSideTaskUses;

	public String getQuestSideTaskOf() { return questSideTaskOf; }
	public Integer getQuestSideTaskFrom() { return questSideTaskFrom; }

	/** What the quest itself uses up of this errand's items, or null. */
	public QuestUses getQuestSideTaskUses() { return questSideTaskUses; }

	/** So many of them, until the quest has come to this stage. */
	public static class QuestUses
	{
		private int count;
		private int until;

		public int before(int questValue) { return questValue < until ? count : 0; }
	}
	private boolean advice;

	/** Whether the step is telling the player something rather than asking. */
	public boolean isAdvice()
	{
		return advice;
	}

	private String course;

	public String getCourse() { return course; }

	private String tip;

	/** Whether there is nothing here to wait for, so that it ticks itself. */
	public boolean isTip() { return tip != null; }

	public boolean isTipAbove() { return "above".equals(tip) || "both".equals(tip); }

	public boolean isTipBelow() { return "below".equals(tip) || "both".equals(tip); }

	/** The quest this step is being done <em>inside</em>, or null. */
	public String getQuestContext()
	{
		return questContext;
	}

	private QuestLead questLead;

	/** How long the quest this step is inside goes before the step's own thing, or null. */
	public QuestLead getQuestLead() { return questLead; }

	/** The stretch of a step in which its {@link #getQuestContext() quest} is what to follow. */
	public static class QuestLead
	{
		private List<QuestHelperSteps.Need> after;
		private Integer until;
		private List<QuestHelperSteps.Need> untilHave;

		public Integer getUntil() { return until; }

		/** Whether it ever ends: one that does not would hide the step's own thing for good. */
		public boolean isBounded() { return until != null && until > 0 || !needs(untilHave).isEmpty(); }

		public boolean leads(int questValue, Map<Integer, Integer> carried)
		{
			return holds(after, carried)
				&& (until == null || questValue < until)
				&& (needs(untilHave).isEmpty() || !holds(untilHave, carried));
		}

		private static List<QuestHelperSteps.Need> needs(List<QuestHelperSteps.Need> of)
		{
			return of == null ? Collections.emptyList() : of;
		}

		private static boolean holds(List<QuestHelperSteps.Need> wanted, Map<Integer, Integer> carried)
		{
			return needs(wanted).stream().allMatch(need -> need.getIds().stream()
				.mapToInt(id -> carried.getOrDefault(id, 0)).sum() >= need.getCount());
		}
	}
	private Integer questDoneAt;
	private Integer questDoneAtPanel;
	private boolean questCompletes;
	private List<String> questFinish;
	/** Their helpers, in the same order, where there is more than one. */
	private List<String> questHelpers;
	private transient String questHelperNow;
	private boolean questFinishManual;
	private String questPart;
	private List<QuestHelperSteps.Need> questStopItems;
	private boolean questStopUnresolved;
	private boolean questFollow;
	private boolean questStartOnly;
	private Integer questStopValue;
	private QuestHelperSteps.Requirement questStopCondition;

	public QuestHelperSteps.Requirement getQuestStopCondition()
	{
		return questStopCondition;
	}

	/** Source-verified quest state, unlike a boundary inferred from a later visit. */
	public Integer getQuestStopValue()
	{
		return questStopValue;
	}

	/** A macro quest instruction, not a single named NPC/object errand. */
	public boolean isQuestFollow()
	{
		return questFollow;
	}

	private transient boolean diaryRoute;
	private transient boolean byDiary;

	/** Whether its diary task knows the way there, hop by hop: the boat, the cave, and then the thing itself. */
	public boolean isDiaryRoute() { return diaryRoute; }

	void setDiaryRoute(boolean known) { diaryRoute = known; }

	/** Whether to go by the diary task's next hop just now, there being no walk to the thing itself. */
	public boolean isByDiary() { return byDiary; }

	public void setByDiary(boolean on) { byDiary = on; }

	/** A diary task to do in passing, whatever quest is under way around it. */
	public boolean isDiaryErrand()
	{
		return diaryTask != null && !questStep && questLead == null;
	}

	/** Quest coordinates only own navigation when the guide has not named its own entity. */
	public QuestHelperSteps.Instruction navigationInstruction(QuestHelperSteps.Instruction instruction)
	{
		// A journey is the step itself, told part by part, so its last stop never outranks it.
		if (instruction == null || target == null || target.getIds().isEmpty() || questFollow
			|| questLead != null || journey != null)
		{
			return instruction;
		}
		if (byDiary && !instruction.getPoint().isEmpty()) { return instruction; }
		// Matching authoritative IDs let the quest refine a generic chest to its exact chest.
		if (target.getKind() != null && target.getKind().equals(instruction.getKind()))
		{
			for (Integer id : instruction.getIds())
			{
				if (target.getIds().contains(id)) { return instruction; }
			}
		}
		// Somebody the guide knows no place for, like the Mage of Zamorak: the quest does.
		if (Target.KIND_NPC.equals(target.getKind()) && target.getPoints().isEmpty() && getDestination() == null
			&& instruction.getPoint() != null && !instruction.getPoint().isEmpty())
		{
			return instruction;
		}
		// "Go back to the fishing platform and fish a Shrimp" names the shrimp and no place at all; the diary task
		// it is for knows the spot.
		if (isDiaryErrand() && target.getPoints().isEmpty()
			&& getDestination() == null && getSpawns().isEmpty() && getSellers().isEmpty() && travel == null
			&& inventoryAction == null && instruction.getPoint() != null && !instruction.getPoint().isEmpty())
		{
			return instruction;
		}
		return null;
	}

	/** The guide asks only to start; the mapped first progress value proves it. */
	public boolean isQuestStartOnly()
	{
		return questStartOnly;
	}

	/** An explicit guide milestone, resolved against this quest's item IDs. */
	public List<QuestHelperSteps.Need> getQuestStopItems()
	{
		return questStopItems == null ? Collections.emptyList() : questStopItems;
	}

	/** A stated goal which must not be guessed from a coarse progress change. */
	public boolean isQuestStopUnresolved()
	{
		return questStopUnresolved;
	}

	/** The step of Quest Helper's own list at which this guide step hands over. */
	public Integer getQuestDoneAtPanel()
	{
		return questDoneAtPanel;
	}

	/** The quest progress value that finishes this step, or null. */
	public Integer getQuestDoneAt()
	{
		return questDoneAt;
	}

	/** Whether this is the guide's last step for its quest. */
	public boolean isQuestCompletes()
	{
		return questCompletes;
	}
	private boolean acquires;
	private boolean collects;
	private boolean completionManual;
	private InventoryAction inventoryAction;
	private List<ItemRef> usesUp;
	private List<ItemRef> drops;
	private List<ItemRef> sells;
	private List<ItemRef> pickUps;
	private ItemGoal itemGoal;
	private BankPlan bankPlan;
	private List<ItemRef> putOn;
	private List<Bring> bring;
	private String minigame;
	private String fairyRing;
	private QuestHelperSteps.Instruction journey;
	private List<Quiz> quiz;
	private List<Make> makes;
	private List<Integer> buttons;
	private boolean slayerTask;
	private boolean risky;
	private List<Level> levels;
	private DoneWhen doneWhen;
	private List<SetupPart> setup;

	private transient volatile SetupPart setupNow;
	private boolean withdraw;
	private List<Integer> arrivesAt;
	private List<List<Integer>> arrivesAlso;
	private boolean depositsAll;
	private boolean banking;
	private Teleport teleport;
	private Spell spell;
	private Destination destination;
	private List<ItemRef> items;
	private List<Tag> tags;
	private List<List<Integer>> dialogue;
	private List<String> answers;
	private List<String> videoIds;
	private List<String> urls;

	public String getId()
	{
		return id;
	}

	public int getOrdinal()
	{
		return ordinal;
	}

	/** Renumber this step so it follows the ones before it in its new section. */
	void renumber(int position)
	{
		ordinal = position;
	}

	/** 1 for a top-level step, 2 or 3 for the guide's nested sub-steps. */
	public int getDepth()
	{
		return depth < 1 ? 1 : depth;
	}

	public String getKind()
	{
		return kind;
	}

	public String getText()
	{
		return text == null ? "" : text;
	}

	public Integer getInventorySlots()
	{
		return inventorySlots;
	}

	public Target getTarget()
	{
		final SetupPart now = setupNow;
		return now != null && now.getNpc() != null ? now.getNpc() : target;
	}

	/** The spellbook entry to cast, or null. */
	public Spell getSpell()
	{
		return spell;
	}

	/** How the step says to travel, or null. */
	public Teleport getTeleport()
	{
		return teleport;
	}

	/** Whether this step sends the player to a bank. */
	public boolean isBanking()
	{
		final SetupPart now = setupNow;
		return banking || now != null && now.isAtBank();
	}

	private static final java.util.regex.Pattern BUYING =
		java.util.regex.Pattern.compile("\\b(?:buy|purchase)\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

	/** Whether the step is about buying, where a pack or a note is as good as the thing itself. */
	public boolean isBuying()
	{
		return !withdraw && text != null && BUYING.matcher(text).find();
	}

	/** "Trade Oronwen 2x Red, Yellow, Blue, Green dye": buying, without the word for it. */
	public boolean isTrading()
	{
		return text != null && text.startsWith("Trade ") && doneWhen != null
			&& !doneWhen.getHave().isEmpty() && doneWhen.getTalk().isEmpty();
	}

	/** Whether any of it is done at a bank, whichever words the guide has for that. */
	public boolean isAtBank()
	{
		return isBanking() || withdraw || depositsAll || bankPlan != null
			|| itemGoal != null && (itemGoal.isDeposit() || itemGoal.isEmpty());
	}

	/** Whether this step empties the inventory, ending every carried assumption. */
	public boolean isDepositsAll()
	{
		return depositsAll;
	}

	/** Where the player has to be for this step to be done, or null. */
	public WorldPoint getArrivesAt()
	{
		return arrivesAt == null || arrivesAt.size() < 3
			? null
			: new WorldPoint(arrivesAt.get(0), arrivesAt.get(1), arrivesAt.get(2));
	}

	/** Every tile that counts as having arrived; empty when arriving is not the step. */
	public List<WorldPoint> getArrivals()
	{
		final WorldPoint main = getArrivesAt();
		if (main == null) { return Collections.emptyList(); }
		final List<WorldPoint> all = new ArrayList<>();
		all.add(main);
		if (arrivesAlso != null)
		{
			for (List<Integer> p : arrivesAlso) { all.add(new WorldPoint(p.get(0), p.get(1), p.get(2))); }
		}
		return all;
	}

	/** Whether this step is the trip to the bank. */
	public boolean isWithdraw()
	{
		return withdraw;
	}

	/** Whether this step is finished by ending up holding its items. */
	public boolean isCompletionManual() { return completionManual; }

	/** Handed out by the step itself, which is not done until they are used: a diary's lamp. */
	public List<ItemRef> getUsesUp() { return usesUp == null ? Collections.emptyList() : usesUp; }

	public InventoryAction getInventoryAction() { return inventoryAction; }

	/** Whether a hardcore can die on it, so what is in the bag is worth a look first. */
	public boolean isRisky() { return risky; }

	/** What the quests it finishes ask for. */
	public List<Level> getLevels() { return levels == null ? Collections.emptyList() : levels; }

	/** A level a quest cannot be done without. */
	public static final class Level
	{
		private String skill;
		private int level;
		private boolean boost;
		private String quest;

		public String getSkill() { return skill; }

		public int getLevel() { return level; }

		/** Whether a boost to it will do. */
		public boolean isBoost() { return boost; }

		public String getQuest() { return quest; }
	}

	/** Drops to mark on the ground that the sentence does not name outright, as in "Kill a cow & take everything". */
	public List<ItemRef> getPickUps()
	{
		return pickUps == null ? Collections.emptyList() : pickUps;
	}

	/** Who has to die for it, where the step points at something else: the Barrows brothers behind their doors. */
	public List<String> getToKill()
	{
		if (doneWhen == null || doneWhen.getKill() == null) { return Collections.emptyList(); }
		final List<String> names = doneWhen.getKill().getNames();
		return target != null && Target.KIND_NPC.equals(target.getKind()) && target.getNames().stream()
			.anyMatch(name -> names.stream().anyMatch(name::equalsIgnoreCase)) ? Collections.emptyList() : names;
	}

	/** What has to be put on for this step to be done. */
	public List<ItemRef> getWears()
	{
		return doneWhen == null ? Collections.emptyList() : doneWhen.getWear();
	}

	/** What the step says to drop, ringed in the inventory while it is carried. */
	public List<ItemRef> getDrops()
	{
		return drops == null ? Collections.emptyList() : drops;
	}

	/** RuneLite Quest constants the game must report complete before this step is over. */
	public List<String> getQuestFinish()
	{
		return questFinish == null ? Collections.emptyList() : questFinish;
	}

	/** The step asks for more than the quest, and nothing can check the rest. */
	public boolean isQuestFinishManual() { return questFinishManual; }

	/** The quest this step does a part of, finished by a later step; or null. */
	public String getQuestPart() { return questPart; }

	/** What carrying, or no longer carrying, proves the step done; or null. */
	public ItemGoal getItemGoal() { return itemGoal; }

	/** What this trip to the bank takes out and puts away, or null. */
	public BankPlan getBankPlan() { return bankPlan; }

	/** What has to be on the player here although the guide does not say so. */
	/** What the withdraw list has for wearing, not carrying: an air staff in the bag gives no runes. */
	public List<ItemRef> getPutOn() { return putOn == null ? Collections.emptyList() : putOn; }

	public List<Bring> getBring() { return bring == null ? Collections.emptyList() : bring; }

	/** The one to pick in the Minigame Teleport menu, by the menu's own name for it, or null. */
	public String getMinigame() { return minigame; }

	/** The code of the ring the step says to take, "CKS", or null. */
	public String getFairyRing() { return fairyRing; }

	/** Where the step is over once the player stands there. */
	public List<WorldPoint> getDoneWhenPlaces()
	{
		return doneWhen == null ? Collections.emptyList() : doneWhen.getPlaces();
	}

	/** What to do next by where the player stands, on a step that is several journeys in one; or null. */
	public QuestHelperSteps.Instruction getJourney() { return journey; }

	/** The questions this step will be asked, with their answers. */
	public List<Quiz> getQuiz() { return quiz == null ? Collections.emptyList() : quiz; }

	/** What to pick in a make menu, besides what finishes the step. */
	public List<Make> getMakes() { return makes == null ? Collections.emptyList() : makes; }

	/** Buttons of the game's own menus the step is about, by component: a room to build, a setting. */
	public List<Integer> getButtons() { return buttons == null ? Collections.emptyList() : buttons; }

	/** Whether the step is to work on whatever Slayer task the player has. */
	public boolean isSlayerTask() { return slayerTask; }

	/** What the game shows once this step is done, or null when nothing else says. */
	public DoneWhen getDoneWhen() { return doneWhen; }

	/** The things this step sets up, in order. */
	public List<SetupPart> getSetup() { return setup == null ? Collections.emptyList() : setup; }

	public SetupPart getSetupNow() { return setupNow; }

	public void setSetupNow(SetupPart part) { setupNow = part; }

	/** What the step says to sell, ringed the same way. */
	public List<ItemRef> getSells()
	{
		return sells == null ? Collections.emptyList() : sells;
	}

	public boolean isCollects() { return collects; }

	public boolean isAcquires()
	{
		return acquires;
	}

	/** Key into {@link Guide#getQuestHelpers()}, or null. */
	public String getQuestHelper()
	{
		return questHelperNow == null ? questHelper : questHelperNow;
	}

	/** Which quest a step that finishes several is on: the first the game does not call finished. */
	public void followQuest(java.util.function.Predicate<String> finished)
	{
		if (questHelpers == null) { return; }
		for (int i = 0; i < questHelpers.size(); i++)
		{
			if (finished.test(getQuestFinish().get(i))) { continue; }
			questHelperNow = questHelpers.get(i);
			return;
		}
	}

	/** Whether this step <em>is</em> the quest being done, not a quest mentioned. */
	public boolean isQuestStep()
	{
		return questStep;
	}

	/** Key into {@link Guide#getDiaryTasks()}, or null. */
	public String getDiaryTask()
	{
		return diaryTask;
	}

	/** How to reach a target on another floor, or null. */
	/**
	 * Where on the map the step's own thing is: its target, or for something to pick up with no place of its
	 * own, where that lies.
	 */
	public List<List<Integer>> getPlaces()
	{
		if (target != null && !target.getPoints().isEmpty()) { return target.getPoints(); }
		if (!isCollects()) { return Collections.emptyList(); }
		final List<List<Integer>> lying = new ArrayList<>();
		for (Spawn spawn : getSpawns()) { lying.addAll(spawn.getPoints()); }
		return lying;
	}

	public Approach getApproach()
	{
		return approach;
	}

	/** A completion the client can verify, or null for the great majority. */
	public Completion getCompletion()
	{
		return completion;
	}

	public Destination getDestination()
	{
		return destination;
	}

	public List<ItemRef> getItems()
	{
		return items == null ? Collections.emptyList() : items;
	}

	public List<Tag> getTags()
	{
		return tags == null ? Collections.emptyList() : tags;
	}

	/** What to answer, in the game's own words, where the options move about too much to number. */
	public List<String> getAnswers()
	{
		return answers == null ? Collections.emptyList() : answers;
	}

	public List<List<Integer>> getDialogue()
	{
		return dialogue == null ? Collections.emptyList() : dialogue;
	}

	public List<String> getVideoIds()
	{
		return videoIds == null ? Collections.emptyList() : videoIds;
	}

	public List<String> getUrls()
	{
		return urls == null ? Collections.emptyList() : urls;
	}

	/** A quest whose completion the client can actually verify, or null. */
	public Tag getVerifiableQuest()
	{
		for (Tag tag : getTags())
		{
			if (tag.getConstant() != null)
			{
				return tag;
			}
		}
		return null;
	}
}
