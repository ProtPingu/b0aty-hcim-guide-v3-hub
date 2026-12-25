// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.overlay;

import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.Step;
import com.b0atyguide.path.RealPoint;
import com.b0atyguide.data.Target;
import com.b0atyguide.progress.HeldItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Client;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ItemDespawned;
import net.runelite.api.events.ItemSpawned;

/** Tiles holding an item the current step tells you to pick up. */
@Singleton
public class GroundItemTracker
{
	/** One tile holding something wanted, and what on it is wanted. */
	public static final class Pile
	{
		private final Tile tile;
		private final Map<Integer, Integer> items = new LinkedHashMap<>();
		private final List<TileItem> stacks = new ArrayList<>();

		private Pile(Tile tile)
		{
			this.tile = tile;
		}

		public Tile getTile()
		{
			return tile;
		}

		/** Item id to how many lie there, only the wanted ones. */
		public Map<Integer, Integer> getItems()
		{
			return Collections.unmodifiableMap(items);
		}

		/** The same items as the things lying there, for outlining each one. */
		public List<TileItem> getStacks()
		{
			return Collections.unmodifiableList(stacks);
		}
	}

	private List<Pile> piles = Collections.emptyList();

	private final Client client;

	private Set<Integer> wanted = new HashSet<>();

	private Set<Integer> stepWanted = new HashSet<>();

	private Set<Integer> questWanted = new HashSet<>();

	private Set<Integer> alongside = Collections.emptySet();

	private Step gathering;

	private Map<Integer, Integer> held = Collections.emptyMap();

	@Inject
	GroundItemTracker(Client client)
	{
		this.client = client;
	}

	/** Point the tracker at a step. */
	public void setStep(Step step)
	{
		setStep(step, null);
	}

	/** The step, and what Quest Helper is asking for right now. */
	public void setStep(Step step, QuestHelperSteps.Instruction instruction)
	{
		final Set<Integer> ids = new HashSet<>();
		questWanted = new HashSet<>();
		if (instruction != null)
		{
			for (QuestHelperSteps.Need need : instruction.getItems())
			{
				questWanted.addAll(need.getIds());
			}
		}
		// "Collect 11 logs & make planks", told part by part: only the part that collects wants them.
		final boolean byPart = step != null && step.getJourney() != null
			&& step.getJourney().getWhenIn().stream().anyMatch(part -> !part.getItems().isEmpty());
		if (step != null && !byPart)
		{
			// A step told to acquire things wants its whole list watched -- "Kill a Chicken. Take Everything"
			// covers the bones and feather.
			if (step.isCollects() || (step.isAcquires() && !step.isWithdraw()))
			{
				for (ItemRef item : step.getItems())
				{
					ids.addAll(item.getIds());
				}
			}

			// The build knows where these lie, so they are what the step wants even when its wording is not a
			// plain "collect": "Light both logs in the house".
			for (Step.Spawn spawn : step.getSpawns())
			{
				ids.addAll(spawn.getIds());
			}

			// And a step whose target is itself an item: "Loot the lit candle", "Collect Cheese".
			final Target target = step.getTarget();
			if (target != null && Target.KIND_ITEM.equals(target.getKind()))
			{
				ids.addAll(target.getIds());
			}
		}
		if (step != null)
		{
			for (ItemRef item : step.getPickUps()) { ids.addAll(item.getIds()); }
		}
		ids.addAll(questWanted);
		stepWanted = ids;
		wanted = new HashSet<>(ids);
		wanted.addAll(alongside);
		gathering = step;
		rescan();
	}

	/** Items for an errand to do while the quest runs, until it is done. */
	public void setAlongside(Set<Integer> ids)
	{
		if (alongside.equals(ids)) { return; }
		alongside = new HashSet<>(ids);
		wanted = new HashSet<>(stepWanted);
		wanted.addAll(alongside);
		rescan();
	}

	/** Look again, once a game tick. */
	public void onTick(Map<Integer, Integer> carried)
	{
		held = carried == null ? Collections.emptyMap() : carried;
		if (!wanted.isEmpty() || !piles.isEmpty())
		{
			rescan();
		}
	}

	private boolean stillWanted(int id)
	{
		if (!wanted.contains(id))
		{
			return false;
		}
		if (gathering == null || questWanted.contains(id) || alongside.contains(id))
		{
			return true;
		}
		for (ItemRef item : gathering.getWears())
		{
			// "Take the gloves & wield": one pair in the bag is enough.
			if (item.getIds().contains(id) && HeldItems.heldCount(item, held) > 0)
			{
				return false;
			}
		}
		if (!gathering.isAcquires())
		{
			return true;
		}
		boolean listed = false;
		for (ItemRef item : gathering.getItems())
		{
			if (item.getIds().contains(id))
			{
				listed = true;
				if (HeldItems.heldCount(item, held) < item.getCount())
				{
					return true;
				}
			}
		}
		return !listed;
	}

	private boolean markable(TileItem item)
	{
		return item != null && item.getOwnership() != TileItem.OWNERSHIP_OTHER && stillWanted(item.getId());
	}

	/** Whether any of these items is on the floor, inside the box if given. */
	public boolean anyOf(java.util.List<Integer> ids, java.util.List<java.util.List<Integer>> zone)
	{
		return ids != null && !ids.isEmpty() && conditionIndex().anyOf(ids, zone);
	}

	/** One lazy index per instruction evaluation, including the requested zone. */
	SceneObjects.PresenceIndex conditionIndex()
	{
		final SceneObjects.PresenceIndex index = new SceneObjects.PresenceIndex();
		if (client.getTopLevelWorldView() == null || client.getTopLevelWorldView().getScene() == null) { return index; }
		final Tile[][][] scene = client.getTopLevelWorldView().getScene().getTiles();
		final int plane = client.getTopLevelWorldView().getPlane();
		if (scene == null || plane < 0 || plane >= scene.length || scene[plane] == null) { return index; }
		for (Tile[] column : scene[plane])
		{
			if (column == null) { continue; }
			for (Tile tile : column)
			{
				if (tile == null || tile.getGroundItems() == null) { continue; }
				final WorldPoint at = RealPoint.of(client, tile.getWorldLocation());
				for (TileItem item : tile.getGroundItems())
				{
					if (item != null) { index.add(item.getId(), at); }
				}
			}
		}
		return index;
	}

	/** What is worth drawing right now. */
	public List<Pile> getPiles()
	{
		return piles;
	}

	public void onItemSpawned(ItemSpawned event)
	{
		if (event.getItem() != null && wanted.contains(event.getItem().getId()))
		{
			rescan();
		}
	}

	public void onItemDespawned(ItemDespawned event)
	{
		// The event can arrive before the client takes the item off the tile, so drop it here instead of finding
		// it there again.
		final TileItem item = event.getItem();
		if (item == null || !wanted.contains(item.getId()))
		{
			return;
		}
		rescan(item);
	}

	/** Called when the scene is rebuilt, so every cached tile is stale. */
	public void onSceneChanged()
	{
		rescan();
	}

	public void clear()
	{
		wanted = new HashSet<>();
		stepWanted = new HashSet<>();
		alongside = Collections.emptySet();
		questWanted = new HashSet<>();
		gathering = null;
		held = Collections.emptyMap();
		piles = Collections.emptyList();
	}

	private void rescan()
	{
		rescan(null);
	}

	private void rescan(TileItem gone)
	{
		piles = Collections.emptyList();
		if (wanted.isEmpty() || client.getTopLevelWorldView() == null
			|| client.getTopLevelWorldView().getScene() == null)
		{
			return;
		}

		final Tile[][][] scene = client.getTopLevelWorldView().getScene().getTiles();
		final int plane = client.getTopLevelWorldView().getPlane();
		if (scene == null || plane < 0 || plane >= scene.length || scene[plane] == null)
		{
			return;
		}

		final List<Pile> found = new ArrayList<>();
		for (Tile[] column : scene[plane])
		{
			if (column == null)
			{
				continue;
			}
			for (Tile tile : column)
			{
				final List<TileItem> items = tile == null ? null : tile.getGroundItems();
				if (items == null)
				{
					continue;
				}
				Pile pile = null;
				for (TileItem item : items)
				{
					if (item == gone || !markable(item))
					{
						continue;
					}
					if (pile == null)
					{
						pile = new Pile(tile);
						found.add(pile);
					}
					pile.stacks.add(item);
					pile.items.merge(item.getId(), Math.max(1, item.getQuantity()), Integer::sum);
				}
			}
		}
		piles = Collections.unmodifiableList(found);
	}
}
