package com.sanguine;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.ui.components.ProgressBar;

class SanguineClanPanel extends PluginPanel
{
	/** The clan's red (#BB2C23), dimmed towards the panel's dark grey. */
	private static final Color DIM_SANGUINE_RED = new Color(0x5D2420);
	private static final int BORDER = 8;
	private static final int BLOCK_PADDING = 8;
	private static final int ICON_GAP = 8;
	private static final int CONTENT_WIDTH = PANEL_WIDTH - 2 * BORDER;
	private static final int BLOCK_WIDTH = CONTENT_WIDTH - 2 * BLOCK_PADDING;

	private final JLabel dataLabel = new JLabel();
	private final JLabel noticeLabel = new JLabel();
	private final IconTextField lookupField = new IconTextField();
	private final JPanel content = new JPanel(new DynamicGridLayout(0, 1, 0, 6));
	private final Consumer<MemberOverview.TaskAction> onTask;
	private final SpriteManager spriteManager;

	// the query the field was last set to, so a redraw does not overwrite typing
	private String shownLookupQuery = "";

	/**
	 * @param onLookup receives the name entered in the lookup field; empty when it is cleared
	 * @param onTask receives the task action once the member has pressed and confirmed it
	 */
	SanguineClanPanel(Runnable onRefresh, Consumer<String> onLookup, Consumer<MemberOverview.TaskAction> onTask, SpriteManager spriteManager)
	{
		this.onTask = onTask;
		this.spriteManager = spriteManager;
		setLayout(new BorderLayout(0, 8));
		setBorder(new EmptyBorder(BORDER, BORDER, BORDER, BORDER));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		var title = new JLabel("Sanguine Clan");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);

		dataLabel.setFont(FontManager.getRunescapeSmallFont());
		dataLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		noticeLabel.setFont(FontManager.getRunescapeSmallFont());
		noticeLabel.setForeground(ColorScheme.BRAND_ORANGE);

		var refresh = new JButton("Refresh");
		refresh.setFocusable(false);
		refresh.setToolTipText("Download from the clan API again (at most once a minute)");
		refresh.addActionListener(e -> onRefresh.run());

		lookupField.setIcon(IconTextField.Icon.SEARCH);
		lookupField.setPreferredSize(new Dimension(PluginPanel.PANEL_WIDTH - 20, 30));
		lookupField.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		lookupField.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		lookupField.setToolTipText("Type an in-game name and press Enter to look a clan member up");
		lookupField.addActionListener(e -> onLookup.accept(lookupField.getText()));
		lookupField.addClearListener(() -> onLookup.accept(""));

		var header = new JPanel(new DynamicGridLayout(0, 1, 0, 4));
		header.setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.add(title);
		header.add(dataLabel);
		header.add(noticeLabel);
		header.add(refresh);
		header.add(lookupField);

		content.setBackground(ColorScheme.DARK_GRAY_COLOR);

		add(header, BorderLayout.NORTH);
		add(content, BorderLayout.CENTER);
		setModel(PanelModel.builder().build());
	}

	void setModel(PanelModel model)
	{
		dataLabel.setText(model.getDataLine() == null ? "Nothing downloaded yet" : model.getDataLine());
		setWrapped(noticeLabel, model.getNotice(), CONTENT_WIDTH);
		noticeLabel.setVisible(model.getNotice() != null);

		var lookup = model.getLookup();
		var lookupQuery = lookup == null ? "" : lookup.getQuery();
		if (!Objects.equals(lookupQuery, shownLookupQuery))
		{
			shownLookupQuery = lookupQuery;
			lookupField.setText(lookupQuery);
		}

		content.removeAll();
		if (lookup != null)
		{
			addLookup(lookup, model.getLookupRankIcon());
		}
		var overview = model.getOverview();
		if (overview == null)
		{
			content.add(wrapped("Your slayer task and the clan's bounties show here once they are downloaded.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
		}
		else
		{
			addOverview(overview, model);
		}
		revalidate();
		repaint();
	}

	private void addLookup(MemberLookup lookup, BufferedImage rankIcon)
	{
		content.add(header("Lookup"));
		var block = block();
		var name = line(lookup.getName(), Color.WHITE);
		if (rankIcon != null)
		{
			name.setIcon(new ImageIcon(rankIcon));
		}
		block.add(name);
		block.add(line(lookup.getSummary(), lookup.isMember() ? ColorScheme.PROGRESS_COMPLETE_COLOR : ColorScheme.LIGHT_GRAY_COLOR));
		for (var detail : lookup.getDetails())
		{
			block.add(wrapped(detail, ColorScheme.LIGHT_GRAY_COLOR, BLOCK_WIDTH));
		}
		content.add(block);
	}

	private void addOverview(MemberOverview overview, PanelModel model)
	{
		if (!overview.getStats().isEmpty() || overview.getProgress() != null || overview.getRank() != null)
		{
			var account = header(model.getAccountName());
			if (model.getRankIcon() != null)
			{
				account.setIcon(new ImageIcon(model.getRankIcon()));
			}
			content.add(account);
			var block = block();
			if (!overview.getStats().isEmpty())
			{
				block.add(stats(overview.getStats()));
			}
			if (overview.getProgress() != null)
			{
				block.add(ranks(overview.getProgress(), model));
				block.add(progress(overview.getProgress()));
			}
			if (overview.getRank() != null)
			{
				block.add(line(overview.getRank(), ColorScheme.LIGHT_GRAY_COLOR));
			}
			content.add(block);
		}

		content.add(header("Slayer task"));
		// the task, the notes and the button share one block
		var slayer = overview.getSlayerTask() != null ? card(overview.getSlayerTask()) : block();
		for (var note : overview.getSlayerNotes())
		{
			slayer.add(wrapped(note, ColorScheme.LIGHT_GRAY_COLOR, BLOCK_WIDTH));
		}
		if (model.getTaskNotice() != null)
		{
			slayer.add(wrapped(model.getTaskNotice(), ColorScheme.BRAND_ORANGE, BLOCK_WIDTH));
		}
		if (overview.getTaskAction() != null)
		{
			slayer.add(taskButton(overview.getTaskAction(), model.isTaskBusy()));
		}
		content.add(slayer);

		content.add(header("Bounties (" + overview.getBounties().size() + ")"));
		for (var bounty : overview.getBounties())
		{
			content.add(card(bounty));
		}
		if (overview.getBounties().isEmpty())
		{
			content.add(wrapped("No open bounties.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
		}
	}

	/** Asks for confirmation first when the action gives up a task. */
	private JButton taskButton(MemberOverview.TaskAction action, boolean busy)
	{
		var button = new JButton(busy ? "Asking the Slayer Master..." : action.getLabel());
		button.setFocusable(false);
		button.setEnabled(!busy);
		if (!busy)
		{
			button.setBackground(DIM_SANGUINE_RED);
			button.setForeground(Color.WHITE);
		}
		button.setToolTipText("Asks the clan API, which posts your new task in the clan Discord as /slayer does");
		button.addActionListener(e ->
		{
			if (action.getConfirmation() == null || JOptionPane.showConfirmDialog(this, action.getConfirmation(), action.getLabel(),
				JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION)
			{
				// the action that was confirmed, even if the panel has redrawn since
				onTask.accept(action);
			}
		});
		return button;
	}

	/** Each value above its label, side by side. */
	private static JPanel stats(List<MemberOverview.Stat> stats)
	{
		var row = new JPanel(new GridLayout(1, 0, ICON_GAP, 0));
		row.setOpaque(false);
		for (var stat : stats)
		{
			var value = line(stat.getValue(), Color.WHITE);
			value.setFont(FontManager.getRunescapeBoldFont());
			var cell = new JPanel(new DynamicGridLayout(0, 1, 0, 2));
			cell.setOpaque(false);
			cell.add(value);
			cell.add(line(stat.getLabel(), ColorScheme.LIGHT_GRAY_COLOR));
			row.add(cell);
		}
		return row;
	}

	/** The row above the progress bar: the current rank on the left, the points to the next on the right, each with its icon. */
	private static JPanel ranks(MemberOverview.Progress progress, PanelModel model)
	{
		var next = rank(progress.getToNext(), model.getNextRankIcon());
		next.setHorizontalTextPosition(SwingConstants.LEFT);
		var row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(4, 0, 0, 0));
		row.add(rank(progress.getRank(), model.getPointsRankIcon()), BorderLayout.WEST);
		row.add(next, BorderLayout.EAST);
		return row;
	}

	private static JLabel rank(String name, BufferedImage icon)
	{
		var label = line(name, Color.WHITE);
		if (icon != null)
		{
			label.setIcon(new ImageIcon(icon));
		}
		return label;
	}

	private static ProgressBar progress(MemberOverview.Progress progress)
	{
		var bar = new ProgressBar();
		bar.setBackground(ColorScheme.MEDIUM_GRAY_COLOR);
		bar.setForeground(ColorScheme.PROGRESS_INPROGRESS_COLOR);
		bar.setMaximumValue(100);
		bar.setValue(progress.getPercent());
		bar.setCenterLabel(progress.getPercent() + "%");
		return bar;
	}

	private static JLabel header(String title)
	{
		var label = new JLabel();
		label.putClientProperty("html.disable", Boolean.TRUE);
		label.setText(title);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(Color.WHITE);
		label.setIconTextGap(ICON_GAP);
		label.setBorder(new EmptyBorder(10, 0, 2, 0));
		return label;
	}

	private static JPanel block()
	{
		var block = new JPanel(new DynamicGridLayout(0, 1, 0, 4));
		block.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		block.setBorder(new EmptyBorder(7, BLOCK_PADDING, 7, BLOCK_PADDING));
		return block;
	}

	private JPanel card(MemberOverview.Card card)
	{
		var block = block();
		var title = line(card.getTitle(), Color.WHITE);
		if (card.getSprite() != null)
		{
			spriteManager.addSpriteTo(title, card.getSprite(), 0);
		}
		block.add(title);
		for (var detail : card.getDetails())
		{
			block.add(wrapped(detail, ColorScheme.LIGHT_GRAY_COLOR, BLOCK_WIDTH));
		}
		return block;
	}

	/** A single-line label. The text comes from the API, so HTML rendering is disabled. */
	private static JLabel line(String text, Color color)
	{
		var label = new JLabel();
		label.putClientProperty("html.disable", Boolean.TRUE);
		label.setText(text);
		label.setIconTextGap(ICON_GAP);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(color);
		return label;
	}

	private static JLabel wrapped(String text, Color color, int width)
	{
		var label = new JLabel();
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(color);
		setWrapped(label, text, width);
		return label;
	}

	/** Sets text that wraps at {@code width}. The width is set on the HTML view so the layout gets the wrapped height. */
	private static void setWrapped(JLabel label, String text, int width)
	{
		label.setText(wrap(text));
		var html = (View) label.getClientProperty(BasicHTML.propertyKey);
		if (html != null)
		{
			html.setSize(width, 0);
		}
	}

	/** Escapes the text and wraps it in HTML, which is what makes a label wrap. */
	private static String wrap(String text)
	{
		return text == null ? "" : "<html>" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</html>";
	}
}
