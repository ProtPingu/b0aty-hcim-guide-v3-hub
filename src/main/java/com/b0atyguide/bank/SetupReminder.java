// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.bank;

import com.b0atyguide.B0atyGuideConfig;
import com.b0atyguide.data.Section;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ChatMessageType;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;

/** Says once per bank that the setup screenshot is the real answer. */
@Singleton
public class SetupReminder
{
	private final ChatMessageManager chat;
	private final B0atyGuideConfig config;

	private String toldAbout;

	@Inject
	SetupReminder(ChatMessageManager chat, B0atyGuideConfig config)
	{
		this.chat = chat;
		this.config = config;
	}

	/** Called as the current bank changes. */
	public void onBankChanged(Section section)
	{
		if (section == null)
		{
			return;
		}
		if (section.getId().equals(toldAbout))
		{
			return;
		}
		toldAbout = section.getId();

		if (!config.remindAboutSetup() || section.getImageUrls().isEmpty())
		{
			return;
		}

		final String message = new ChatMessageBuilder()
			.append(ChatColorType.HIGHLIGHT)
			.append(section.getDisplayLabel())
			.append(ChatColorType.NORMAL)
			.append(": check the setup image in the guide panel -- it shows what you "
				+ "should be wearing as well as carrying, which the withdraw list does not.")
			.build();

		chat.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(message)
			.build());
	}

	public void clear()
	{
		toldAbout = null;
	}
}
