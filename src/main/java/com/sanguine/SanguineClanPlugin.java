package com.sanguine;

import com.google.inject.Provides;
import com.sanguine.api.ClanApiClient;
import com.sanguine.api.Credentials;
import com.sanguine.api.MemberData;
import com.sanguine.api.SyncFailure;
import com.sanguine.api.TaskRoll;
import java.awt.image.BufferedImage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;
import okhttp3.HttpUrl;

/**
 * Shows a clan member their standing, their slayer task and the open bounties in a side panel,
 * gets them a new task when they ask for one, and looks clan members up by in-game name. It
 * talks to one server, the clan API, and never acts in the game.
 */
@Slf4j
@PluginDescriptor(
	name = "Sanguine Clan",
	description = "Your Sanguine slayer task, the clan's bounties and member lookups",
	tags = {"clan", "slayer", "bounty", "lookup", "discord", "sanguine"}
)
public class SanguineClanPlugin extends Plugin
{
	private static final String LOOKUP = "Sanguine lookup";
	// whether a download is due is checked once a minute
	private static final int RECHECK_TICKS = 100;
	// the characters an HTTP header value may contain
	private static final Pattern SENDABLE_TOKEN = Pattern.compile("[\\x21-\\x7e]+");
	private static final DateTimeFormatter UPDATED_TIME = DateTimeFormatter.ofPattern("HH:mm");

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private SpriteManager spriteManager;

	@Inject
	private ChatIconManager chatIconManager;

	@Inject
	private InfoBoxManager infoBoxManager;

	@Inject
	private SanguineClanConfig config;

	@Inject
	private ClanApiClient apiClient;

	@Inject
	private Clock clock;

	private SanguineClanPanel panel;
	private NavigationButton navigationButton;
	private BufferedImage icon;

	// everything below is only touched on the client thread
	private MemberData memberData;
	// null until the first download
	private ClanDirectory directory;
	// the account the last download was made for
	private String syncedAccount;
	private Instant lastSync;
	private Instant lastAttempt;
	private int consecutiveFailures;
	private SyncFailure lastFailure;
	private boolean syncInFlight;
	// cancels the download in flight; null when there is none
	private Runnable stopSync;
	// incremented so that responses to earlier requests are ignored
	private int generation;

	// a slayer task request is in flight
	private boolean rollInFlight;
	// why the last task request got no task
	private String taskNotice;
	// set when a task request got no task: the data is stale, so no task is offered until
	// the next download, which starts without waiting for the interval
	private boolean taskHeld;

	private String lookupQuery;
	// bounties already announced in chat: id to boss name
	private final Map<String, String> announcedBounties = new HashMap<>();
	// assignedAt of a task seen before a new one became free
	private String awaitedTask;
	private ClanInfoBox taskInfoBox;
	private ClanInfoBox bountyInfoBox;
	private PanelModel shownModel;

	@Provides
	SanguineClanConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SanguineClanConfig.class);
	}

	@Provides
	Clock provideClock()
	{
		return Clock.systemDefaultZone();
	}

	@Override
	protected void startUp()
	{
		icon = ImageUtil.loadImageResource(getClass(), "panel_icon.png");
		panel = new SanguineClanPanel(
			() -> clientThread.invokeLater(this::refreshPressed),
			name -> clientThread.invokeLater(() -> lookUp(name)),
			action -> clientThread.invokeLater(() -> taskPressed(action)),
			spriteManager);
		navigationButton = NavigationButton.builder()
			.tooltip("Sanguine Clan")
			.icon(icon)
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navigationButton);
		clientThread.invokeLater(this::refresh);
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navigationButton);
		clientThread.invokeLater(() ->
		{
			forgetData();
			shownModel = null;
			announcedBounties.clear();
			showInfoBoxes(null);
		});
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			// the local player has no name yet at login, so this reruns until it does
			clientThread.invoke(() ->
			{
				if (client.getGameState() == GameState.LOGGED_IN && credentials() == null)
				{
					return false;
				}
				refresh();
				return true;
			});
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			publish();
		}
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		// the clan's ranks are known now
		publish();
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (client.getTickCount() % RECHECK_TICKS == 0)
		{
			refresh();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!SanguineClanConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		// downloaded data belongs to the address and token it came from, and is dropped when the connection is turned off
		var dataOutdated = "apiUrl".equals(event.getKey()) || "apiToken".equals(event.getKey())
			|| ("syncEnabled".equals(event.getKey()) && !config.syncEnabled());
		clientThread.invokeLater(() ->
		{
			if (dataOutdated)
			{
				forgetData();
			}
			refresh();
		});
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invokeLater(() ->
		{
			forgetData();
			refresh();
		});
	}

	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if ((event.getType() != MenuAction.CC_OP.getId() && event.getType() != MenuAction.CC_OP_LOW_PRIORITY.getId())
			|| directory == null || !config.lookupMenu() || !isPlayerNameMenu(event.getActionParam1(), event.getOption()))
		{
			return;
		}
		client.getMenu().createMenuEntry(-2)
			.setOption(LOOKUP)
			.setTarget(event.getTarget())
			.setType(MenuAction.RUNELITE)
			.setIdentifier(event.getIdentifier())
			.onClick(entry ->
			{
				lookUp(entry.getTarget());
				SwingUtilities.invokeLater(() -> clientToolbar.openPanel(navigationButton));
			});
	}

	/** The menus RuneLite's hiscore plugin adds its lookup to. */
	private static boolean isPlayerNameMenu(int componentId, String option)
	{
		var group = WidgetUtil.componentToInterface(componentId);
		var ignoreOrUnfriend = option.equals("Add ignore") || option.equals("Remove friend");
		var ignoreOrMessage = option.equals("Add ignore") || option.equals("Message");
		return (group == InterfaceID.FRIENDS && option.equals("Delete"))
			|| (group == InterfaceID.IGNORE && option.equals("Delete"))
			|| (group == InterfaceID.CHATCHANNEL_CURRENT && ignoreOrUnfriend)
			|| (group == InterfaceID.CHATBOX && ignoreOrMessage)
			|| (group == InterfaceID.PM_CHAT && ignoreOrMessage)
			|| ((componentId == InterfaceID.ClansSidepanel.PLAYERLIST || componentId == InterfaceID.ClansGuestSidepanel.PLAYERLIST) && ignoreOrUnfriend)
			|| (group == InterfaceID.GIM_SIDEPANEL
				&& (option.equals("Add friend") || option.equals("Remove friend") || option.equals("Remove ignore")));
	}

	/** Opens a lookup of the name; an empty name closes it. */
	private void lookUp(String name)
	{
		var cleaned = Text.toJagexName(Text.removeTags(name));
		lookupQuery = cleaned.isEmpty() ? null : cleaned;
		publish();
	}

	/** Downloads when a download is due, then redraws the panel. */
	private void refresh()
	{
		if (client.getGameState() == GameState.LOGGED_IN)
		{
			forgetOtherAccount();
			// the settings panel enforces the range; this guards a hand-edited value
			var interval = Duration.ofMinutes(Math.max(5, config.refreshMinutes()));
			if (lastFailure != SyncFailure.UNAUTHORIZED
				&& RefreshPolicy.syncDue(taskHeld ? null : lastSync, lastAttempt, consecutiveFailures, interval, clock.instant()))
			{
				startSync();
			}
			announceFreeTask();
		}
		publish();
	}

	void refreshPressed()
	{
		forgetOtherAccount();
		if (RefreshPolicy.elapsed(lastAttempt, RefreshPolicy.MIN_SPACING, clock.instant()))
		{
			startSync();
			publish();
		}
	}

	/** Null while logged out: the API needs the account name with the token. */
	private Credentials credentials()
	{
		var player = client.getGameState() == GameState.LOGGED_IN ? client.getLocalPlayer() : null;
		var name = player == null ? null : player.getName();
		return name == null ? null : new Credentials(config.apiToken().trim(), Text.toJagexName(name));
	}

	private void startSync()
	{
		var credentials = credentials();
		// not during a task request: the download could return first and show the old task
		if (syncInFlight || rollInFlight || !config.syncEnabled() || settingsProblem() != null || credentials == null)
		{
			return;
		}
		syncInFlight = true;
		syncedAccount = credentials.getAccountName();
		lastAttempt = clock.instant();
		var sent = generation;
		stopSync = apiClient.fetch(apiUrl(), credentials,
			data -> clientThread.invoke(() -> syncFinished(sent, data, null)),
			failure -> clientThread.invoke(() -> syncFinished(sent, null, failure)));
	}

	private void syncFinished(int sent, MemberData data, SyncFailure failure)
	{
		if (sent != generation)
		{
			return;
		}
		syncInFlight = false;
		stopSync = null;
		lastFailure = failure;
		if (failure == null)
		{
			consecutiveFailures = 0;
			lastSync = clock.instant();
			// a refusal stays visible through the download it triggered and is cleared by the next
			if (!taskHeld)
			{
				taskNotice = null;
			}
			taskHeld = false;
			memberData = data.keeping(memberData);
			directory = new ClanDirectory(memberData.getMembers());
			log.debug("Clan data downloaded");
			announceBounties();
			announceFreeTask();
		}
		else
		{
			consecutiveFailures++;
			if (failure == SyncFailure.UNAUTHORIZED)
			{
				dropRejectedData();
			}
		}
		publish();
	}

	/** A rejected token loses access to what it downloaded. */
	private void dropRejectedData()
	{
		memberData = null;
		directory = null;
		lastSync = null;
		lookupQuery = null;
		taskNotice = null;
	}

	/** Asks the API for a slayer task: one request per button press, never on its own. */
	void taskPressed(MemberOverview.TaskAction action)
	{
		forgetOtherAccount();
		var credentials = credentials();
		var discordId = memberData == null ? null : memberData.getMe().getDiscordId();
		if (!rollInFlight && taskOffered() && discordId != null)
		{
			rollInFlight = true;
			taskNotice = null;
			var sent = generation;
			apiClient.rollSlayerTask(apiUrl(), credentials, discordId, action.isSkip(), action.getReplacing(),
				roll -> clientThread.invoke(() -> taskRolled(sent, roll)));
		}
		publish();
	}

	private void taskRolled(int sent, TaskRoll roll)
	{
		if (sent != generation)
		{
			return;
		}
		rollInFlight = false;
		if (roll.getOutcome() == TaskRoll.Outcome.ROLLED)
		{
			// memberData is still what the request was made from: no download runs during one, and forgetData() changes the generation
			memberData = memberData.withSlayer(roll.getSlayer());
			log.debug("Slayer task received");
		}
		else if (roll.getOutcome() == TaskRoll.Outcome.UNAUTHORIZED)
		{
			lastFailure = SyncFailure.UNAUTHORIZED;
			dropRejectedData();
		}
		else
		{
			taskHeld = true;
			taskNotice = MemberOverview.taskNotice(roll, clock.instant(), clock.getZone());
		}
		refresh();
	}

	/** Whether the task button is offered: logged in, connected, and the data not known to be stale. */
	private boolean taskOffered()
	{
		return !taskHeld && !syncInFlight && config.syncEnabled() && settingsProblem() == null && credentials() != null;
	}

	/** Drops the downloaded data and any open lookup, and cancels a download in flight. The request spacing is kept. */
	private void forgetData()
	{
		generation++;
		if (stopSync != null)
		{
			stopSync.run();
			stopSync = null;
		}
		memberData = null;
		directory = null;
		syncedAccount = null;
		lastSync = null;
		consecutiveFailures = 0;
		lastFailure = null;
		syncInFlight = false;
		rollInFlight = false;
		taskNotice = null;
		taskHeld = false;
		lookupQuery = null;
		awaitedTask = null;
	}

	/** The API answers per account, so neither the data nor a rejection carries over to another account. */
	private void forgetOtherAccount()
	{
		var credentials = credentials();
		if (credentials != null && syncedAccount != null && !syncedAccount.equals(credentials.getAccountName()))
		{
			forgetData();
		}
	}

	/** Why the API settings cannot be used, or null when they can. */
	private String settingsProblem()
	{
		var url = apiUrl();
		var token = config.apiToken().trim();
		if (url == null)
		{
			return "The API address in the plugin settings is not a valid web address.";
		}
		if (!ClanApiClient.isSafeForToken(url))
		{
			return "The API address must start with https:// so the token is not sent unprotected.";
		}
		if (token.isEmpty())
		{
			return "Enter your API token in the plugin settings. Get one with /apitoken create in the clan Discord.";
		}
		if (!SENDABLE_TOKEN.matcher(token).matches())
		{
			return "The API token contains spaces or characters that cannot be sent.";
		}
		return null;
	}

	private HttpUrl apiUrl()
	{
		return HttpUrl.parse(config.apiUrl().trim());
	}

	/**
	 * Announces each open bounty once, including those already open at login, and once more when
	 * a download no longer lists it (claimed, expired or cancelled).
	 */
	private void announceBounties()
	{
		var open = new HashSet<String>();
		for (var bounty : MemberOverview.of(memberData, clock.instant(), clock.getZone()).getBounties())
		{
			open.add(bounty.getId());
			if (announcedBounties.put(bounty.getId(), bounty.getTitle()) == null && config.bountyNotice())
			{
				say("Sanguine bounty: ", bounty.getTitle(), bounty.terms());
			}
		}
		for (var known = announcedBounties.entrySet().iterator(); known.hasNext(); )
		{
			var bounty = known.next();
			if (!open.contains(bounty.getKey()))
			{
				known.remove();
				if (config.bountyNotice())
				{
					say("Sanguine bounty closed: ", bounty.getValue(), ".");
				}
			}
		}
	}

	/** Announces once that a new task is free, only for a task that was seen before it became free. */
	private void announceFreeTask()
	{
		var slayer = memberData == null ? null : memberData.getSlayer();
		var task = slayer == null ? null : slayer.getTask();
		var free = task == null ? null : MemberOverview.instant(task.getFreeNewTaskAt());
		if (free == null)
		{
			return;
		}
		if (free.isAfter(clock.instant()))
		{
			awaitedTask = task.getAssignedAt();
		}
		else if (awaitedTask != null && awaitedTask.equals(task.getAssignedAt()))
		{
			awaitedTask = null;
			if (config.freeTaskNotice())
			{
				say("Sanguine slayer: a free new task is available in place of ", task.getBoss(), ".");
			}
		}
	}

	/** A chat message only this client sees, with {@code name} highlighted. */
	private void say(String lead, String name, String rest)
	{
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(new ChatMessageBuilder()
				.append(ChatColorType.NORMAL)
				.append(lead)
				.append(ChatColorType.HIGHLIGHT)
				.append(name)
				.append(ChatColorType.NORMAL)
				.append(rest)
				.build())
			.build());
	}

	/** Adds, replaces or removes the task and bounty infoboxes to match the overview. */
	private void showInfoBoxes(MemberOverview overview)
	{
		var task = overview == null || !config.taskInfoBox() ? null : overview.getSlayerTask();
		taskInfoBox = onScreen(taskInfoBox, task, () -> ClanInfoBox.ofTask(icon, this, task));
		var bounties = overview == null || !config.bountyInfoBox() || overview.getBounties().isEmpty() ? null : overview.getBounties();
		bountyInfoBox = onScreen(bountyInfoBox, bounties, () -> ClanInfoBox.ofBounties(icon, this, bounties));
	}

	/**
	 * Replaces {@code box} unless it already shows {@code wanted}.
	 *
	 * @param wanted the data to show; null for no box
	 * @return the box now on screen; null for none
	 */
	private ClanInfoBox onScreen(ClanInfoBox box, Object wanted, Supplier<ClanInfoBox> make)
	{
		if (Objects.equals(box == null ? null : box.getShown(), wanted))
		{
			return box;
		}
		if (box != null)
		{
			infoBoxManager.removeInfoBox(box);
		}
		if (wanted == null)
		{
			return null;
		}
		var made = make.get();
		if (made.getSprite() != null)
		{
			spriteManager.getSpriteAsync(made.getSprite(), 0, made);
		}
		infoBoxManager.addInfoBox(made);
		return made;
	}

	private void publish()
	{
		var model = buildModel();
		if (!model.equals(shownModel))
		{
			shownModel = model;
			SwingUtilities.invokeLater(() -> panel.setModel(model));
		}
		showInfoBoxes(model.getOverview());
	}

	PanelModel buildModel()
	{
		var lookedUp = lookupQuery == null ? null : clanTitle(lookupQuery);
		var model = PanelModel.builder()
			.notice(notice())
			.lookup(lookupQuery == null ? null : MemberLookup.profile(lookupQuery, directory, lookedUp == null ? null : lookedUp.getName()))
			.lookupRankIcon(rankIcon(lookedUp));
		if (memberData != null)
		{
			var overview = MemberOverview.of(memberData, clock.instant(), clock.getZone());
			model.dataLine("Updated " + UPDATED_TIME.format(lastSync.atZone(clock.getZone())))
				.accountName(syncedAccount)
				.rankIcon(rankIcon(clanTitle(syncedAccount)))
				.pointsRankIcon(overview.getProgress() == null ? null : rankIcon(clanTitleNamed(overview.getProgress().getRank())))
				.nextRankIcon(overview.getProgress() == null ? null : rankIcon(clanTitleNamed(overview.getProgress().getNext())))
				// the button stays during a request, to show that one is in flight
				.overview(rollInFlight || taskOffered() ? overview : overview.withTaskAction(null))
				.taskBusy(rollInFlight)
				.taskNotice(taskNotice);
		}
		return model.build();
	}

	/** The account's rank in the in-game clan; null while logged out and for a name the clan does not list. */
	private ClanTitle clanTitle(String name)
	{
		var clan = client.getGameState() == GameState.LOGGED_IN && name != null ? client.getClanSettings() : null;
		if (clan == null)
		{
			return null;
		}
		var wanted = Names.normalize(name);
		return clan.getMembers().stream()
			.filter(member -> Names.normalize(member.getName()).equals(wanted))
			.findFirst()
			.map(member -> clan.titleForRank(member.getRank()))
			.orElse(null);
	}

	/** The clan's rank of that name; null while logged out and when the clan has none. */
	private ClanTitle clanTitleNamed(String name)
	{
		var clan = client.getGameState() == GameState.LOGGED_IN ? client.getClanSettings() : null;
		if (clan == null)
		{
			return null;
		}
		return IntStream.rangeClosed(0, ClanRank.OWNER.getRank())
			.mapToObj(rank -> clan.titleForRank(new ClanRank(rank)))
			.filter(title -> title != null && title.getName().equalsIgnoreCase(name))
			.findFirst()
			.orElse(null);
	}

	/** The icon the clan chat shows beside an account of that rank. */
	private BufferedImage rankIcon(ClanTitle title)
	{
		return title == null ? null : chatIconManager.getRankImage(title);
	}

	private String notice()
	{
		if (!config.syncEnabled())
		{
			return "The connection to the clan API is turned off. Turn it on in the plugin settings.";
		}
		var problem = settingsProblem();
		if (problem != null)
		{
			return problem;
		}
		if (memberData == null && credentials() == null)
		{
			return "Log in to the game to download from the clan API.";
		}
		if (syncInFlight)
		{
			return "Downloading clan data...";
		}
		if (lastFailure == null)
		{
			return null;
		}
		switch (lastFailure)
		{
			case UNAUTHORIZED:
				return "The clan API rejected the token. Check it in the plugin settings. A token only works on your own"
					+ " main or a registered alt, and stops working when your main leaves the in-game clan.";
			case NETWORK:
				return "Could not reach the clan API. It will be tried again later.";
			default:
				return "The clan API returned an error. It will be tried again later.";
		}
	}
}
