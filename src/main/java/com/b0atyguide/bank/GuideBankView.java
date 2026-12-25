// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import java.util.function.IntPredicate;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.BankTagsService;
import net.runelite.client.plugins.banktags.TagManager;

/** Narrows the open bank to one step's items, through RuneLite's own Bank Tags. */
@Singleton
public class GuideBankView
{
	private static final String TAG = "guide list";
	private static final String REMEMBERED_TAB = "tab";

	@Inject
	private PluginManager plugins;

	@Inject
	private TagManager tags;

	@Inject
	private ConfigManager configManager;

	private String shownFor;

	private Boolean asked;

	/** Whether the bank is showing only our list now. */
	public boolean isShowing()
	{
		final BankTagsService service = service();
		return service != null && TAG.equals(service.getActiveTag());
	}

	/** Without Bank Tags there is nothing to narrow the bank with. */
	public boolean isAvailable() { return service() != null; }

	/** True or false once the button has been pressed since the bank was opened, else null. */
	public Boolean getAsked() { return asked; }

	/** The button: the list wins over whatever tab is open now. */
	public void showAsked(String stepId, IntPredicate wanted)
	{
		asked = true;
		shownFor = null;
		show(stepId, wanted);
	}

	/** The button again: the whole bank, and it stays that way until it is next opened. */
	public void hideAsked()
	{
		asked = false;
		close(true);
	}

	/** Whether this step's list has been put up since the bank was opened. */
	public boolean isFor(String stepId) { return stepId.equals(shownFor); }

	public void show(String stepId, IntPredicate wanted)
	{
		final BankTagsService service = service();
		if (service == null || stepId.equals(shownFor)) { return; }
		// Moving on to the next list must not pull the player out of a tab of their own.
		final String active = service.getActiveTag();
		final boolean theirs = shownFor != null && active != null && !TAG.equals(active);
		shownFor = stepId;
		if (theirs) { return; }

		tags.registerTag(TAG, wanted::test);
		service.openBankTag(TAG, BankTagsService.OPTION_NO_LAYOUT);
	}

	/** Next time the bank opens, start from the list again. */
	public void bankClosed()
	{
		shownFor = null;
		asked = null;
		letGo();
	}

	private void letGo()
	{
		final BankTagsService service = service();
		if (service != null
			&& TAG.equals(configManager.getConfiguration(BankTagsPlugin.CONFIG_GROUP, REMEMBERED_TAB)))
		{
			service.closeBankTag();
		}
	}

	/** Give the whole bank back, if it is ours that is showing. */
	public void close(boolean bankOpen)
	{
		shownFor = null;
		final BankTagsService service = bankOpen ? service() : null;
		if (service != null && TAG.equals(service.getActiveTag())) { service.closeBankTag(); }
	}

	public void shutDown(boolean bankOpen)
	{
		close(bankOpen);
		letGo();
		asked = null;
		tags.unregisterTag(TAG);
	}

	private BankTagsService service()
	{
		for (Plugin plugin : plugins.getPlugins())
		{
			if (plugin instanceof BankTagsService)
			{
				return plugins.isPluginEnabled(plugin) ? (BankTagsService) plugin : null;
			}
		}
		return null;
	}
}
