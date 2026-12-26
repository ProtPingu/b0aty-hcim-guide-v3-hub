// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Target;
import com.b0atyguide.path.RealPoint;
import com.b0atyguide.path.TransformState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.client.callback.ClientThread;

/** Finds the current step's target among the things actually loaded around the player. */
@Singleton
public class SceneTracker
{
	private static final int NEAR = 25;

	private static final int ROAM = 48;

	private static final int BESIDE = 15;

	private static final int SAME_NAME = 64;

	private static final int FAR = 50;

	@Inject
	private Client client;

	@Inject
	private GroundItemTracker groundItems;

	@Inject
	private ClientThread clientThread;

	@Inject
	private SearchedObjects searched;

	private final List<NPC> npcs = new ArrayList<>();
	private final List<TileObject> objects = new ArrayList<>();
	private final TransformState transforms = new TransformState();
	private boolean objectsDirty;

	private Step step;
	private String sectionLabel;
	private List<String> wantedNames = Collections.emptyList();
	private Set<Integer> wantedIds = Collections.emptySet();
	private QuestHelperSteps.Instruction instruction;

	private List<Step.Seller> wantedSellers = Collections.emptyList();
	private Set<String> namesakes = Collections.emptySet();
	private Set<String> toKill = Collections.emptySet();
	private boolean wantNpc;
	private boolean wantObject;

	private List<WorldPoint> wantedAt = Collections.emptyList();

	private boolean spread;

	private String source = "nothing";

	private boolean exactly;

	private boolean onTile;
	private Step.Travel activeTravel;
	private boolean travelArrived;
	private WorldPoint lastTravelAt;

	/** Point the tracker at a step. */
	public void setStep(Step step, String sectionLabel)
	{
		setStep(step, sectionLabel, null);
	}

	/** Point the tracker at a step, and at what Quest Helper says to do right now. */
	public void setStep(Step step, String sectionLabel,
		QuestHelperSteps.Instruction instruction)
	{
		// All of it on the client thread, because that is where all of it is read.
		onClientThread(() -> apply(step, sectionLabel, instruction));
	}

	private void onClientThread(Runnable work)
	{
		if (clientThread == null)
		{
			work.run();
			return;
		}
		clientThread.invokeLater(work);
	}

	private void apply(Step step, String sectionLabel,
		QuestHelperSteps.Instruction instruction)
	{
		if (this.step != step)
		{
			travelArrived = false;
			lastTravelAt = null;
		}
		this.step = step;
		this.sectionLabel = sectionLabel;
		this.instruction = instruction;
		activeTravel = step == null || travelArrived ? null : wayThere(step,
			client == null || client.getLocalPlayer() == null ? lastTravelAt
				: RealPoint.of(client, client.getLocalPlayer()));
		if (activeTravel != null && client != null
			&& activeTravel.atArrival(RealPoint.of(client, client.getLocalPlayer())))
		{
			travelArrived = true;
			activeTravel = null;
		}
		instruction = getNavigationInstruction();

		final Target target = step == null ? null : step.getTarget();
		final boolean usable = target != null && target.isHighlightable();
		// An instruction with no id still speaks if it names a tile and says the thing is scenery.
		final QuestHelperSteps.Instruction navigation = step == null ? null : step.navigationInstruction(instruction);
		if (navigation != null && navigation.isInventoryOnly())
		{
			clearMatches();
			return;
		}
		final boolean hasInstruction = instruction != null
			&& (!instruction.getIds().isEmpty()
				|| (instruction.isObject() && !instruction.getPoint().isEmpty()));
		final List<Step.Seller> sellers = step == null
			? Collections.emptyList() : step.getSellers();
		final Step.Travel travel = activeTravel;

		final List<String> victims = step == null || travel != null || step.isQuestStep() ? Collections.emptyList() : step.getToKill();
		if (!usable && !hasInstruction && sellers.isEmpty() && travel == null && victims.isEmpty())
		{
			// Keep the step.
			clearMatches();
			return;
		}

		// Which of the two is speaking about a thing, and which about a region.
		final boolean milestone = step != null && step.isQuestStep() && step.isQuestFollow();
		final boolean specific = usable && !target.getIds().isEmpty()
			&& step.navigationInstruction(instruction) == null;
		if (hasInstruction && !specific)
		{
			source = "quest helper";
			wantedNames = Collections.emptyList();
			wantedIds = new HashSet<>(instruction.getIds());
			wantNpc = instruction.isNpc();
			wantObject = instruction.isObject();
			spread = instruction.isSpread();

			final WorldPoint here = pointOf(instruction.getPoint());
			wantedAt = here == null
				? Collections.emptyList() : Collections.singletonList(here);
			// Its coordinate is the tile, so nothing near it means none of these is the one.
			exactly = here != null;
			// No id to match, so the tile is the whole of the match.
			onTile = wantedIds.isEmpty() && here != null;
		}
		else
		{
			source = usable ? "the guide's own target" : "nothing";
			onTile = false;
			wantedNames = usable ? target.getNames() : Collections.emptyList();
			wantedIds = new HashSet<>(usable ? target.getIds() : Collections.emptyList());
			wantNpc = usable && Target.KIND_NPC.equals(target.getKind());
			wantObject = usable && Target.KIND_OBJECT.equals(target.getKind());
			wantedAt = usable ? points(target.getPoints()) : Collections.emptyList();
			// A name the wiki maps in several places is several places, not one.
			spread = usable && target.getPoints().size() > 1;
			exactly = false;

			// "Take the boat to Rimmington" names a place and nothing else.
			if (travel != null)
			{
				source = "the way there";
				activeTravel = travel;
				wantedIds = new HashSet<>(travel.getIds());
				wantNpc = true;
				wantObject = true;
				// Several docks sail to the same island; the nearest is the one the player is standing at.
				wantedAt = points(travel.getOrigins());
				spread = false;
				// All departures are candidates, not simultaneous destinations.
				if (client != null)
				{
					final WorldPoint nearest = travel.nearestOrigin(RealPoint.of(client, client.getLocalPlayer()));
					wantedAt = nearest == null ? Collections.emptyList() : Collections.singletonList(nearest);
				}
			}
		}

		wantedSellers = Collections.emptyList();
		namesakes = client != null && wantNpc && activeTravel == null && !wantedAt.isEmpty()
			? namesOf(wantedIds) : Collections.emptySet();
		// Whoever sells what the step says to buy.
		if (!sellers.isEmpty() && !usable && !hasInstruction && travel == null)
		{
			source = "shopkeepers who sell it";
			wantedSellers = sellers;
			for (Step.Seller seller : sellers)
			{
				wantedIds.addAll(seller.getIds());
			}
			wantNpc = true;
			// Not narrowed to a coordinate: the shops are all over the world and the one that matters is the one
			// in the room.
			wantedAt = Collections.emptyList();
			spread = false;
		}

		toKill = new HashSet<>();
		victims.forEach(name -> toKill.add(normalise(name)));
		if (!toKill.isEmpty()) { wantNpc = true; }

		npcs.clear();
		objects.clear();
		if (client != null)
		{
			rescan();
		}
	}

	/** The Quest Helper instruction in force, or null. */
	public QuestHelperSteps.Instruction getInstruction()
	{
		return instruction;
	}

	/** The navigation subset; the full instruction remains available to dialogue. */
	public QuestHelperSteps.Instruction getNavigationInstruction()
	{
		return step == null || activeTravel != null ? null : step.navigationInstruction(instruction);
	}

	public Step.Travel getActiveTravel()
	{
		return activeTravel;
	}

	/** Navigation phase only: arriving never checks off a compound guide step. */
	public void updateTravel(WorldPoint at)
	{
		final boolean byRing = step != null && step.isByRing() && !travelArrived;
		if (activeTravel == null && !byRing || at == null || at.equals(lastTravelAt)) { return; }
		lastTravelAt = at;
		// Out of reach of every ring there is no vehicle yet, and one may come into reach with this very step.
		final Step.Travel by = activeTravel != null ? activeTravel : step.getRingFromAnywhere();
		if (by.atArrival(at)) { travelArrived = true; }
		else if (activeTravel == null && wayThere(step, at) == null) { return; }
		apply(step, sectionLabel, instruction);
	}

	/** Go by the diary task's next hop, or by the step's own thing. */
	public boolean followDiary(boolean on)
	{
		if (step == null || !step.isDiaryRoute() || step.isByDiary() == on) { return false; }
		step.setByDiary(on);
		apply(step, sectionLabel, instruction);
		return true;
	}

	/** The way there was found to be no way: choose another without waiting for the player to move. */
	public void lookAgain() { lastTravelAt = null; }

	private static Step.Travel wayThere(Step step, WorldPoint at)
	{
		return step.getTravel() != null ? step.getTravel() : step.getRingFrom(at);
	}

	public void clear()
	{
		onClientThread(() ->
		{
			step = null;
			sectionLabel = null;
			instruction = null;
			activeTravel = null;
			travelArrived = false;
			lastTravelAt = null;
			clearMatches();
		});
	}

	private void clearMatches()
	{
		transforms.clear();
		objectsDirty = false;
		wantedNames = Collections.emptyList();
		wantedSellers = Collections.emptyList();
		namesakes = Collections.emptySet();
		toKill = Collections.emptySet();
		wantedIds = Collections.emptySet();
		wantedAt = Collections.emptyList();
		spread = false;
		exactly = false;
		onTile = false;
		source = "nothing";
		wantNpc = false;
		wantObject = false;
		npcs.clear();
		objects.clear();
	}

	/** Whether there is anything in the scene worth looking for. */
	public boolean isTracking()
	{
		// Or a tile, when that is all Quest Helper gave: the outline and the minimap arrow are exactly what those
		// steps were missing.
		return !wantedNames.isEmpty() || !wantedIds.isEmpty() || onTile || !toKill.isEmpty();
	}

	public Step getStep()
	{
		return step;
	}

	/** "Bank 12", for the step overlay's heading. */
	public String getSectionLabel()
	{
		return sectionLabel;
	}

	public List<NPC> getNpcs()
	{
		return npcs;
	}

	/** The matches worth outlining, minus the ones already tried. */
	public List<TileObject> getObjects()
	{
		// Null when a test constructs this directly, as several do -- the same allowance the client thread gets
		// above.
		if (searched == null || searched.isEmpty() || objects.size() < 2)
		{
			return objects;
		}

		final List<TileObject> left = new ArrayList<>(objects.size());
		for (TileObject object : objects)
		{
			if (!searched.isSearched(object.getWorldLocation()))
			{
				left.add(object);
			}
		}

		if (left.isEmpty())
		{
			searched.clear();
			return objects;
		}
		return left;
	}

	// --- what it decided, for the diagnostic ---------------------------------

	/** Which source the current search came from, in plain words. */
	public String getSource()
	{
		return source;
	}

	/** The ids being looked for right now. */
	public Set<Integer> getWantedIds()
	{
		return Collections.unmodifiableSet(wantedIds);
	}

	/** The names being matched at runtime, where no id was resolved. */
	public List<String> getWantedNames()
	{
		return wantedNames;
	}

	/** Where the step says the thing is, if it says. */
	public List<WorldPoint> getWantedAt()
	{
		return Collections.unmodifiableList(wantedAt);
	}

	// --- matching ----------------------------------------------------------

	private boolean nameMatches(String candidate)
	{
		if (candidate == null)
		{
			return false;
		}
		// The wiki's page title and the game's name differ in case and in non-breaking spaces often enough to
		// matter.
		final String normalised = normalise(candidate);
		for (String wanted : wantedNames)
		{
			if (wanted != null && normalise(wanted).equals(normalised))
			{
				return true;
			}
		}
		return false;
	}

	private static String normalise(String value)
	{
		return value.replace('\u00a0', ' ').trim().toLowerCase(Locale.ROOT);
	}

	private void collectNpcs()
	{
		final List<NPC> named = new ArrayList<>();
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (npc == null) { continue; }
			if (npcMatches(npc)) { npcs.add(npc); }
			else if (isNamesake(npc)) { named.add(npc); }
		}
		if (npcs.isEmpty()) { npcs.addAll(named); }
	}

	private boolean isNamesake(NPC npc)
	{
		if (activeTravel != null || npc.getName() == null) { return false; }
		final WorldPoint at = realPointOf(npc);
		for (Step.Seller seller : wantedSellers)
		{
			if (seller.isAt(npc.getName(), at, BESIDE)) { return true; }
		}
		return namesakes.contains(normalise(npc.getName())) && distance(at) <= BESIDE;
	}

	private Set<String> namesOf(Set<Integer> ids)
	{
		final Set<String> names = new HashSet<>();
		for (Integer id : ids)
		{
			final NPCComposition composition = client.getNpcDefinition(id);
			final String name = composition == null ? null : composition.getName();
			if (name != null && !name.isEmpty() && !"null".equals(name)) { names.add(normalise(name)); }
		}
		return names;
	}

	private boolean npcMatches(NPC npc)
	{
		if (!wantNpc)
		{
			return false;
		}
		if (activeTravel != null)
		{
			if (distance(realPointOf(npc)) >= ROAM) { return false; }
			NPCComposition composition = npc.getTransformedComposition();
			return activeTravel.matchesDeparture(npc.getId(), realPointOf(npc), ROAM - 1)
				|| (composition != null && activeTravel.matchesDeparture(composition.getId(), realPointOf(npc), ROAM - 1));
		}
		if (!toKill.isEmpty() && npc.getName() != null && toKill.contains(normalise(npc.getName()))
			|| wantedIds.contains(npc.getId()))
		{
			return true;
		}
		// The id an npc reports is the one it currently wears.
		final NPCComposition composition = npc.getTransformedComposition();
		if (composition != null && !wantedIds.isEmpty()
			&& wantedIds.contains(composition.getId()))
		{
			return true;
		}
		return (nameMatches(npc.getName()) || composition != null && nameMatches(composition.getName()))
			&& namedHere(realPointOf(npc), SAME_NAME);
	}

	private boolean objectMatches(TileObject object, ObjectComposition composition)
	{
		if (!wantObject)
		{
			return false;
		}
		if (activeTravel != null)
		{
			if (distance(realPointOf(object)) > 3) { return false; }
			return activeTravel.matchesDeparture(object.getId(), realPointOf(object), 3)
				|| (composition != null && activeTravel.matchesDeparture(composition.getId(), realPointOf(object), 3));
		}
		if (onTile)
		{
			return standsOn(object);
		}
		if (!wantedIds.isEmpty() && wantedIds.contains(object.getId()))
		{
			return true;
		}
		// definitionOf resolves multi-state scenery through its impostor, and must run on the client thread --
		// which every caller here already does.
		return composition != null
			&& (wantedIds.contains(composition.getId())
				|| nameMatches(composition.getName()) && namedHere(realPointOf(object), wantedIds.isEmpty() ? SAME_NAME : NEAR));
	}

	private boolean namedHere(WorldPoint at, int reach)
	{
		return namedHere(wantedAt, spread, at, reach);
	}

	static boolean namedHere(List<WorldPoint> wantedAt, boolean spread, WorldPoint at, int reach)
	{
		return spread || wantedAt.isEmpty() || at == null
			|| wantedAt.stream().anyMatch(there -> there.distanceTo2D(at) <= reach);
	}

	// --- scene scanning ----------------------------------------------------

	/** Whether one of these is in the loaded scene, inside the box if given. */
	public boolean isPresent(String kind, List<Integer> ids, List<List<Integer>> zone)
	{
		return conditionCheck().isPresent(kind, ids, zone);
	}

	/** A lazy, evaluation-local index; never retain transformed IDs across ticks. */
	public PresenceCheck conditionCheck()
	{
		return new PresenceCheck();
	}

	public final class PresenceCheck
	{
		private SceneObjects.PresenceIndex objectIndex;
		private SceneObjects.PresenceIndex groundIndex;

		/** "arrow": the game's own arrow is over one of these. "facing": one of them is after the player. */
		public boolean isNpc(String how, List<Integer> ids, List<List<Integer>> zone)
		{
			if (client == null || client.getGameState() != GameState.LOGGED_IN || client.getTopLevelWorldView() == null) { return false; }
			if ("arrow".equals(how))
			{
				final NPC npc = client.getHintArrowNpc();
				return npc != null && ids.contains(npc.getId()) && inside(zone, RealPoint.of(client, npc));
			}
			for (NPC npc : client.getTopLevelWorldView().npcs())
			{
				if (npc != null && npc.getInteracting() != null && npc.getInteracting() == client.getLocalPlayer()
					&& ids.contains(npc.getId()) && inside(zone, RealPoint.of(client, npc)))
				{
					return true;
				}
			}
			return false;
		}

		public boolean isPresent(String kind, List<Integer> ids, List<List<Integer>> zone)
		{
			if (client == null || client.getTopLevelWorldView() == null || ids.isEmpty()
				|| client.getGameState() != GameState.LOGGED_IN)
			{
				return false;
			}
			if ("npc".equals(kind))
			{
				for (NPC npc : client.getTopLevelWorldView().npcs())
				{
					if (npc != null && (ids.contains(npc.getId())
						|| composed(npc, ids)) && inside(zone, RealPoint.of(client, npc)))
					{
						return true;
					}
				}
				return false;
			}
			if ("object".equals(kind))
			{
				if (objectIndex == null)
				{
					objectIndex = new SceneObjects.PresenceIndex();
					SceneObjects.forEach(client, object ->
					{
						final WorldPoint point = RealPoint.of(client, object.getWorldLocation());
						objectIndex.add(object.getId(), point);
						final ObjectComposition definition = SceneObjects.definitionOf(client, object);
						if (definition != null && definition.getId() != object.getId())
						{
							objectIndex.add(definition.getId(), point);
						}
					});
				}
				return objectIndex.anyOf(ids, zone);
			}
			// A ground item. Asked of the tracker that already walks the tiles.
			if (!"groundItem".equals(kind) || groundItems == null) { return false; }
			if (groundIndex == null) { groundIndex = groundItems.conditionIndex(); }
			return groundIndex.anyOf(ids, zone);
		}
	}

	private boolean composed(NPC npc, List<Integer> ids)
	{
		final NPCComposition composition = npc.getTransformedComposition();
		return composition != null && ids.contains(composition.getId());
	}

	private static boolean inside(List<List<Integer>> zone, WorldPoint at)
	{
		if (zone == null || zone.isEmpty())
		{
			return true;
		}
		if (at == null)
		{
			return false;
		}
		for (List<Integer> box : zone)
		{
			if (box != null && box.size() >= 6
				&& box.get(0) <= at.getX() && at.getX() <= box.get(3)
				&& box.get(1) <= at.getY() && at.getY() <= box.get(4)
				&& box.get(2) <= at.getPlane() && at.getPlane() <= box.get(5))
			{
				return true;
			}
		}
		return false;
	}

	private void rescan()
	{
		objectsDirty = false;
		transforms.clear();
		npcs.clear();
		objects.clear();

		if (!isTracking() || client.getTopLevelWorldView() == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		if (wantNpc)
		{
			collectNpcs();
		}

		if (wantObject)
		{
			SceneObjects.forEach(client, this::consider);
		}

		if (exactly)
		{
			// Quest Helper's coordinate, so Quest Helper's rules.
			keepOnTheTile(objects);
			keepWithinRoamRange(npcs);
		}
		else
		{
			keepNearest(npcs, this::realPointOf);
			keepNearest(objects, this::realPointOf);
		}

	}

	private void keepOnTheTile(List<TileObject> matches)
	{
		if (wantedAt.isEmpty())
		{
			return;
		}
		for (int i = matches.size() - 1; i >= 0; i--)
		{
			final TileObject object = matches.get(i);
			if (!standsOn(object) && !(spread && distance(realPointOf(object)) < FAR))
			{
				matches.remove(i);
			}
		}
	}

	private boolean standsOn(TileObject object)
	{
		final WorldPoint at = realPointOf(object);
		if (at == null)
		{
			return false;
		}
		for (WorldPoint wanted : wantedAt)
		{
			if (wanted.equals(at))
			{
				return true;
			}
			if (!(object instanceof GameObject) || wanted.getPlane() != at.getPlane())
			{
				continue;
			}
			// A GameObject reports its centre tile, so walk back out to the south-west corner before measuring the
			// footprint.
			final GameObject game = (GameObject) object;
			final int west = at.getX() - (game.sizeX() - 1) / 2;
			final int south = at.getY() - (game.sizeY() - 1) / 2;
			if (wanted.getX() >= west && wanted.getX() < west + game.sizeX()
				&& wanted.getY() >= south && wanted.getY() < south + game.sizeY())
			{
				return true;
			}
		}
		return false;
	}

	private void keepWithinRoamRange(List<NPC> matches)
	{
		if (wantedAt.isEmpty())
		{
			return;
		}
		int best = Integer.MAX_VALUE;
		final List<Integer> distances = new ArrayList<>(matches.size());
		for (NPC npc : matches)
		{
			final int away = distance(realPointOf(npc));
			distances.add(away);
			best = Math.min(best, away);
		}
		final int keep = spread ? ROAM - 1 : best;
		for (int i = matches.size() - 1; i >= 0; i--)
		{
			if (distances.get(i) > keep || distances.get(i) >= ROAM)
			{
				matches.remove(i);
			}
		}
	}

	private <T> void keepNearest(List<T> matches, Function<T, WorldPoint> whereItIs)
	{
		if (wantedAt.isEmpty() || matches.size() < 2)
		{
			return;
		}

		int best = Integer.MAX_VALUE;
		final List<Integer> distances = new ArrayList<>(matches.size());
		for (T match : matches)
		{
			final int away = distance(whereItIs.apply(match));
			distances.add(away);
			best = Math.min(best, away);
		}
		if (best > NEAR)
		{
			return;
		}

		final int keep = spread ? ROAM : best;
		for (int i = matches.size() - 1; i >= 0; i--)
		{
			if (distances.get(i) > keep)
			{
				matches.remove(i);
			}
		}
	}

	private WorldPoint realPointOf(NPC npc)
	{
		return RealPoint.of(client, npc);
	}

	private WorldPoint realPointOf(TileObject object)
	{
		return RealPoint.of(client, object.getWorldLocation());
	}

	private int distance(WorldPoint at)
	{
		if (at == null)
		{
			return Integer.MAX_VALUE;
		}
		int best = Integer.MAX_VALUE;
		for (WorldPoint wanted : wantedAt)
		{
			if (wanted.getPlane() != at.getPlane())
			{
				continue;
			}
			best = Math.min(best, wanted.distanceTo2D(at));
		}
		return best;
	}

	private static List<WorldPoint> points(List<List<Integer>> raw)
	{
		final List<WorldPoint> out = new ArrayList<>();
		for (List<Integer> one : raw)
		{
			final WorldPoint at = pointOf(one);
			if (at != null)
			{
				out.add(at);
			}
		}
		return out;
	}

	private static WorldPoint pointOf(List<Integer> raw)
	{
		return raw == null || raw.size() < 3
			? null
			: new WorldPoint(raw.get(0), raw.get(1), raw.get(2));
	}

	private void consider(TileObject object)
	{
		// Spawn events can repeat a scan's match.
		for (TileObject existing : objects)
		{
			if (existing == object)
			{
				return;
			}
		}
		if (object == null || !wantObject) { return; }
		final ObjectComposition base = client.getObjectDefinition(object.getId());
		final ObjectComposition composition = SceneObjects.definitionOf(client, object);
		if (base != null && base.getImpostorIds() != null)
		{
			transforms.record(object.getId(), composition == null ? -1 : composition.getId());
		}
		// Reject off-target instances before applying the display cap.
		if (exactly && !standsOn(object) && !(spread && distance(realPointOf(object)) < FAR)) { return; }
		if (objects.size() < 64 && objectMatches(object, composition))
		{
			objects.add(object);
		}
	}

	/** Coalesce scene events; a spawn must pass the same narrowing as a full scan. */
	public void onSceneObjectChanged()
	{
		objectsDirty = true;
	}

	public void onVariablesChanged()
	{
		transforms.invalidate();
	}

	/** NPCs move/transform in place. */
	public void update()
	{
		if (client.getGameState() != GameState.LOGGED_IN || client.getTopLevelWorldView() == null) { return; }
		if (objectsDirty || transforms.changed(id ->
		{
			ObjectComposition base = client.getObjectDefinition(id);
			ObjectComposition active = base == null || base.getImpostorIds() == null ? base : base.getImpostor();
			return active == null ? (base == null ? -1 : base.getId()) : active.getId();
		}))
		{
			rescan();
			return;
		}
		if (wantNpc)
		{
			npcs.clear();
			collectNpcs();
			if (exactly) { keepWithinRoamRange(npcs); }
			else { keepNearest(npcs, this::realPointOf); }
		}
	}

	// --- events ------------------------------------------------------------

	public void onNpcSpawned(NpcSpawned event)
	{
		// The tick pass applies the same coordinate/range rules as initial load.

	}

	public void onNpcDespawned(NpcDespawned event)
	{
		npcs.remove(event.getNpc());
	}

	/** One object appeared or went away somewhere in the loaded scene. */
	public void onSceneObjectChanged(TileObject object, boolean spawned)
	{
		if (object == null)
		{
			return;
		}
		if (!spawned)
		{
			// Removed from the outline at once, then re-picked in case it was the nearest and the next one along
			// had been dropped for it.
			if (objects.remove(object))
			{
				objectsDirty = true;
			}
			return;
		}
		if (!wantObject) { return; }
		final ObjectComposition base = client.getObjectDefinition(object.getId());
		final ObjectComposition active = SceneObjects.definitionOf(client, object);
		// A new object may transform into the target later without spawning again.
		if (base != null && base.getImpostorIds() != null)
		{
			transforms.record(object.getId(), active == null ? -1 : active.getId());
		}
		if (exactly && !standsOn(object) && !(spread && distance(realPointOf(object)) < FAR)) { return; }
		if (objectMatches(object, active))
		{
			objectsDirty = true;
		}
	}

	public void onGameStateChanged(GameStateChanged event)
	{
		// The scene is rebuilt on every loading screen and hop, so anything we were holding is stale.
		if (event.getGameState() == GameState.LOADING
			|| event.getGameState() == GameState.HOPPING
			|| event.getGameState() == GameState.LOGIN_SCREEN)
		{
			npcs.clear();
			objects.clear();
		}
		else if (event.getGameState() == GameState.LOGGED_IN)
		{
			clientThread.invokeLater(this::rescan);
		}
	}
}
