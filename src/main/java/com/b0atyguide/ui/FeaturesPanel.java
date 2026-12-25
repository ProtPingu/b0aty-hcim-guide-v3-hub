// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import com.b0atyguide.look.Look;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** A short list of the things this plugin does that a player would not find on their own. */
class FeaturesPanel extends Slab
{
	private static final String[][] FEATURES = {
		{"Search a bank in game",
			"Type bank150, bank 150, or bank #150 in the bank search to see what "
				+ "that bank needs. Works with or without Bank Tags."},
		{"See what you are missing",
			"Items a bank asks for that you are not carrying are ringed in the "
				+ "bank. Inventory rings show resolved items to interact with now."},
		{"Right-click any step",
			"Highlights it in the world without ticking it, so you can look "
				+ "ahead. Left-click anywhere on a step to tick it."},
		{"Tick a whole bank",
			"The ring on a bank header ticks all of it. Steps you ticked "
				+ "by hand are remembered, so pressing it by accident costs "
				+ "nothing."},
		{"See what is coming up",
			"Coming up, under the search box, lists what the next banks want that "
				+ "you do not have. Open your bank once so it knows what is in it."},
		{"Join half way",
			"Find my place works out your bank from your quests, diaries and "
				+ "levels, and ticks what comes before it once you say so."},
		{"Know what to keep",
			"Point at an item in your bag to see where the guide uses it. Drop, "
				+ "sell and alchemy say it too."},
		{"Something wrong?",
			"Copy a report, under the step you are on, has all that is needed "
				+ "to find the bug."},
		{"Some steps tick themselves",
			"Supported quest, diary, skill, travel, acquisition and recipe steps "
				+ "can complete automatically. Other steps are yours to tick."},
		{"Watch the episode",
			"The link at the bottom opens the video for the bank you are on."},
	};

	private final JPanel body = new JPanel();
	private final JLabel header = new JLabel();
	private boolean expanded;

	/** @param fontSize the panel's step font size, so this matches it */
	FeaturesPanel(IntSupplier fontSize, Consumer<Boolean> onDismiss, boolean startExpanded)
	{
		super(new BorderLayout(), Look.FLOE);
		this.expanded = startExpanded;

		setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

		header.setText("What this plugin can do");
		header.setHorizontalTextPosition(JLabel.LEFT);
		header.setIconTextGap(8);
		header.setForeground(Look.SNOW);
		header.setFont(Look.bold(fontSize.getAsInt()));
		header.setCursor(new Cursor(Cursor.HAND_CURSOR));
		header.setToolTipText("Things you would not find on your own");
		header.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				setExpanded(!FeaturesPanel.this.expanded);
			}
		});
		add(header, BorderLayout.NORTH);

		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setOpaque(false);
		body.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));

		for (String[] feature : FEATURES)
		{
			body.add(row(feature[0], feature[1], fontSize.getAsInt()));
		}

		final JLabel dismiss = new JLabel("Hide this");
		dismiss.setForeground(Look.ICE);
		dismiss.setFont(Look.font(fontSize.getAsInt() - 2));
		dismiss.setCursor(new Cursor(Cursor.HAND_CURSOR));
		dismiss.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		dismiss.setToolTipText("Turn it back on under Panel in the plugin settings");
		dismiss.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				onDismiss.accept(Boolean.FALSE);
			}
		});
		body.add(dismiss);

		add(body, BorderLayout.CENTER);
		setExpanded(startExpanded);
	}

	private void setExpanded(boolean expand)
	{
		this.expanded = expand;
		header.setIcon(new LineIcon(expand ? LineIcon.Kind.DOWN : LineIcon.Kind.RIGHT, 10, Look.MIST));
		body.setVisible(expand);
		revalidate();
		repaint();
	}

	private static JPanel row(String title, String detail, int fontSize)
	{
		final JPanel panel = new JPanel(new BorderLayout());
		panel.setOpaque(false);
		panel.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));

		final JLabel name = new JLabel(title);
		name.setForeground(Look.SNOW);
		name.setFont(Look.bold(fontSize - 1));

		// A wrapping text area rather than an HTML label: the sidebar is resizable, and an HTML label needs its
		// wrap width baked into the markup, which is what clipped the step rows.
		final WrappedText text = new WrappedText(detail, Look.MIST);
		text.setFont(Look.font(fontSize - 2));

		panel.add(name, BorderLayout.NORTH);
		panel.add(text, BorderLayout.CENTER);
		return panel;
	}
}
