package com.sanguine;

import com.sanguine.api.ApiApprovalQueue;
import com.sanguine.api.ApiRaidGroups;
import com.sanguine.api.RaidGroupRequest;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.text.ParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingConstants;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.ui.components.ProgressBar;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;

class SanguineClanPanel extends PluginPanel
{
	/** The clan's red (#BB2C23), dimmed towards the panel's dark grey. */
	private static final Color DIM_SANGUINE_RED = new Color(0x5D2420);
	private static final Color FIRST = new Color(0xF2C94C);
	private static final Color SECOND = new Color(0x9CC3EB);
	private static final Color THIRD = new Color(0xB08D6E);
	private static final Color QUIET = new Color(0x8A8A8A);
	private static final int BORDER = 8;
	private static final int ARROW = 12;
	private static final int ARROW_GAP = 4;
	/** The title stored among the collapsed sections while the slayer task's list of drops is open. */
	private static final String TASK_DROPS = "Slayer task drops";
	private static final ImageIcon OPEN = arrow(true, ColorScheme.LIGHT_GRAY_COLOR);
	private static final ImageIcon OPEN_HOVER = arrow(true, Color.WHITE);
	private static final ImageIcon SHUT = arrow(false, ColorScheme.LIGHT_GRAY_COLOR);
	private static final ImageIcon SHUT_HOVER = arrow(false, Color.WHITE);
	private static final int BLOCK_PADDING = 8;
	private static final int BLOCK_EDGE = 7;
	/** The bar down the left of the raid group the member is in. */
	private static final int OWN_BAR = 3;
	// the band behind a raid group's name and count, which sets one group apart from the next
	private static final Color BAND = ColorScheme.DARKER_GRAY_COLOR.darker();
	private static final int BAND_EDGE = 5;
	/** The ground behind each of a raid group's tags, which sets them apart from the lines of text under them. */
	private static final Color TAG = DIM_SANGUINE_RED;
	private static final int ICON_GAP = 8;
	/** Added above a line that is set apart from the one before it. */
	private static final int APART_GAP = 6;
	/** No boss, raid or skill sprite is wider. */
	private static final int SPRITE_WIDTH = 25;
	/** The padding either side of a tab's name. A tab's own 10 is too wide for four tabs, two of them with counts. */
	private static final int TAB_PADDING = 5;
	private static final int BUTTON_GAP = 4;
	/** Less than a button's own, so two role buttons with their sprites fit side by side. */
	private static final Insets ROLE_BUTTON_MARGIN = new Insets(2, 2, 2, 2);
	/** The width and height of the sprite before a line, about as tall as its text. */
	private static final int LINE_SPRITE = 16;
	/** Stands in for a sprite that has not arrived yet, or that a line lacks, so nothing shifts when one does. */
	private static final ImageIcon NO_LINE_SPRITE = new ImageIcon(new BufferedImage(LINE_SPRITE, LINE_SPRITE, BufferedImage.TYPE_INT_ARGB));
	private static final int CONTENT_WIDTH = PANEL_WIDTH - 2 * BORDER;
	private static final int BLOCK_WIDTH = CONTENT_WIDTH - 2 * BLOCK_PADDING;
	/** The API acts on no roster older than this. */
	private static final int ROSTER_STALE_DAYS = 7;

	private final JLabel dataLabel = new JLabel();
	private final JLabel uploadLabel = new JLabel();
	private final JLabel noticeLabel = new JLabel();
	private final IconTextField lookupField = new IconTextField();
	private final JPanel header;
	private final JPanel clan = tabContent();
	private final JPanel raids = tabContent();
	private final JPanel history = tabContent();
	private final JPanel now = tabContent();
	private final JPanel ranks = tabContent();
	private final JPanel roster = tabContent();
	// what every member sees, and the staff tools, whose tab only staff are given
	private final MaterialTabGroup views;
	private final MaterialTab clanTab;
	private final MaterialTab raidsTab;
	private final MaterialTab staffTab;
	private final MaterialTabGroup staffTabs;
	private final MaterialTab nowTab;
	private final MaterialTab ranksTab;
	private final MaterialTab rosterTab;
	private final Consumer<MemberOverview.TaskAction> onTask;
	private final Consumer<MemberOverview.SkipOrder> onBuySkips;
	private final Consumer<RaidGroupRequest> onRaidGroup;
	private final Consumer<String> onCollapse;
	private final Runnable onClosed;
	private final SpriteManager spriteManager;

	// the query the field was last set to, so a redraw does not overwrite typing
	private String shownLookupQuery = "";

	/**
	 * @param onLookup receives the name entered in the lookup field; empty when it is cleared
	 * @param onTask receives the task action once the member has pressed and confirmed it
	 * @param onBuySkips receives a skip purchase once the member has chosen how many and confirmed it
	 * @param onRaidGroup receives a change to a raid group once the member has pressed its button
	 * @param onCollapse receives the title of a section whose header was clicked, or of a summarised line that was clicked
	 */
	SanguineClanPanel(Runnable onRefresh, Consumer<String> onLookup, Consumer<MemberOverview.TaskAction> onTask,
		Consumer<MemberOverview.SkipOrder> onBuySkips, Consumer<RaidGroupRequest> onRaidGroup, Consumer<String> onCollapse, Runnable onClosed,
		SpriteManager spriteManager)
	{
		this.onClosed = onClosed;
		this.onTask = onTask;
		this.onBuySkips = onBuySkips;
		this.onRaidGroup = onRaidGroup;
		this.onCollapse = onCollapse;
		this.spriteManager = spriteManager;
		setLayout(new BorderLayout(0, 8));
		setBorder(new EmptyBorder(BORDER, BORDER, BORDER, BORDER));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		var title = new JLabel("Sanguine Clan");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);

		dataLabel.setFont(FontManager.getRunescapeSmallFont());
		dataLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		uploadLabel.setFont(FontManager.getRunescapeSmallFont());
		uploadLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		noticeLabel.setFont(FontManager.getRunescapeSmallFont());
		noticeLabel.setForeground(ColorScheme.BRAND_ORANGE);

		var refresh = new JButton("Refresh");
		refresh.setFocusable(false);
		refresh.setToolTipText("Refresh (at most once a minute)");
		refresh.addActionListener(e -> onRefresh.run());

		lookupField.setIcon(IconTextField.Icon.SEARCH);
		lookupField.setPreferredSize(new Dimension(PluginPanel.PANEL_WIDTH - 20, 30));
		lookupField.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		lookupField.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		lookupField.setToolTipText("Enter an in-game name to look up");
		lookupField.addActionListener(e ->
		{
			showLookup();
			onLookup.accept(lookupField.getText());
		});
		lookupField.addClearListener(() -> onLookup.accept(""));

		header = new JPanel(new DynamicGridLayout(0, 1, 0, 4));
		header.setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.add(title);
		header.add(dataLabel);
		header.add(noticeLabel);
		header.add(refresh);
		header.add(lookupField);

		var display = display();
		views = new MaterialTabGroup(display);
		views.setLayout(new FlowLayout(FlowLayout.CENTER, 0, 0));
		header.add(views);

		var staffHeader = new JPanel(new DynamicGridLayout(0, 1, 0, 4));
		staffHeader.setBackground(ColorScheme.DARK_GRAY_COLOR);
		staffHeader.add(uploadLabel);
		var staffDisplay = display();
		staffTabs = new MaterialTabGroup(staffDisplay);
		// no gap between the tabs, here and above: the titles with their counts only just fit the panel
		staffTabs.setLayout(new FlowLayout(FlowLayout.CENTER, 0, 0));
		staffHeader.add(staffTabs);
		var staff = new JPanel(new BorderLayout(0, 8));
		staff.setBackground(ColorScheme.DARK_GRAY_COLOR);
		staff.add(staffHeader, BorderLayout.NORTH);
		staff.add(staffDisplay, BorderLayout.CENTER);

		clanTab = tab(views, "Clan", clan);
		raidsTab = tab(views, "Raids", raids);
		tab(views, "History", history);
		staffTab = tab(views, "Staff", staff);
		nowTab = tab(staffTabs, "Now", now);
		ranksTab = tab(staffTabs, "Ranks", ranks);
		rosterTab = tab(staffTabs, "Roster", roster);
		views.select(clanTab);
		staffTabs.select(nowTab);

		add(header, BorderLayout.NORTH);
		add(display, BorderLayout.CENTER);
		setModel(PanelModel.builder().build());
	}

	/** Where a tab group puts the content of its selected tab. */
	private static JPanel display()
	{
		var display = new JPanel(new BorderLayout());
		display.setBackground(ColorScheme.DARK_GRAY_COLOR);
		return display;
	}

	private static MaterialTab tab(MaterialTabGroup group, String name, JPanel content)
	{
		var tab = new MaterialTab(name, group, content)
		{
			@Override
			public Insets getInsets()
			{
				return getInsets(new Insets(0, 0, 0, 0));
			}

			// a tab sets its border again each time it is chosen, so the padding is narrowed here
			@Override
			public Insets getInsets(Insets insets)
			{
				var own = super.getInsets(insets);
				own.left = TAB_PADDING;
				own.right = TAB_PADDING;
				return own;
			}
		};
		tab.setFont(FontManager.getRunescapeSmallFont());
		group.addTab(tab);
		return tab;
	}

	/** Brings the lookup result to the front: for staff it is on a tab of the staff view. */
	void showLookup()
	{
		if (staffTab.getParent() == null)
		{
			views.select(clanTab);
			return;
		}
		views.select(staffTab);
		staffTabs.select(nowTab);
	}

	@Override
	public void onDeactivate()
	{
		onClosed.run();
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

		clan.removeAll();
		if (lookup != null && !model.isStaff())
		{
			addLookup(clan, lookup, model.getLookupRankIcon());
		}
		var overview = model.getOverview();
		if (overview == null)
		{
			clan.add(wrapped("Your slayer task and bounties show here once downloaded.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
		}
		else
		{
			addOverview(overview, model);
		}
		setHistory(overview, model.getCollapsed());

		var board = model.getRaids();
		setRaids(board, model.getCollapsed());
		if (board == null)
		{
			leave(raidsTab);
		}
		else
		{
			if (raidsTab.getParent() == null)
			{
				// after the Clan tab
				views.add(raidsTab, 1);
			}
			raidsTab.setText(tabTitle("Raids", board.shown()));
		}

		if (model.isStaff())
		{
			views.add(staffTab);
			staffTab.setText(tabTitle("Staff", setStaffModel(model)));
		}
		else
		{
			leave(staffTab);
		}
		revalidate();
		repaint();
	}

	/** Takes a tab away, showing the Clan tab in its place if it was the one open. */
	private void leave(MaterialTab tab)
	{
		views.remove(tab);
		if (tab.isSelected())
		{
			views.select(clanTab);
		}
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
			clan.add(account);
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
			clan.add(block);
		}

		var collapsed = model.getCollapsed();
		if (open(clan, "Slayer task", header("Slayer task"), collapsed))
		{
			// the task, the notes and the button share one block
			var slayer = overview.getSlayerTask() != null ? taskCard(overview.getSlayerTask(), collapsed.contains(TASK_DROPS)) : block();
			overview.getSlayerNotes().forEach(note -> slayer.add(wrapped(note, ColorScheme.LIGHT_GRAY_COLOR, BLOCK_WIDTH)));
			if (model.getTaskNotice() != null)
			{
				slayer.add(wrapped(model.getTaskNotice(), ColorScheme.BRAND_ORANGE, BLOCK_WIDTH));
			}
			if (overview.getTaskAction() != null)
			{
				slayer.add(taskButton(overview.getTaskAction(), model.isTaskBusy()));
			}
			if (overview.getSkipOffer() != null)
			{
				slayer.add(skipButton(overview.getSkipOffer(), model.isPurchaseBusy()));
			}
			clan.add(slayer);
		}

		if (open(clan, "Bounties", header("Bounties", overview.getBounties().size()), collapsed))
		{
			overview.getBounties().forEach(bounty -> clan.add(card(bounty)));
			if (overview.getBounties().isEmpty())
			{
				clan.add(wrapped("No open bounties.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			}
		}

		if (overview.getEvents() != null && open(clan, "Events", header("Events", overview.getEvents().size()), collapsed))
		{
			overview.getEvents().forEach(event -> clan.add(post(event)));
			if (overview.getEvents().isEmpty())
			{
				clan.add(wrapped("No events running.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			}
		}
		if (!overview.getAnnouncements().isEmpty() && open(clan, "Announcements", header("Announcements"), collapsed))
		{
			overview.getAnnouncements().forEach(announcement -> clan.add(post(announcement)));
		}
	}

	/**
	 * The raid finder's tab: the member's own group, or the button that starts one, then the groups
	 * with room, each raid's in a section of its own.
	 *
	 * @param board null hides the tab
	 */
	private void setRaids(RaidBoard board, Set<String> collapsed)
	{
		raids.removeAll();
		if (board == null)
		{
			return;
		}
		if (board.getNote() != null)
		{
			raids.add(wrapped(board.getNote(), ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			return;
		}
		if (board.getNotice() != null)
		{
			raids.add(wrapped(board.getNotice(), ColorScheme.BRAND_ORANGE, CONTENT_WIDTH));
		}
		var mine = board.getMine();
		if (mine != null)
		{
			raids.add(raidCard(mine, List.of(ownButtons(mine, board.getUnavailable())), true));
		}
		else if (board.isFree() && !board.getRaids().isEmpty())
		{
			raids.add(startButton(board));
		}
		board.sections().forEach(section ->
		{
			if (!open(raids, "Raids: " + section.getRaid(), header(section.getRaid(), section.getGroups().size()), collapsed))
			{
				return;
			}
			section.getGroups().forEach(joinable ->
				raids.add(raidCard(joinable, board.isFree() ? joinButtons(joinable, board.getUnavailable()) : List.of(), false)));
		});
		if (board.shown() == 0)
		{
			raids.add(wrapped("No open groups.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
		}
	}

	/**
	 * A raid group: its raid and how full it is in a darker band, over who is in it and what the
	 * member can do about it.
	 *
	 * @param own whether the member is in it: a green bar down its left edge marks it
	 */
	private JPanel raidCard(RaidBoard.Listing group, List<JComponent> actions, boolean own)
	{
		// the bar takes its width from the padding, so the content stays as wide as any other group's
		var left = own ? BLOCK_PADDING - OWN_BAR : BLOCK_PADDING;
		var count = line(group.getFilled(), Color.WHITE);
		var sprite = group.getSprite();
		var raid = wrapped(group.getRaid(), Color.WHITE,
			BLOCK_WIDTH - ICON_GAP - count.getPreferredSize().width - (sprite == null ? 0 : SPRITE_WIDTH + ICON_GAP));
		if (sprite != null)
		{
			raid.setIconTextGap(ICON_GAP);
			spriteManager.addSpriteTo(raid, sprite, 0);
		}
		var band = new JPanel(new BorderLayout(ICON_GAP, 0));
		band.setBackground(BAND);
		band.setBorder(new EmptyBorder(BAND_EDGE, left, BAND_EDGE, BLOCK_PADDING));
		band.add(raid, BorderLayout.CENTER);
		band.add(count, BorderLayout.EAST);

		var body = block();
		body.setBorder(new EmptyBorder(BLOCK_EDGE, left, BLOCK_EDGE, BLOCK_PADDING));
		var tags = tags(group.getTags());
		tags.setToolTipText(group.getTagTip());
		body.add(tags);
		group.getDetails().forEach(detail -> body.add(line(detail)));
		group.getMembers().forEach(member -> body.add(raider(member)));
		group.getNotes().forEach(note -> body.add(line(note)));
		actions.forEach(body::add);

		var card = new JPanel(new BorderLayout());
		card.setBorder(own ? new MatteBorder(0, OWN_BAR, 0, 0, ColorScheme.PROGRESS_COMPLETE_COLOR) : null);
		card.add(band, BorderLayout.NORTH);
		card.add(body, BorderLayout.CENTER);
		return card;
	}

	/** A raid group's tags side by side, each on a ground of its own, onto a second row when one is not enough. */
	private static JLabel tags(List<String> tags)
	{
		var label = new JLabel();
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(Color.WHITE);
		setHtml(label, tags.stream()
			// with spaces that do not break, a tag moves to the next row whole
			.map(tag -> String.format("<span style='background-color:#%06x'>&nbsp;%s&nbsp;</span>", TAG.getRGB() & 0xFFFFFF, escaped(tag.replace(' ', '\u00a0'))))
			.collect(Collectors.joining(" ", "<html>", "</html>")), BLOCK_WIDTH);
		return label;
	}

	/**
	 * Someone in a raid group: their name at one edge of the card and their role at the other, so
	 * the names read down one side and the roles down the other. The role follows the name
	 * instead where the two do not fit one line.
	 */
	private JComponent raider(RaidBoard.Raider raider)
	{
		var name = raider.getName();
		if (raider.getRole() == null)
		{
			return line(name);
		}
		var role = line(raider.getRole(), ColorScheme.LIGHT_GRAY_COLOR);
		var said = name.getText() + name.getAsides().stream().map(aside -> " " + aside.getText()).collect(Collectors.joining());
		var taken = (name.getSprite() == null ? 0 : LINE_SPRITE + ICON_GAP) + role.getFontMetrics(role.getFont()).stringWidth(said)
			+ ICON_GAP + role.getPreferredSize().width;
		if (taken > BLOCK_WIDTH)
		{
			return line(new MemberOverview.Line(name.getText(), name.getTone(), name.getSprite(),
				Stream.concat(Stream.of(new MemberOverview.Aside(raider.getRole(), MemberOverview.Tone.PLAIN)), name.getAsides().stream())
					.collect(Collectors.toUnmodifiableList())));
		}
		var row = new JPanel(new BorderLayout(ICON_GAP, 0));
		row.setOpaque(false);
		row.add(line(name), BorderLayout.CENTER);
		row.add(role, BorderLayout.EAST);
		return row;
	}

	/** What a raid group button says: its action, with the reason it is disabled when it is. */
	private static String raidLabel(String action, String unavailable)
	{
		return unavailable == null ? action : action + " (" + unavailable + ")";
	}

	/** Opens the Start dialog. Nothing is sent until it is confirmed. */
	private JButton startButton(RaidBoard board)
	{
		var button = new JButton(raidLabel("Start a group", board.getUnavailable()));
		enableAction(button, board.getUnavailable() == null);
		button.setToolTipText("Also posted in the clan Discord.");
		button.addActionListener(e ->
		{
			var form = new StartForm(board.getRaids(), board.getIntensities(), board.getLastStart());
			if (JOptionPane.showConfirmDialog(this, form.fields(), "Start a raid group", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION)
			{
				onRaidGroup.accept(form.request());
			}
		});
		return button;
	}

	/**
	 * The Start dialog's choices for a new raid group. Each depends on the ones above it: the sizes,
	 * routes and raid levels on the raid, the roles on the route or the team size. A choice the raid
	 * does not have is not shown.
	 */
	static final class StartForm
	{
		private final JPanel form = new JPanel(new GridLayout(0, 2, 6, 4));
		private final JComboBox<RaidBoard.RaidChoice> raid;
		private final JComboBox<RaidBoard.Size> size = new JComboBox<>();
		private final JComboBox<ApiRaidGroups.Route> route = new JComboBox<>();
		private final JSpinner level = new JSpinner();
		private final JComboBox<String> loot = new JComboBox<>(new String[]{"Split", "Free for all"});
		private final JComboBox<ApiRaidGroups.Intensity> intensity;
		private final JComboBox<ApiRaidGroups.Role> role = new JComboBox<>();

		/**
		 * @param intensities the one for no intensity first
		 * @param last the group the member last started, to open on its choices; null for the defaults
		 */
		StartForm(List<RaidBoard.RaidChoice> raids, List<ApiRaidGroups.Intensity> intensities, RaidGroupRequest last)
		{
			raid = new JComboBox<>(raids.toArray(new RaidBoard.RaidChoice[0]));
			intensity = new JComboBox<>(intensities.toArray(new ApiRaidGroups.Intensity[0]));
			raid.addActionListener(change -> fitRaid());
			size.addActionListener(change -> fitRoles());
			route.addActionListener(change -> fitRoles());
			fitRaid();
			raids.stream()
				.filter(choice -> last != null && choice.getMetric().equals(last.getMetric()))
				.findFirst()
				.ifPresent(chosen -> choose(chosen, intensities, last));
		}

		private RaidBoard.RaidChoice chosenRaid()
		{
			return (RaidBoard.RaidChoice) raid.getSelectedItem();
		}

		/** The team's roles: its route's, or without a route its size's. */
		private List<ApiRaidGroups.Role> roles()
		{
			return chosenRaid().roles((RaidBoard.Size) size.getSelectedItem(), (ApiRaidGroups.Route) route.getSelectedItem());
		}

		private void fitRaid()
		{
			var chosen = chosenRaid();
			size.setModel(new DefaultComboBoxModel<>(chosen.getSizes().toArray(new RaidBoard.Size[0])));
			size.setSelectedItem(chosen.usualSize());
			// the first is the one for no route
			route.setModel(new DefaultComboBoxModel<>(chosen.getRoutes().toArray(new ApiRaidGroups.Route[0])));
			var levels = chosen.getLevels();
			if (levels != null)
			{
				level.setModel(new SpinnerNumberModel(levels.getMin(), levels.getMin(), levels.getMax(), levels.getStep()));
			}
			fitRoles();
		}

		private void fitRoles()
		{
			var roles = roles();
			role.setModel(new DefaultComboBoxModel<>(roles.toArray(new ApiRaidGroups.Role[0])));
			// the last is the one for any role, or for no role
			role.setSelectedIndex(roles.size() - 1);
			showRows();
		}

		/** Lays out the rows this raid and team have, and resizes the dialog to fit them when it is showing. */
		private void showRows()
		{
			// rebuilding the rows removes and re-adds the box in use, so its keyboard focus is given back below
			var focused = Stream.of(raid, size, route).filter(JComponent::isFocusOwner).findFirst();
			form.removeAll();
			row("Raid", raid);
			row("Team size", size);
			if (route.getItemCount() > 0)
			{
				row("Route", route);
			}
			if (chosenRaid().getLevels() != null)
			{
				row("Raid level", level);
			}
			row("Loot", loot);
			// optional, so it is offered only when the API lists some
			if (intensity.getItemCount() > 1)
			{
				row("Intensity", intensity);
			}
			// a route with no named roles offers only "No role", so there is nothing to choose
			if (role.getItemCount() > 1)
			{
				row("Your role", role);
			}
			form.revalidate();
			Optional.ofNullable(SwingUtilities.getWindowAncestor(form)).ifPresent(Window::pack);
			focused.ifPresent(JComponent::requestFocusInWindow);
		}

		private void row(String name, JComponent choice)
		{
			form.add(new JLabel(name));
			form.add(choice);
		}

		/** The raid level chosen, rounded down to one of the raid's steps; null in a raid without levels. */
		private Integer level()
		{
			var levels = chosenRaid().getLevels();
			if (levels == null)
			{
				return null;
			}
			// if the typed level is invalid, the spinner keeps its last valid one
			committed(level);
			var chosen = (Integer) level.getValue();
			return chosen - (chosen - levels.getMin()) % levels.getStep();
		}

		/** Selects the choices of an earlier group. Any the raid no longer offers keep their default: a combo box ignores an item it does not have. */
		private void choose(RaidBoard.RaidChoice chosen, List<ApiRaidGroups.Intensity> intensities, RaidGroupRequest last)
		{
			raid.setSelectedItem(chosen);
			size.setSelectedItem(new RaidBoard.Size(last.getSize()));
			chosen.getRoutes().stream().filter(known -> Objects.equals(known.getId(), last.getRoute())).findFirst().ifPresent(route::setSelectedItem);
			Optional.ofNullable(chosen.getLevels())
				.filter(levels -> last.getLevel() != null && last.getLevel() >= levels.getMin() && last.getLevel() <= levels.getMax())
				.ifPresent(levels -> level.setValue(last.getLevel()));
			loot.setSelectedIndex(last.isSplit() ? 0 : 1);
			intensities.stream().filter(known -> Objects.equals(known.getId(), last.getIntensity())).findFirst().ifPresent(intensity::setSelectedItem);
			roles().stream().filter(known -> known.getId().equals(last.getRole())).findFirst().ifPresent(role::setSelectedItem);
		}

		JPanel fields()
		{
			return form;
		}

		RaidGroupRequest request()
		{
			var chosenRoute = (ApiRaidGroups.Route) route.getSelectedItem();
			var chosenRole = (ApiRaidGroups.Role) role.getSelectedItem();
			return RaidGroupRequest.start(chosenRaid().getMetric(), ((RaidBoard.Size) size.getSelectedItem()).getMembers(),
				chosenRoute == null ? null : chosenRoute.getId(), level(), loot.getSelectedIndex() == 0,
				((ApiRaidGroups.Intensity) intensity.getSelectedItem()).getId(), chosenRole == null ? null : chosenRole.getId());
		}
	}

	/**
	 * A Join button for each role the group has open. With one way in (a team without roles, or a
	 * route whose named roles are taken) there is a single button that says just Join.
	 */
	private List<JComponent> joinButtons(RaidBoard.Listing group, String unavailable)
	{
		if (group.getRoles().size() <= 1)
		{
			var role = group.getRoles().stream().findFirst().map(ApiRaidGroups.Role::getId).orElse(null);
			return List.of(joinButton(raidLabel("Join", unavailable), group.getId(), role, unavailable));
		}
		var roles = group.getRoles().stream()
			.map(role -> roleButton(group.getId(), role, unavailable))
			.collect(Collectors.toUnmodifiableList());
		// two to a row while every label fits in half the width
		var beside = roles.stream().allMatch(button -> button.getPreferredSize().width <= (BLOCK_WIDTH - BUTTON_GAP) / 2);
		var buttons = new JPanel(new GridLayout(0, beside ? 2 : 1, BUTTON_GAP, BUTTON_GAP));
		buttons.setOpaque(false);
		roles.forEach(buttons::add);
		return List.of(line(raidLabel("Join as", unavailable), ColorScheme.LIGHT_GRAY_COLOR), buttons);
	}

	/** @param role null in a team without roles */
	private JButton joinButton(String label, String groupId, String role, String unavailable)
	{
		var button = groupButton(label, unavailable);
		button.addActionListener(e -> onRaidGroup.accept(RaidGroupRequest.join(groupId, role)));
		return button;
	}

	/** A Join button for one role: its name in small type, after its sprite when it has one. */
	private JButton roleButton(String groupId, ApiRaidGroups.Role role, String unavailable)
	{
		var button = joinButton(role.getLabel(), groupId, role.getId(), unavailable);
		button.setFont(FontManager.getRunescapeSmallFont());
		button.setMargin(ROLE_BUTTON_MARGIN);
		var sprite = RaidBoard.roleSprite(role);
		if (sprite != null)
		{
			button.setIcon(NO_LINE_SPRITE);
			lineSprite(sprite, button::setIcon);
		}
		return button;
	}

	/** A button on a raid group, in the plain grey: only the one that starts a group has the clan's red. */
	private static JButton groupButton(String label, String unavailable)
	{
		var button = new JButton(label);
		button.setFocusable(false);
		button.setEnabled(unavailable == null);
		return button;
	}

	/**
	 * What the member can do with their own group. Its leader can reopen it once its raid has begun,
	 * remove someone and close it; anyone else can leave.
	 */
	private JComponent ownButtons(RaidBoard.Listing group, String unavailable)
	{
		var buttons = new JPanel(new GridLayout(0, 1, BUTTON_GAP, BUTTON_GAP));
		buttons.setOpaque(false);
		if (group.isLed() && group.isInRaid())
		{
			var reopen = groupButton(raidLabel("Reopen", unavailable), unavailable);
			reopen.addActionListener(e -> onRaidGroup.accept(RaidGroupRequest.reopen(group.getId())));
			buttons.add(reopen);
		}
		if (!group.getOthers().isEmpty())
		{
			buttons.add(removeButton(group, unavailable));
		}
		buttons.add(leaveButton(group, unavailable));
		return buttons;
	}

	private JButton removeButton(RaidBoard.Listing group, String unavailable)
	{
		var button = groupButton(raidLabel("Remove a member", unavailable), unavailable);
		button.addActionListener(e ->
		{
			var member = new JComboBox<>(group.getOthers().stream().map(ApiRaidGroups.Member::getRsn).toArray(String[]::new));
			if (JOptionPane.showConfirmDialog(this, member, "Remove from the group", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION)
			{
				onRaidGroup.accept(RaidGroupRequest.remove(group.getId(), group.getOthers().get(member.getSelectedIndex()).getDiscordId()));
			}
		});
		return button;
	}

	/** Asks for confirmation first when the member leads the group, since their leaving closes it. */
	private JButton leaveButton(RaidBoard.Listing group, String unavailable)
	{
		var action = group.isLed() ? "Close group" : "Leave";
		var button = groupButton(raidLabel(action, unavailable), unavailable);
		button.addActionListener(e ->
		{
			if (!group.isLed() || JOptionPane.showConfirmDialog(this, "Close it for everyone?", action,
				JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION)
			{
				onRaidGroup.accept(RaidGroupRequest.leave(group.getId()));
			}
		});
		return button;
	}

	private void setHistory(MemberOverview overview, Set<String> collapsed)
	{
		history.removeAll();
		if (overview == null || overview.getRecentPoints().isEmpty() && overview.getLeaderboard() == null && overview.getRaids() == null)
		{
			history.add(wrapped("Your points, monthly leaderboard spot and raid partners show here once downloaded.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			return;
		}
		if (!overview.getRecentPoints().isEmpty() && open(history, "Recent points", header("Recent points"), collapsed))
		{
			overview.getRecentPoints().forEach(change -> history.add(post(change)));
		}
		if (overview.getLeaderboard() != null && open(history, "Monthly leaderboard", header("Monthly leaderboard"), collapsed))
		{
			history.add(post(overview.getLeaderboard()));
		}
		var raided = overview.getRaids();
		if (raided != null && open(history, "Raided with", header("Raided with"), collapsed))
		{
			history.add(wrapped(raided.getSummary(), ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			history.add(post(raided.getSubmit()));
			raided.getPartners().forEach(partner -> history.add(post(partner)));
		}
	}

	/**
	 * Adds a section's header, which collapses or expands the section when clicked.
	 *
	 * @param title the name the collapsed state is stored under, whatever the header reads
	 * @return whether the section is expanded, so its content should be added
	 */
	private boolean open(JPanel tab, String title, JLabel header, Set<String> collapsed)
	{
		var shown = !collapsed.contains(title);
		var row = headerRow(header);
		var arrow = new JLabel(shown ? OPEN : SHUT);
		row.add(arrow, BorderLayout.EAST);
		toggles(row, arrow, header, title, shown);
		tab.add(row);
		return shown;
	}

	/** Makes the row clickable: a click reports the title, and the arrow and text light up under the pointer. */
	private void toggles(JPanel row, JLabel arrow, JLabel text, String title, boolean shown)
	{
		var color = text.getForeground();
		row.setToolTipText(shown ? "Click to hide" : "Click to show");
		row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				onCollapse.accept(title);
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				arrow.setIcon(shown ? OPEN_HOVER : SHUT_HOVER);
				recolor(text, Color.WHITE);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				arrow.setIcon(shown ? OPEN : SHUT);
				recolor(text, color);
			}
		});
	}

	/** Changing an HTML label's colour rebuilds its view, which loses the width it wraps at, so the width is set again. */
	private static void recolor(JLabel label, Color color)
	{
		var html = (View) label.getClientProperty(BasicHTML.propertyKey);
		label.setForeground(color);
		if (html != null)
		{
			((View) label.getClientProperty(BasicHTML.propertyKey)).setSize(html.getPreferredSpan(View.X_AXIS), 0);
		}
	}

	/** Fills the staff tabs and returns how much on them needs doing. */
	private int setStaffModel(PanelModel model)
	{
		setWrapped(uploadLabel, model.getUploadLine(), CONTENT_WIDTH);
		uploadLabel.setVisible(model.getUploadLine() != null);

		now.removeAll();
		ranks.removeAll();
		roster.removeAll();
		var waiting = 0;
		var rankWork = 0;
		var rosterWork = 0;

		if (model.getLookup() != null)
		{
			addLookup(now, model.getLookup(), model.getLookupRankIcon());
		}
		if (model.getApprovals() != null && !model.getApprovals().isEmpty())
		{
			waiting = model.getApprovals().stream().mapToInt(ApiApprovalQueue::getCount).sum();
			addApprovals(model.getApprovals(), waiting);
		}
		addApplicants(model.getApplicants());
		addGuests(model.getGuests());
		addRosterAge(model.getRosterAgeDays());

		var report = model.getRoster();
		if (report == null)
		{
			ranks.add(header("Clan ranks"));
			ranks.add(wrapped(model.getRosterNote(), ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			roster.add(header("Clan roster"));
			roster.add(wrapped(model.getRosterNote(), ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
		}
		else
		{
			rankWork = report.getRankMismatches().size() + report.getBlacklistedInClan().size();
			rosterWork = report.getNameChanges().size() + report.getLeftClan().size() + report.getUnknownInClan().size();
			addRanks(report);
			addRoster(report, model.getCollapsed());
			addRecentJoins(model.getRecentJoins(), model.getCollapsed());
			if (model.getInactive() != null)
			{
				addInactive(model.getInactive(), model.getInactiveDays(), model.getCollapsed());
			}
		}

		nowTab.setText(tabTitle("Now", waiting));
		ranksTab.setText(tabTitle("Ranks", rankWork));
		rosterTab.setText(tabTitle("Roster", rosterWork));
		return waiting + rankWork + rosterWork;
	}

	/** The count is of what needs doing, or on the Raids tab of the groups showing; standing lists such as the quiet members are left out. */
	private static String tabTitle(String name, int count)
	{
		return count == 0 ? name : name + " " + (count > 99 ? "99+" : count);
	}

	private static void addLookup(JPanel tab, MemberLookup lookup, BufferedImage rankIcon)
	{
		tab.add(header("Lookup"));
		var block = block();
		block.add(rank(lookup.getName(), rankIcon));
		block.add(line(lookup.getSummary(), standingColor(lookup.getStanding(), lookup.isBlacklisted())));
		lookup.getDetails().forEach(detail -> block.add(wrapped(detail, ColorScheme.LIGHT_GRAY_COLOR, BLOCK_WIDTH)));
		tab.add(block);
	}

	private void addApprovals(List<ApiApprovalQueue> queues, int total)
	{
		now.add(header("Waiting on staff", total));
		for (var queue : queues)
		{
			var row = block();
			row.setLayout(new BorderLayout(4, 0));
			row.add(line(queue.getLabel(), Color.WHITE), BorderLayout.CENTER);
			row.add(line(String.valueOf(queue.getCount()),
				queue.getCount() > 0 ? ColorScheme.PROGRESS_INPROGRESS_COLOR : ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.EAST);

			openOnClick(row, queue.getUrl());
			now.add(row);
		}
	}

	private void addApplicants(List<Applicant> applicants)
	{
		if (applicants.isEmpty())
		{
			return;
		}
		now.add(header("Applicants", applicants.size()));
		for (var applicant : applicants)
		{
			var color = applicant.isInClan() || applicant.isInChat() ? ColorScheme.PROGRESS_INPROGRESS_COLOR : ColorScheme.LIGHT_GRAY_COLOR;
			var command = applicant.command();
			now.add(command == null
				? row(applicant.getName(), null, applicant.describe(), color)
				: row(applicant.getName(), applicant.describe(), color, command, commandTip(command)));
		}
	}

	private void addGuests(List<GuestEntry> guests)
	{
		if (guests == null)
		{
			now.add(header("Guests in clan chat"));
			now.add(wrapped("Not in the clan chat.", ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
			return;
		}
		now.add(header("Guests in clan chat", guests.size()));
		for (var guest : guests)
		{
			var name = guest.getWorld() > 0 ? guest.getName() + "  (W" + guest.getWorld() + ")" : guest.getName();
			now.add(row(name, null, guest.describe(), standingColor(guest.getStanding(), guest.isBlacklisted())));
		}
	}

	private void addRanks(RosterReport report)
	{
		var mismatches = report.getRankMismatches();
		var rankHeader = headerRow(header("Rank changes", mismatches.size()));
		if (!mismatches.isEmpty())
		{
			rankHeader.add(copyButton(report.rankChangesAsText(), "Copy the rank changes as text"), BorderLayout.EAST);
		}
		ranks.add(rankHeader);
		for (var mismatch : mismatches)
		{
			var altOf = mismatch.getAltOf() == null ? null : "Alt of " + mismatch.getAltOf();
			ranks.add(row(mismatch.getName(), altOf, mismatch.change(), ColorScheme.PROGRESS_INPROGRESS_COLOR));
		}

		if (!report.getBlacklistedInClan().isEmpty())
		{
			ranks.add(header("Blacklisted, in the clan", report.getBlacklistedInClan().size()));
			for (var blacklisted : report.getBlacklistedInClan())
			{
				var reason = blacklisted.getReason().isEmpty() ? "On the blacklist" : blacklisted.getReason();
				ranks.add(row(blacklisted.getName(), null, reason, ColorScheme.PROGRESS_ERROR_COLOR));
			}
		}
	}

	private void addRosterAge(Long days)
	{
		if (days == null)
		{
			return;
		}
		var stale = days >= ROSTER_STALE_DAYS;
		var age = days == 0 ? "less than a day old" : days == 1 ? "a day old" : days + " days old";
		roster.add(wrapped("Newest uploaded roster is " + age + (stale ? ". Over a week old, needs a new upload." : "."),
			stale ? ColorScheme.BRAND_ORANGE : ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH));
	}

	private void addRoster(RosterReport report, Set<String> collapsed)
	{
		if (report.isUnchecked())
		{
			roster.add(header("Roster check"));
			roster.add(wrapped("Couldn't load. Name changes and leavers may show as unknown or not in the clan.",
				ColorScheme.BRAND_ORANGE, CONTENT_WIDTH));
		}

		if (!report.getNameChanges().isEmpty() && open(roster, "Name changes", header("Probable name changes", report.getNameChanges().size()), collapsed))
		{
			for (var change : report.getNameChanges())
			{
				var recordedAs = "Recorded as " + change.getOldName() + (change.isAlt() ? " (alt)" : "");
				var command = change.command();
				roster.add(row(change.getNewName(), recordedAs, ColorScheme.PROGRESS_INPROGRESS_COLOR,
					command == null ? change.getNewName() : command,
					command == null ? "Copy the new name for their Discord nickname" : commandTip(command)));
			}
		}

		if (!report.getLeftClan().isEmpty() && open(roster, "Left the clan", header("Left the clan, still verified", report.getLeftClan().size()), collapsed))
		{
			report.getLeftClan().forEach(name -> roster.add(row(name, null, "Was in the in-game clan before", ColorScheme.BRAND_ORANGE)));
		}

		if (open(roster, "Unknown", header("In the clan, unknown", report.getUnknownInClan().size()), collapsed))
		{
			report.getUnknownInClan().forEach(name -> roster.add(row(name, null, "No verified member has this name", ColorScheme.BRAND_ORANGE)));
		}

		if (open(roster, "Not in the clan", header("Verified, not in the clan", report.getMissingFromClan().size()), collapsed))
		{
			report.getMissingFromClan().forEach(name -> roster.add(row(name, null, "Main account is not in the in-game clan", ColorScheme.LIGHT_GRAY_COLOR)));
		}
	}

	private void addRecentJoins(List<RecentJoin> joins, Set<String> collapsed)
	{
		if (joins.isEmpty() || !open(roster, "Recent joins", header("Joined in the last " + RecentJoin.DAYS + " days", joins.size()), collapsed))
		{
			return;
		}
		joins.forEach(join ->
			roster.add(row(join.getName(), join.getStanding().getLabel(), join.describe(), standingColor(join.getStanding(), false))));
	}

	private void addInactive(List<Inactivity.Entry> inactive, int days, Set<String> collapsed)
	{
		if (!open(roster, "Quiet", header("Quiet for " + days + "+ days", inactive.size()), collapsed))
		{
			return;
		}
		inactive.forEach(entry -> roster.add(row(entry.getName(), null, entry.describe(), ColorScheme.LIGHT_GRAY_COLOR)));
	}

	private static Color standingColor(Standing standing, boolean blacklisted)
	{
		if (blacklisted)
		{
			return ColorScheme.PROGRESS_ERROR_COLOR;
		}
		switch (standing)
		{
			case MEMBER:
			case ALT:
				return ColorScheme.PROGRESS_COMPLETE_COLOR;
			case APPLICANT:
				return ColorScheme.PROGRESS_INPROGRESS_COLOR;
			case UNKNOWN:
				return ColorScheme.BRAND_ORANGE;
			default:
				return ColorScheme.LIGHT_GRAY_COLOR;
		}
	}

	private static JLabel header(String title, int count)
	{
		return header(title + " (" + count + ")");
	}

	/** Asks for confirmation first when the action gives up a task. */
	private JButton taskButton(MemberOverview.TaskAction action, boolean busy)
	{
		var button = new JButton(busy ? "Getting a task..." : action.shownLabel());
		enableAction(button, !busy && action.isAvailable());
		button.setToolTipText("Same as /slayer. Your new task is posted in the clan Discord.");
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

	/** Asks how many to buy, showing what that costs and leaves, before anything is sent. */
	private JButton skipButton(MemberOverview.SkipOffer offer, boolean busy)
	{
		var button = new JButton(busy ? "Buying..." : offer.shownLabel());
		enableAction(button, !busy && offer.isAvailable());
		button.setToolTipText("Same as /slayer buy-skip. Your total earned clan points won't go down.");
		button.addActionListener(e ->
		{
			var quantity = new JSpinner(new SpinnerNumberModel(1, 1, offer.getMost(), 1));
			var message = new JLabel(wrappedHtml(offer.confirmation(1)));
			quantity.addChangeListener(change -> message.setText(wrappedHtml(offer.confirmation((Integer) quantity.getValue()))));
			var choice = new JPanel(new BorderLayout(6, 0));
			choice.add(new JLabel("Skips (max " + offer.getMost() + "):"), BorderLayout.WEST);
			choice.add(quantity, BorderLayout.CENTER);
			if (JOptionPane.showConfirmDialog(this, new Object[]{choice, message}, "Buy task skips",
				JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION
				&& committed(quantity))
			{
				// the price the member was shown, even if the panel has redrawn since
				onBuySkips.accept(new MemberOverview.SkipOrder((Integer) quantity.getValue(), offer.getPrice()));
			}
		});
		return button;
	}

	/**
	 * Takes a number still being typed into the spinner, which it otherwise only does when focus
	 * leaves it. False when the text is not a number it allows, and the spinner then keeps the
	 * number before it: no skips are bought then, rather than a different number from the one on
	 * screen, while a raid group starts at that earlier level.
	 */
	private static boolean committed(JSpinner spinner)
	{
		try
		{
			spinner.commitEdit();
			return true;
		}
		catch (ParseException e)
		{
			return false;
		}
	}

	/** A slayer action button, or the one that starts a raid group: clan red while it can be pressed, the plain grey while it cannot. */
	private static void enableAction(JButton button, boolean enabled)
	{
		button.setFocusable(false);
		button.setEnabled(enabled);
		if (enabled)
		{
			button.setBackground(DIM_SANGUINE_RED);
			button.setForeground(Color.WHITE);
		}
	}

	/** Lines of text wrapped to a readable width, for a dialog or a tooltip. */
	private static String wrappedHtml(String text)
	{
		return "<html><div style='width: 220px'>" + text.replace("\n", "<br>") + "</div></html>";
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
			var label = line(stat.getLabel(), ColorScheme.LIGHT_GRAY_COLOR);
			var cell = new JPanel(new DynamicGridLayout(0, 1, 0, 2));
			cell.setOpaque(false);
			cell.add(value);
			cell.add(label);
			var description = wrappedHtml(stat.getDescription());
			Stream.of(cell, value, label).forEach(part -> part.setToolTipText(description));
			row.add(cell);
		}
		return row;
	}

	/** The row above the progress bar: the current rank on the left, the points to the next on the right. */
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

	/** A header in a row with room on its right. The row takes over the header's spacing, so what is added sits beside the text. */
	private static JPanel headerRow(JLabel header)
	{
		var row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(header.getBorder());
		header.setBorder(null);
		row.add(header, BorderLayout.CENTER);
		return row;
	}

	private static JPanel tabContent()
	{
		var list = new JPanel(new DynamicGridLayout(0, 1, 0, 6));
		list.setBackground(ColorScheme.DARK_GRAY_COLOR);
		return list;
	}

	private static JPanel block()
	{
		var block = new JPanel(new DynamicGridLayout(0, 1, 0, 4));
		block.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		block.setBorder(new EmptyBorder(BLOCK_EDGE, BLOCK_PADDING, BLOCK_EDGE, BLOCK_PADDING));
		return block;
	}

	private JPanel card(MemberOverview.Card card)
	{
		return block(card.getTitle(), MemberOverview.Tone.PLAIN, card.getSprite(), card.getDetails());
	}

	/** The slayer task's card. Unlike a section, its list of drops starts shut. */
	private JPanel taskCard(MemberOverview.Card task, boolean dropsShown)
	{
		var block = block(task.getTitle(), MemberOverview.Tone.PLAIN, task.getSprite(), List.of());
		task.getDetails().forEach(detail -> block.add(detail.getSummary() == null ? line(detail) : summarised(detail, TASK_DROPS, dropsShown)));
		return block;
	}

	/**
	 * A line that reads as its summary until it is clicked, and in full after that.
	 *
	 * @param title the name its opened state is stored under
	 */
	private JPanel summarised(MemberOverview.Line line, String title, boolean shown)
	{
		var arrow = new JLabel(shown ? OPEN : SHUT);
		arrow.setVerticalAlignment(SwingConstants.TOP);
		var text = wrapped(shown ? line.getText() : line.getSummary(), color(line.getTone()), BLOCK_WIDTH - ARROW - ARROW_GAP);
		var row = new JPanel(new BorderLayout(ARROW_GAP, 0));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.add(arrow, BorderLayout.WEST);
		row.add(text, BorderLayout.CENTER);
		toggles(row, arrow, text, title, shown);
		return row;
	}

	/** A title that wraps, beside its sprite when it has one, over its details. */
	private JPanel block(String title, MemberOverview.Tone titleTone, Integer sprite, List<MemberOverview.Line> details)
	{
		var block = block();
		var heading = wrapped(title, titleTone == MemberOverview.Tone.PLAIN ? Color.WHITE : color(titleTone),
			sprite == null ? BLOCK_WIDTH : BLOCK_WIDTH - SPRITE_WIDTH - ICON_GAP);
		if (sprite != null)
		{
			heading.setIconTextGap(ICON_GAP);
			spriteManager.addSpriteTo(heading, sprite, 0);
		}
		block.add(heading);
		details.forEach(detail -> block.add(line(detail)));
		return block;
	}

	/** A line of a block, after its sprite when it has one. */
	private JLabel line(MemberOverview.Line detail)
	{
		var sprite = detail.getSprite();
		var line = new JLabel();
		line.setFont(FontManager.getRunescapeSmallFont());
		line.setForeground(color(detail.getTone()));
		if (detail.isApart())
		{
			line.setBorder(new EmptyBorder(APART_GAP, 0, 0, 0));
		}
		var width = sprite == null ? BLOCK_WIDTH : BLOCK_WIDTH - LINE_SPRITE - ICON_GAP;
		setHtml(line, "<html>" + escaped(detail.getText()) + detail.getAsides().stream()
			// with spaces that do not break, an aside moves to the next line whole
			.map(aside -> toned(aside.getText().replace(' ', '\u00a0'), color(aside.getTone())))
			.collect(Collectors.joining(toned(", ", QUIET), " ", "")) + "</html>", width);
		if (sprite == null)
		{
			return line;
		}
		line.setIconTextGap(ICON_GAP);
		line.setIcon(NO_LINE_SPRITE);
		if (sprite != MemberOverview.Line.NO_SPRITE)
		{
			lineSprite(sprite, line::setIcon);
		}
		return line;
	}

	/** Hands over a sprite at the size of a line's, once the game has it. */
	private void lineSprite(int sprite, Consumer<ImageIcon> to)
	{
		spriteManager.getSpriteAsync(sprite, 0, image -> SwingUtilities.invokeLater(() ->
			to.accept(new ImageIcon(ImageUtil.resizeImage(image, LINE_SPRITE, LINE_SPRITE, true)))));
	}

	private static Color color(MemberOverview.Tone tone)
	{
		switch (tone)
		{
			case FIRST:
				return FIRST;
			case SECOND:
				return SECOND;
			case THIRD:
				return THIRD;
			case QUIET:
				return QUIET;
			case YOU:
			case STRONG:
				return Color.WHITE;
			case GOOD:
				return ColorScheme.PROGRESS_COMPLETE_COLOR;
			case BAD:
				return ColorScheme.PROGRESS_ERROR_COLOR;
			case SOON:
			case NEW:
				return ColorScheme.BRAND_ORANGE;
			default:
				return ColorScheme.LIGHT_GRAY_COLOR;
		}
	}

	private JPanel post(MemberOverview.Post post)
	{
		var block = block(post.getTitle(), post.getTitleTone(), post.getSprite(), post.getDetails());
		openOnClick(block, post.getUrl());
		return block;
	}

	/** Makes a click on the block open {@code url}. The address comes from the API, so only an https link is opened. */
	private static void openOnClick(JPanel block, String url)
	{
		if (url == null || !url.startsWith("https://"))
		{
			return;
		}
		block.setToolTipText("Open in the browser");
		block.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		block.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				LinkBrowser.browse(url);
			}
		});
	}

	/** @param tag an optional grey line between the name and the detail */
	private static JPanel row(String name, String tag, String detail, Color detailColor)
	{
		var row = block();
		row.add(line(name, Color.WHITE));
		if (tag != null)
		{
			row.add(line(tag, ColorScheme.LIGHT_GRAY_COLOR));
		}
		row.add(wrapped(detail, detailColor, BLOCK_WIDTH));
		return row;
	}

	/** A row whose name line carries a button that copies {@code copied}. */
	private static JPanel row(String name, String detail, Color detailColor, String copied, String tooltip)
	{
		var top = new JPanel(new BorderLayout(4, 0));
		top.setOpaque(false);
		top.add(line(name, Color.WHITE), BorderLayout.CENTER);
		top.add(copyButton(copied, tooltip), BorderLayout.EAST);
		var row = block();
		row.add(top);
		row.add(wrapped(detail, detailColor, BLOCK_WIDTH));
		return row;
	}

	private static JButton copyButton(String copied, String tooltip)
	{
		var copy = new JButton("Copy");
		copy.setFocusable(false);
		copy.setFont(FontManager.getRunescapeSmallFont());
		copy.setToolTipText(tooltip);
		copy.addActionListener(e ->
		{
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(copied), null);
			copy.setText("Copied");
		});
		return copy;
	}

	/** Starts with plain text, so Swing does not read the names in the command as HTML. */
	private static String commandTip(String command)
	{
		return "Copy to paste in Discord: " + command;
	}

	/** A filled triangle: pointing down for an open section, right for a collapsed one. */
	private static ImageIcon arrow(boolean down, Color color)
	{
		var image = new BufferedImage(ARROW, ARROW, BufferedImage.TYPE_INT_ARGB);
		var graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setColor(color);
		graphics.fillPolygon(down ? new Polygon(new int[]{1, 11, 6}, new int[]{3, 3, 9}, 3)
			: new Polygon(new int[]{3, 3, 9}, new int[]{1, 11, 6}, 3));
		graphics.dispose();
		return new ImageIcon(image);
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
		setHtml(label, wrap(text), width);
	}

	private static void setHtml(JLabel label, String text, int width)
	{
		label.setText(text);
		var html = (View) label.getClientProperty(BasicHTML.propertyKey);
		if (html != null)
		{
			html.setSize(width, 0);
		}
	}

	/** Escapes the text and wraps it in HTML, which is what makes a label wrap. Its own line breaks are kept. */
	private static String wrap(String text)
	{
		return text == null ? "" : "<html>" + escaped(text) + "</html>";
	}

	/** Text in a colour of its own, within a wrapped line. */
	private static String toned(String text, Color color)
	{
		return String.format("<font color='#%06x'>%s</font>", color.getRGB() & 0xFFFFFF, escaped(text));
	}

	private static String escaped(String text)
	{
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
	}
}
