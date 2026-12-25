// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.BankPlan;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.data.SetupPart;
import com.b0atyguide.data.Step;
import com.b0atyguide.progress.SetupProgress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

/** What the current step's bank trip needs, read once a tick for the overlays. */
@Singleton
public class BankHelper
{
	private static final int BAG = 28;

	private static final int LEFT_TILES = 10;

	private static final List<Integer> FAIRY_RING_STAVES =
		Arrays.asList(ItemID.DRAMEN_STAFF, ItemID.LUNAR_MOONCLAN_LIMINAL_STAFF);

	private static final int POTION_STORE = 15;

	private static final int[] TABS = {
		VarbitID.BANK_TAB_1, VarbitID.BANK_TAB_2, VarbitID.BANK_TAB_3,
		VarbitID.BANK_TAB_4, VarbitID.BANK_TAB_5, VarbitID.BANK_TAB_6,
		VarbitID.BANK_TAB_7, VarbitID.BANK_TAB_8, VarbitID.BANK_TAB_9,
	};

	@Inject
	private Client client;

	@Inject
	private PingusHcimGuideConfig config;

	@Inject
	private WithdrawTracker tracker;

	@Inject
	private SetupProgress setup;

	@Inject
	private GuideBankView view;

	@Inject
	private BankFilterButton button;

	private final Map<Integer, Integer> plain = new HashMap<>();

	private Step step;
	private BankAdvice advice;
	private WithdrawLimit limit;
	private final Set<Integer> insisted = new HashSet<>();
	private final JustTook justTook = new JustTook();
	private List<Fetch> fetch = Collections.emptyList();
	private String putOn;
	private SetupPart part;
	private SetupProgress.Move move;
	private int moveTo = -1;
	private boolean bankOpen;
	private boolean visited;
	private boolean boxOpen;
	private boolean putAway;
	private Map<Integer, Integer> lastSeen;
	private WorldPoint bankedAt;

	/** Called each game tick with the step being guided. */
	public void update(Step current, QuestHelperSteps.Instruction quest)
	{
		final boolean wasOpen = current == step && (bankOpen || boxOpen);
		if (current != step)
		{
			step = current;
			visited = false;
			putAway = false;
			lastSeen = null;
			insisted.clear();
			justTook.clear();
		}
		bankOpen = isOpen(InterfaceID.Bankmain.ITEMS);
		final boolean depositBox = isOpen(InterfaceID.BankDepositbox.INVENTORY);
		boxOpen = depositBox;
		if ((bankOpen || depositBox) && client.getLocalPlayer() != null)
		{
			visited |= bankOpen;
			bankedAt = client.getLocalPlayer().getWorldLocation();
		}
		advice = null;
		limit = null;
		fetch = Collections.emptyList();
		putOn = null;
		move = null;
		moveTo = -1;
		part = null;
		if (step == null)
		{
			view.close(bankOpen);
			updateButton();
			return;
		}

		final Map<Integer, Integer> inventory = count(client.getItemContainer(InventoryID.INV), 1);
		final ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		if (!step.getSetup().isEmpty())
		{
			// Shut, the bank says nothing new, and coins taken out to spend would look like coins never put in
			// their slot.
			updateSetup(bankOpen ? bank : null, inventory.keySet());
		}
		final Map<Integer, Integer> worn = count(client.getItemContainer(InventoryID.WORN), 1);
		final Map<Integer, Integer> carried = new HashMap<>(inventory);
		worn.forEach((id, amount) -> carried.merge(id, amount,
			(a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b)));
		final Map<Integer, Integer> banked = bank == null ? null : count(bank, 0);
		if (banked != null) { lastSeen = banked; }
		fetch = Fetch.of(step, quest, carried, banked);
		putOn = Fetch.toPutOn(step, inventory, worn);
		if (step.getBankPlan() != null)
		{
			final Set<Integer> keep = new HashSet<>(tracker.getKeepIds());
			keep.addAll(FAIRY_RING_STAVES);
			if (quest != null) { quest.getItems().forEach(need -> keep.addAll(need.getIds())); }
			advice = new BankAdvice(step.getBankPlan(),
				bankOpen || depositBox ? inventory.keySet() : Collections.emptySet(),
				carried, lastSeen, keep, this::isAnyKind);
			limit = limitFor(carried);
			advice.within(limit);
			if (bankOpen || depositBox)
			{
				putAway = !advice.hasDeposits();
				// Where there is only something to put away, a deposit box does as well: Entrana has no bank.
				visited |= advice.isNothingToTake() && step.getBankPlan().getDeposit() != null;
			}
			else if (wasOpen)
			{
				// The last deposit and the closing can fall in one tick.
				putAway = !new BankAdvice(step.getBankPlan(), inventory.keySet(), carried, lastSeen, keep,
					this::isAnyKind).hasDeposits();
			}
		}
		updateView();
		updateButton();
	}

	private void updateButton()
	{
		if (bankOpen && config.bankFilterButton() && step != null)
		{
			button.update(view.isShowing(), this::toggleView);
		}
		else
		{
			button.remove();
		}
	}

	private void toggleView()
	{
		if (step == null || !isOpen(InterfaceID.Bankmain.ITEMS)) { return; }
		if (view.isShowing())
		{
			view.hideAsked();
		}
		else if (!view.isAvailable())
		{
			say("Turn on RuneLite's Bank Tags plugin to use this button.");
		}
		else if (client.getVarbitValue(VarbitID.BANK_CURRENTTAB) == POTION_STORE)
		{
			say("Close the potion store first, then press this again.");
		}
		else
		{
			final IntPredicate wanted = wanted();
			if (wanted == null)
			{
				say("You don't need anything from the bank for this step.");
				return;
			}
			if (!inBank(wanted))
			{
				say("Nothing this step needs is in your bank.");
				return;
			}
			// The list comes from every tab, so no one tab is the open one.
			client.setVarbit(VarbitID.BANK_CURRENTTAB, 0);
			view.showAsked(step.getId(), wanted);
			final BankPlan plan = step.getBankPlan();
			if (plan != null && !plan.isTellable())
			{
				say("Your choice on this step: " + String.join(", ", plan.getOpen())
					+ ". Press the button again to see your whole bank.");
			}
		}
		updateButton();
	}

	private void say(String message)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Pingu's guide: " + message, null);
	}

	private IntPredicate wanted()
	{
		final BankAdvice shown = advice;
		final Set<Integer> ids = neededIds(step, tracker.getQuestIds(), tracker.getMissingIds(),
			tracker.getKeepIds());
		for (Fetch item : fetch) { ids.addAll(item.getIds()); }
		if (ids.isEmpty() && (shown == null || step.getBankPlan().getOpen().isEmpty())) { return null; }
		return id -> ids.contains(plain(id)) || shown != null && shown.isChoice(plain(id));
	}

	/** A step with a list of its own needs that list. */
	static Set<Integer> neededIds(Step step, Set<Integer> quest, Set<Integer> missing, Set<Integer> later)
	{
		final Set<Integer> ids = new HashSet<>(quest);
		final BankPlan plan = step.getBankPlan();
		if (plan != null && (!plan.getTake().isEmpty() || !plan.getOpen().isEmpty()))
		{
			for (ItemRef item : plan.getTake()) { ids.addAll(item.getIds()); }
			return ids;
		}
		ids.addAll(missing);
		ids.addAll(later);
		return ids;
	}

	private void updateView()
	{
		if (bankOpen && view.getAsked() != null)
		{
			final IntPredicate asked = view.getAsked() ? wanted() : null;
			if (asked == null) { view.close(true); }
			else { showList(asked); }
			return;
		}
		final BankPlan plan = step.getBankPlan();
		if (!config.filterBank() || plan == null || plan.getTake().isEmpty() || !plan.isTellable())
		{
			view.close(bankOpen);
			if (!bankOpen) { view.bankClosed(); }
			return;
		}
		if (!bankOpen)
		{
			view.bankClosed();
			return;
		}
		showList(wanted());
	}

	private void showList(IntPredicate wanted)
	{
		if (view.isFor(step.getId())) { return; }
		if (wanted != null && inBank(wanted)) { view.show(step.getId(), wanted); }
		else { view.close(true); }
	}

	private boolean inBank(IntPredicate wanted)
	{
		final ItemContainer bank = client.getItemContainer(InventoryID.BANK);
		// Not told yet what is in it, so there is nothing to say no with.
		return bank == null || Arrays.stream(bank.getItems())
			.anyMatch(item -> item != null && item.getId() >= 0 && wanted.test(item.getId()));
	}

	private void updateSetup(ItemContainer container, Set<Integer> carried)
	{
		SetupProgress.Bank bank = null;
		int first = 0;
		if (container != null)
		{
			// The bank is stored tab by tab with the main tab last.
			for (int tab : TABS) { first += client.getVarbitValue(tab); }
			final List<Integer> slots = new ArrayList<>();
			final Set<Integer> elsewhere = new HashSet<>();
			final Item[] items = container.getItems();
			for (int i = 0; i < items.length; i++)
			{
				final int id = items[i] == null || items[i].getId() < 0 ? -1 : plain(items[i].getId());
				if (i >= first) { slots.add(id); }
				else if (id >= 0) { elsewhere.add(id); }
			}
			bank = new SetupProgress.Bank(slots, elsewhere);
		}
		// Only that screen says whether there is a PIN, and nothing but the player ever types one.
		final boolean pinSet = isOpen(InterfaceID.BankpinSettings.BUTTONS_HASPIN)
			|| isOpen(InterfaceID.BankpinSettings.BUTTONS_PENDINGPIN);
		part = setup.observe(step, client::getVarbitValue, bank, carried, pinSet);
		if (part != null && bank != null)
		{
			move = SetupProgress.nextMove(part, bank);
			moveTo = move == null ? -1 : first + move.getSlot();
		}
	}

	private WithdrawLimit limitFor(Map<Integer, Integer> carried)
	{
		return new WithdrawLimit(step, carried, id -> client.getItemDefinition(id).isStackable());
	}

	/** How many too many of this are carried for the step's list. */
	public int surplus(int itemId)
	{
		return limit == null || !config.limitWithdrawals() || isWantedElsewhere(itemId) ? 0 : limit.surplus(itemId);
	}

	private boolean isWantedElsewhere(int itemId)
	{
		return advice != null && advice.isChoice(itemId) || tracker.getQuestIds().contains(itemId)
			|| fetch.stream().anyMatch(item -> item.getIds().contains(itemId));
	}

	/** The player clicked an option on an item in the bank. */
	public boolean isTooMany(String option, int shownId, int banked)
	{
		if (!config.limitWithdrawals() || step == null || step.getBankPlan() == null || shownId < 0) { return false; }
		final int itemId = plain(shownId);
		if (isWantedElsewhere(itemId)) { return false; }
		// Read now rather than last tick: clicks can come faster than ticks.
		final ItemContainer bag = client.getItemContainer(InventoryID.INV);
		final Map<Integer, Integer> inventory = count(bag, 1);
		final Map<Integer, Integer> carried = new HashMap<>(inventory);
		count(client.getItemContainer(InventoryID.WORN), 1).forEach((id, amount) -> carried.merge(id, amount, Integer::sum));
		final int now = client.getTickCount();
		carried.put(itemId, justTook.counted(itemId, carried.getOrDefault(itemId, 0), now));
		final WithdrawLimit current = limitFor(carried);
		final boolean oneSpace = client.getVarbitValue(VarbitID.BANK_WITHDRAWNOTES) != 0
			|| client.getItemDefinition(itemId).isStackable();
		final int asked = WithdrawLimit.asked(option, banked, oneSpace ? Integer.MAX_VALUE : BAG - filled(bag));
		if (asked == 0) { return false; }
		if (current.isTooMany(itemId, asked) && !insisted.contains(itemId))
		{
			final String name = current.name(itemId);
			final int left = current.left(itemId);
			if (current.isSure(itemId))
			{
				say(left == 0 ? "You already have enough for this step: " + current.total(itemId) + " x " + name + "."
					: "This step needs " + left + (left < current.total(itemId) ? " more" : "") + " x " + name
						+ ". Nothing was taken out.");
			}
			else
			{
				insisted.add(itemId);
				say("The guide gives no number for " + name + ", which most likely means 1."
					+ " Click again if you want more.");
			}
			return true;
		}
		if (asked > 0) { justTook.took(itemId, asked, carried.get(itemId), now); }
		return false;
	}

	/** How many more of an item in the bank the step's list wants, or -1 when it sets no number. */
	public int stillNeeded(int shownId)
	{
		if (step == null || step.getBankPlan() == null || shownId < 0) { return -1; }
		final int itemId = plain(shownId);
		if (isWantedElsewhere(itemId)) { return -1; }
		final Map<Integer, Integer> carried = count(client.getItemContainer(InventoryID.INV), 1);
		count(client.getItemContainer(InventoryID.WORN), 1).forEach((id, amount) -> carried.merge(id, amount, Integer::sum));
		carried.put(itemId, justTook.counted(itemId, carried.getOrDefault(itemId, 0), client.getTickCount()));
		final WithdrawLimit current = limitFor(carried);
		return current.total(itemId) == null ? -1 : current.left(itemId);
	}

	private static int filled(ItemContainer bag)
	{
		return bag == null ? 0 : bag.count();
	}

	/** Withdrawals clicked but not yet in the bag, so a quick double click counts as two. */
	static final class JustTook
	{
		private static final int TICKS = 3;
		private final Map<Integer, int[]> taken = new HashMap<>();

		void took(int itemId, int amount, int held, int tick)
		{
			taken.put(itemId, new int[]{held + amount, tick});
		}

		int counted(int itemId, int held, int tick)
		{
			final int[] last = taken.get(itemId);
			return last == null || tick - last[1] > TICKS || tick < last[1] ? held : Math.max(held, last[0]);
		}

		void clear() { taken.clear(); }
	}

	public void clear()
	{
		step = null;
		advice = null;
		limit = null;
		insisted.clear();
		justTook.clear();
		fetch = Collections.emptyList();
		putOn = null;
		part = null;
		move = null;
		moveTo = -1;
		visited = false;
		lastSeen = null;
	}

	public void shutDown()
	{
		view.shutDown(bankOpen);
		button.shutDown();
		bankOpen = false;
		clear();
		plain.clear();
	}

	/** The step everything here was read for. */
	public Step getStep() { return step; }

	/** Advice on the current step's plan, or null when it has none. */
	public BankAdvice getAdvice() { return advice; }

	/** What this step cannot be done without and is not on the player. */
	public List<Fetch> getFetch() { return fetch; }

	/** What is in the bag and has to be worn here, or null. */
	public String getPutOn() { return putOn; }

	/** The setup part to do now, or null. */
	public SetupPart getPart() { return part; }

	/** The bank slot to drag {@link #isToMove} items to, or -1. */
	public int getMoveTo() { return moveTo; }

	public boolean isToMove(int itemId)
	{
		return move != null && move.getItem().getIds().contains(plain(itemId));
	}

	public boolean isBankOpen() { return bankOpen; }

	/** Everything the step lists has been taken out, or put away, and the bank is shut again. */
	public boolean isTripDone()
	{
		if (!visited || bankOpen || boxOpen || advice == null
			|| !(advice.isNothingToTake() ? putAway && !isPartOnly() : advice.isStocked()))
		{
			return false;
		}
		// How much food is enough is the player's call, so leaving is what says so.
		return advice.getOpen().isEmpty() || advice.isChosen() && hasLeft();
	}

	private boolean isPartOnly() { return BankPlan.ITEMS.equals(step.getBankPlan().getDeposit()); }

	private boolean hasLeft()
	{
		final WorldPoint here = client.getLocalPlayer() == null ? null
			: client.getLocalPlayer().getWorldLocation();
		return here != null && bankedAt != null && here.distanceTo(bankedAt) > LEFT_TILES;
	}

	private boolean isAnyKind(int itemId, List<String> kinds)
	{
		final ItemComposition item = client.getItemDefinition(itemId);
		final List<String> actions = Arrays.asList(item.getInventoryActions());
		final String name = item.getName().toLowerCase(Locale.ROOT);
		for (String kind : kinds)
		{
			switch (kind)
			{
				case "runes":
					if (name.endsWith(" rune") || name.contains("rune pouch") || name.contains("staff")
						|| actions.contains("Break")) { return true; }
					break;
				case "food":
					if (actions.contains("Eat") || name.contains("wine")) { return true; }
					break;
				case "potions":
					if (actions.contains("Drink")) { return true; }
					break;
				case "gear":
					if (actions.contains("Wear") || actions.contains("Wield") || actions.contains("Equip"))
					{
						return true;
					}
					break;
				default:
					break;
			}
		}
		return false;
	}

	/** The item itself, for a note or a bank placeholder of it. */
	public int plain(int itemId)
	{
		return plain.computeIfAbsent(itemId, id ->
		{
			final ItemComposition item = client.getItemDefinition(id);
			if (item.getNote() != -1) { return item.getLinkedNoteId(); }
			return item.getPlaceholderTemplateId() != -1 ? item.getPlaceholderId() : id;
		});
	}

	private Map<Integer, Integer> count(ItemContainer container, int least)
	{
		final Map<Integer, Integer> counts = new HashMap<>();
		if (container == null) { return counts; }
		for (Item item : container.getItems())
		{
			if (item != null && item.getId() >= 0)
			{
				counts.merge(plain(item.getId()), Math.max(least, item.getQuantity()),
					(a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
			}
		}
		return counts;
	}

	private boolean isOpen(int component)
	{
		final Widget widget = client.getWidget(component);
		return widget != null && !widget.isHidden();
	}
}
