// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.PingusHcimGuideConfig;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Target;
import com.b0atyguide.overlay.Ring;
import com.b0atyguide.overlay.SceneTracker;
import com.b0atyguide.progress.BuyProgress;
import com.b0atyguide.progress.HeldItems;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.Text;

/** Rings the thing to buy, in an open shop. */
public class ShopOverlay extends Overlay
{
	private static final int PADDING = 1;
	private static final int[] SHOP_WIDGETS = {
		InterfaceID.Shopmain.ITEMS, InterfaceID.Shopmain.UNIVERSE
	};

	private static final int[] REWARD_SHOPS = {
		// The Friendly Forester and most of the newer ones.
		InterfaceID.OmnishopMain.LIST,
		InterfaceID.GiantsFoundryRewardShop.LIST,
		InterfaceID.MagictrainingShop.REWARDS,
		InterfaceID.PestRewardshop.OPTIONS,
		InterfaceID.BrRewardShop.OPTIONS,
		InterfaceID.FossilVolcanicShop.ITEMS,
		InterfaceID.SlayerRewards.BUY_ITEMS,
	};

	private static final int[] BUY_BUTTONS = {
		InterfaceID.OmnishopMain.BUTTON_1, InterfaceID.OmnishopMain.BUTTON_2,
		InterfaceID.OmnishopMain.BUTTON_3, InterfaceID.OmnishopMain.BUTTON_4,
	};

	private final Client client;
	private final PingusHcimGuideConfig config;
	private final SceneTracker tracker;
	private final WithdrawTracker withdrawTracker;
	private final BuyProgress buyProgress;
	private final BankHelper.JustTook justBought = new BankHelper.JustTook();
	private Step bought;

	@Inject
	ShopOverlay(Client client, PingusHcimGuideConfig config, SceneTracker tracker,
		WithdrawTracker withdrawTracker, BuyProgress buyProgress)
	{
		this.client = client;
		this.config = config;
		this.tracker = tracker;
		this.withdrawTracker = withdrawTracker;
		this.buyProgress = buyProgress;
		setPosition(OverlayPosition.DYNAMIC);
		// The shop is a widget, so anything below this layer is drawn under it.
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	/** Whether any kind of shop is on screen. */
	public boolean isOpen()
	{
		return Arrays.stream(SHOP_WIDGETS).anyMatch(this::isShown) || Arrays.stream(REWARD_SHOPS).anyMatch(this::isShown);
	}

	private boolean isShown(int component)
	{
		final Widget root = client.getWidget(component);
		return root != null && !root.isHidden();
	}

	/** How many of this the step still wants bought. */
	public int left(int itemId)
	{
		final Step step = tracker.getStep();
		if (step == null) { return 0; }
		if (step != bought)
		{
			bought = step;
			justBought.clear();
		}
		final int left = left(step, held(step), banked(step), itemId, freeSlots());
		// Counted downwards, as what is left is what is known here.
		return Math.max(0, -justBought.counted(itemId, -left, client.getTickCount()));
	}

	/** How many a shop's option buys, or 0 when it is not for buying. */
	static int amount(String option)
	{
		final String words = option == null ? "" : option.toLowerCase(Locale.ROOT).trim();
		return words.matches("buy[ -][0-9]{1,6}") ? Integer.parseInt(words.substring(4)) : 0;
	}

	/** The player chose to buy some of it. */
	public void buying(String option, int itemId)
	{
		final int amount = amount(option);
		final int left = amount > 0 ? left(itemId) : 0;
		if (left > 0) { justBought.took(itemId, amount, -left, client.getTickCount()); }
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.highlightShopItems())
		{
			return null;
		}

		// ITEMS is the stock grid itself.
		for (int component : SHOP_WIDGETS)
		{
			final Widget root = client.getWidget(component);
			if (root != null && !root.isHidden())
			{
				// Most frames have no shop.
				final Set<Integer> wanted = wantedIds();
				if (!wanted.isEmpty())
				{
					ring(graphics, root, wanted, Collections.emptySet(), null);
				}
				return null;
			}
		}
		for (int component : REWARD_SHOPS)
		{
			final Widget root = client.getWidget(component);
			if (root != null && !root.isHidden())
			{
				final Set<Integer> wanted = wantedIds();
				if (!wanted.isEmpty())
				{
					renderRewards(graphics, root, wanted);
				}
				return null;
			}
		}
		return null;
	}

	private void renderRewards(Graphics2D graphics, Widget root, Set<Integer> wanted)
	{
		final Set<String> names = new HashSet<>();
		for (int id : wanted) { names.add(client.getItemDefinition(id).getName()); }
		// Where nothing carries the id, go by the name written on the row.
		if (!ring(graphics, root, wanted, Collections.emptySet(), null)
			&& !ring(graphics, root, wanted, names, null))
		{
			ring(graphics, client.getWidget(InterfaceID.OmnishopMain.CONTENT), wanted, names, null);
		}
		// Picked from the list, it is shown beside it with the button that buys it.
		if (shows(client.getWidget(InterfaceID.OmnishopMain.INFO_LAYER), wanted, names))
		{
			for (int component : BUY_BUTTONS)
			{
				final Widget button = client.getWidget(component);
				if (says(button, "Buy"))
				{
					final Rectangle bounds = inView(button.getBounds(), null);
					if (bounds != null) { Ring.draw(graphics, bounds, config.highlightColor(), PADDING); }
				}
			}
		}
	}

	private static boolean shows(Widget widget, Set<Integer> wanted, Set<String> names)
	{
		return any(widget, part -> matches(part.getItemId(), part.getText(), wanted, names));
	}

	private static boolean says(Widget widget, String start)
	{
		return any(widget, part -> part.getText() != null && Text.removeTags(part.getText()).startsWith(start));
	}

	private static boolean any(Widget widget, Predicate<Widget> test)
	{
		if (widget == null || widget.isHidden()) { return false; }
		if (test.test(widget)) { return true; }
		for (Widget[] children : Arrays.asList(
			widget.getDynamicChildren(), widget.getStaticChildren(), widget.getNestedChildren()))
		{
			if (children != null && Arrays.stream(children).anyMatch(child -> any(child, test))) { return true; }
		}
		return false;
	}

	private Set<Integer> wantedIds()
	{
		final Step step = tracker.getStep();
		return step == null ? Collections.emptySet() : wantedIds(step, held(step), banked(step), freeSlots());
	}

	private int freeSlots()
	{
		final ItemContainer bag = client.getItemContainer(InventoryID.INV);
		return bag == null ? 0 : 28 - bag.count();
	}

	private Map<Integer, Integer> held(Step step)
	{
		return step.isBuying() ? buyProgress.counted(step, withdrawTracker.unnoted(), false) : withdrawTracker.carried();
	}

	private Map<Integer, Integer> banked(Step step)
	{
		final ItemContainer bank = step.getDoneWhen() == null || step.getDoneWhen().getOwned().isEmpty()
			? null : client.getItemContainer(InventoryID.BANK);
		if (bank == null) { return Collections.emptyMap(); }
		final Map<Integer, Integer> all = new HashMap<>();
		for (Item item : bank.getItems()) { all.merge(item.getId(), item.getQuantity(), Integer::sum); }
		return buyProgress.counted(step, all, true);
	}

	static Set<Integer> wantedIds(Step step, Map<Integer, Integer> held)
	{
		return wantedIds(step, held, Collections.emptyMap(), 0);
	}

	private static Map<ItemRef, Integer> owed(Step step, Map<Integer, Integer> held, Map<Integer, Integer> banked,
		int freeSlots)
	{
		final Map<ItemRef, Integer> owed = new java.util.IdentityHashMap<>();
		final List<ItemRef> here = new ArrayList<>(step.getItems());
		// "Head to the Forester and buy the kit" is no list, so what it leaves the player carrying is written down
		// as the step's goal instead.
		if (step.getItemGoal() != null) { here.addAll(step.getItemGoal().getHave()); }
		final Set<Integer> settled = new HashSet<>();
		if ((step.isBuying() || step.isTrading()) && step.getDoneWhen() != null)
		{
			here.addAll(step.getDoneWhen().getHave());
			for (ItemRef item : step.getDoneWhen().getOwned())
			{
				// What ticks the step decides, so what is in the bank already is not marked.
				settled.addAll(item.getIds());
				owed.put(item, item.getCount() - HeldItems.heldCount(item, held) - HeldItems.heldCount(item, banked));
			}
		}
		for (ItemRef item : here)
		{
			if (Collections.disjoint(settled, item.getIds())) { owed.put(item, item.getCount() - HeldItems.heldCount(item, held)); }
		}
		if (step.getDoneWhen() != null && step.getDoneWhen().isFull() && !step.getDoneWhen().getHave().isEmpty())
		{
			// "A full inventory of" the first of them: one is not enough, and the others need their room.
			final ItemRef most = step.getDoneWhen().getHave().get(0);
			final int others = step.getDoneWhen().getHave().stream().skip(1)
				.mapToInt(item -> Math.max(0, item.getCount() - HeldItems.heldCount(item, held))).sum();
			owed.keySet().removeIf(item -> !Collections.disjoint(item.getIds(), most.getIds()));
			owed.put(most, freeSlots - others);
		}
		return owed;
	}

	static int left(Step step, Map<Integer, Integer> held, Map<Integer, Integer> banked, int itemId)
	{
		return left(step, held, banked, itemId, 0);
	}

	static int left(Step step, Map<Integer, Integer> held, Map<Integer, Integer> banked, int itemId, int freeSlots)
	{
		return owed(step, held, banked, freeSlots).entrySet().stream()
			.filter(one -> one.getKey().getIds().contains(itemId)).mapToInt(Map.Entry::getValue).max().orElse(0);
	}

	static Set<Integer> wantedIds(Step step, Map<Integer, Integer> held, Map<Integer, Integer> banked, int freeSlots)
	{
		if (step == null)
		{
			return java.util.Collections.emptySet();
		}

		final Set<Integer> ids = new HashSet<>();
		// Only what is still owed.
		owed(step, held, banked, freeSlots).forEach((item, left) -> { if (left > 0) { ids.addAll(item.getIds()); } });
		final List<ItemRef> goal = step.getItemGoal() == null
			? Collections.emptyList() : step.getItemGoal().getHave();

		final Target target = step.getTarget();
		// The parsed purchase list is authoritative.
		if (step.getItems().isEmpty() && goal.isEmpty() && target != null && Target.KIND_ITEM.equals(target.getKind()))
		{
			ids.addAll(target.getIds());
		}
		return ids;
	}

	private boolean ring(Graphics2D graphics, Widget widget, Set<Integer> wanted, Set<String> names,
		Rectangle within)
	{
		if (widget == null || widget.isHidden())
		{
			return false;
		}

		boolean found = matches(widget.getItemId(), widget.getText(), wanted, names);
		if (found)
		{
			final Rectangle bounds = inView(widget.getBounds(), within);
			if (bounds != null)
			{
				Ring.draw(graphics, bounds, config.highlightColor(), PADDING);
				final int left = config.describeHighlightedItems() ? left(widget.getItemId()) : 0;
				if (left > 1) { Ring.drawWord(graphics, bounds, "Buy " + left, config.highlightColor()); }
			}
		}

		final Rectangle inner = widget.getScrollHeight() > widget.getHeight()
			? inView(widget.getBounds(), within) : within;
		found |= ringChildren(graphics, widget.getDynamicChildren(), wanted, names, inner);
		found |= ringChildren(graphics, widget.getStaticChildren(), wanted, names, inner);
		found |= ringChildren(graphics, widget.getNestedChildren(), wanted, names, inner);
		return found;
	}

	static boolean matches(int itemId, String text, Set<Integer> wanted, Set<String> names)
	{
		return wanted.contains(itemId)
			|| text != null && !text.isEmpty() && !names.isEmpty() && names.contains(Text.removeTags(text));
	}

	/** The part of a slot a scrolling list shows; null when it is scrolled away. */
	static Rectangle inView(Rectangle bounds, Rectangle within)
	{
		if (bounds == null || bounds.isEmpty()) { return null; }
		final Rectangle shown = within == null ? bounds : bounds.intersection(within);
		return shown.isEmpty() ? null : shown;
	}

	private boolean ringChildren(Graphics2D graphics, Widget[] children, Set<Integer> wanted,
		Set<String> names, Rectangle within)
	{
		boolean found = false;
		if (children != null)
		{
			for (Widget child : children) { found |= ring(graphics, child, wanted, names, within); }
		}
		return found;
	}
}
