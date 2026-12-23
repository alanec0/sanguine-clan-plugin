package com.sanguine;

import com.google.inject.Provides;
import com.sanguine.api.ApiAnnouncement;
import com.sanguine.api.ApiRaids;
import com.sanguine.api.ClanApiClient;
import com.sanguine.api.Credentials;
import com.sanguine.api.MemberData;
import com.sanguine.api.RaidReport;
import com.sanguine.api.RaidSubmission;
import com.sanguine.api.RosterMember;
import com.sanguine.api.RosterUpload;
import com.sanguine.api.SkipPurchase;
import com.sanguine.api.SyncFailure;
import com.sanguine.api.TaskRoll;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanID;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.ClanMemberJoined;
import net.runelite.api.events.ClanMemberLeft;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.PlayerSpawned;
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
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;
import okhttp3.HttpUrl;

/**
 * A side panel with a clan member's standing, slayer task, bounties, raid partners and events, and for staff a
 * comparison of the in-game clan with the clan's data. It talks only to the clan API and
 * never acts in the game.
 */
@Slf4j
@PluginDescriptor(
	name = "Sanguine Clan",
	description = "Your Sanguine slayer task, the clan's bounties, your raid partners and member lookups, with rank and guest checks for staff",
	tags = {"clan", "slayer", "bounty", "raid", "rank", "guest", "lookup", "discord", "sanguine"}
)
public class SanguineClanPlugin extends Plugin
{
	/** The one clan this plugin is for, as it is named in game. The API takes no other clan's roster. */
	private static final String CLAN_NAME = "Sanguine PvM";
	private static final String LOOKUP = "Sanguine lookup";
	private static final String NO_TITLE = "No title";
	// an event that began longer ago is no news to someone logging in
	private static final Duration NEW_EVENT = Duration.ofDays(1);
	// rank edits made in game raise no event, so everything is rechecked once a minute
	private static final int RECHECK_TICKS = 100;
	// a raid's time is printed at most this many ticks before its completion line
	private static final int RAID_TIME_TICKS = 10;
	// ends the chat line for a raid the plugin did not get recorded
	private static final String SUBMIT_BY_HAND = ". If no teammate's plugin sent it, use /submitraid in Discord.";
	// the characters an HTTP header value may contain
	private static final Pattern SENDABLE_TOKEN = Pattern.compile("[\\x21-\\x7e]+");
	/** e.g. "9:55 AM EST". */
	private static final DateTimeFormatter UPDATED_TIME = DateTimeFormatter.ofPattern("h:mm a z", Locale.ENGLISH);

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

	@Inject
	private DrawManager drawManager;

	@Inject
	private ScheduledExecutorService executor;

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
	// set when an upload is refused: the token's access has changed since the download
	private boolean syncWanted;

	private boolean rollInFlight;
	private boolean purchaseInFlight;
	// why the last task request got no task
	private String taskNotice;
	// set when a task request got no task: the data is stale, so no task is offered until
	// the next download, which does not wait for the interval
	private boolean taskHeld;
	// set when skips were bought: the download that follows shows the rest of what changed, and the notice stays through it
	private boolean purchaseShown;

	// set by compareRoster(); the roster is null when it cannot be compared, and rosterNote says why
	private List<RosterMember> roster;
	private String rosterNote;
	private RosterReport rosterReport;
	private List<RecentJoin> recentJoins;
	private List<Inactivity.Entry> inactive;

	private List<RosterMember> uploadedRoster;
	private Instant lastUploadAttempt;
	private Instant lastUploaded;
	private boolean uploadFailed;
	private boolean uploadInFlight;

	// whether the Submit clan raids hint has been shown this session
	private boolean raidSettingHinted;
	// the last raid times and team size printed, and when
	private String raidChallengeTime;
	private String raidOverallTime;
	private Integer raidTeamSize;
	private int raidTimeTick;
	// everyone seen in the Chambers of Xeric since its raid began, for a party the game is not listing at the end
	private final Set<String> chambersSeen = new HashSet<>();

	private String lookupQuery;
	private final Set<String> announcedGuests = new HashSet<>();
	// bounties already announced in chat: id to boss name
	private final Map<String, String> announcedBounties = new HashMap<>();
	// events already announced in chat: title and start
	private final Set<String> announcedEvents = new HashSet<>();
	// the last seen count of each staff queue, by label
	private final Map<String, Integer> announcedApprovals = new HashMap<>();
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
			order -> clientThread.invokeLater(() -> buySkipsPressed(order)),
			title -> clientThread.invokeLater(() -> toggleSection(title)),
			() -> clientThread.invokeLater(this::panelClosed),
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
			announcedGuests.clear();
			announcedBounties.clear();
			announcedEvents.clear();
			announcedApprovals.clear();
			raidSettingHinted = false;
			forgetRaidTimes();
			chambersSeen.clear();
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
			announcedGuests.clear();
			forgetRaidTimes();
			// the next login uploads the roster again, changed or not, so the API knows it is current
			uploadedRoster = null;
			compareRoster();
			publish();
		}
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
		// downloaded data belongs to the address and token it came from
		var dataOutdated = "apiUrl".equals(event.getKey()) || "apiToken".equals(event.getKey());
		clientThread.invokeLater(() ->
		{
			if (dataOutdated)
			{
				forgetApi();
			}
			// other players are remembered only with the setting on
			if (!config.submitRaids())
			{
				chambersSeen.clear();
			}
			refresh();
		});
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		clientThread.invokeLater(() ->
		{
			forgetApi();
			refresh();
		});
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		if (event.getClanId() == ClanID.CLAN && !event.isGuest())
		{
			announcedGuests.clear();
			// the clan's member list arrives with its chat, some time after login
			compareRoster();
		}
		// the game has now said which rank the account holds
		publish();
	}

	@Subscribe
	public void onClanMemberJoined(ClanMemberJoined event)
	{
		if (event.getClanChannel() == client.getClanChannel())
		{
			announceGuest(event.getClanMember());
			// the channel's member list may not hold the change yet
			clientThread.invokeLater(this::publish);
		}
	}

	@Subscribe
	public void onClanMemberLeft(ClanMemberLeft event)
	{
		if (event.getClanChannel() == client.getClanChannel())
		{
			clientThread.invokeLater(this::publish);
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		// Chambers says its time as a friends chat notification
		if (event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM
			|| event.getType() == ChatMessageType.FRIENDSCHATNOTIFICATION)
		{
			var message = Text.removeTags(event.getMessage());
			if (Raid.chambersBegunIn(message))
			{
				chambersSeen.clear();
				if (config.submitRaids() && Raid.inChambers(client))
				{
					chambersSeen.addAll(Raid.playersInView(client));
					log.debug("Chambers of Xeric began. In view: {}", chambersSeen);
				}
				else
				{
					log.debug("Chambers of Xeric began. Nobody was read: Submit clan raids is off, or the account is not inside");
				}
			}
			var challengeTime = Raid.challengeTimeIn(message);
			var overallTime = Raid.overallTimeIn(message);
			if (challengeTime.isPresent() || overallTime.isPresent())
			{
				forgetStaleRaidTimes();
				raidChallengeTime = challengeTime.orElse(raidChallengeTime);
				raidOverallTime = overallTime.orElse(raidOverallTime);
				raidTeamSize = Raid.teamSizeIn(message).orElse(raidTeamSize);
				raidTimeTick = client.getTickCount();
			}
			Raid.completedIn(message).ifPresent(this::raidCompleted);
		}
	}

	/** With the setting on, remembers who is in the Chambers of Xeric: its party list is good only while the Raiding Party tab shows. */
	@Subscribe
	public void onPlayerSpawned(PlayerSpawned event)
	{
		var name = event.getPlayer().getName();
		if (name != null && config.submitRaids() && Raid.inChambers(client) && chambersSeen.add(Text.toJagexName(name)))
		{
			log.debug("Seen in the Chambers of Xeric: {}", name);
		}
	}

	/** Reports a finished raid if the party is two or more and all in the in-game clan. Otherwise nothing is sent. */
	private void raidCompleted(Raid.Completion completed)
	{
		forgetStaleRaidTimes();
		var challengeTime = raidChallengeTime;
		var overallTime = raidOverallTime;
		var teamSize = raidTeamSize;
		forgetRaidTimes();
		var seenEarlier = List.copyOf(chambersSeen);
		chambersSeen.clear();
		var credentials = credentials();
		var clan = client.getClanSettings();
		if (credentials == null || clan == null || inAnotherClan()
			|| settingsProblem() != null || lastFailure == SyncFailure.UNAUTHORIZED)
		{
			log.debug("{} not reported. Logged in: {}. Clan loaded: {}. In another clan: {}. Settings problem: {}. Last sync failure: {}",
				completed.getName(), credentials != null, clan != null, inAnotherClan(), settingsProblem(), lastFailure);
			return;
		}
		var clanNames = clan.getMembers().stream()
			.map(member -> Names.normalize(member.getName()))
			.collect(Collectors.toUnmodifiableSet());
		var listed = completed.getRaid().party(client);
		// the players around the account are read only with the setting on
		var party = listed.isEmpty() && completed.getRaid() == Raid.CHAMBERS_OF_XERIC && config.submitRaids()
			? chambersPartySeen(teamSize, seenEarlier, clanNames)
			: listed;
		var raiders = party.stream().map(Names::normalize).collect(Collectors.toUnmodifiableSet());
		// a party without the account itself is one left over from an earlier raid
		if (raiders.size() < 2 || !raiders.contains(Names.normalize(credentials.getAccountName())) || !clanNames.containsAll(raiders))
		{
			log.debug("{} not reported: its party {} is not two or more clan members with the account among them. Submit clan raids on: {}",
				completed.getName(), party, config.submitRaids());
			return;
		}
		if (!config.submitRaids())
		{
			log.debug("{} not reported: Submit clan raids is off", completed.getName());
			if (!raidSettingHinted)
			{
				raidSettingHinted = true;
				say("Sanguine: turn on ", "Submit clan raids", " in the plugin settings to earn clan points for raids like this.");
			}
			return;
		}
		var sent = generation;
		var url = apiUrl();
		var screenshot = screenshot();
		apiClient.reportRaid(url, credentials, new RaidReport(completed.getName(), party, challengeTime, overallTime, completed.getRaid().level(client)),
			submission -> clientThread.invoke(() -> raidReported(sent, submission,
				personalBestId -> screenshot.thenAccept(jpeg -> apiClient.sendPbScreenshot(url, credentials, personalBestId, jpeg)))));
	}

	/**
	 * The party of a finished Chambers of Xeric the game is not listing, which it does only while the Raiding
	 * Party tab is showing: the players seen in the raid, if they number the team size the game printed.
	 * Otherwise empty, and chat says the raid was not sent if everyone seen is in the clan.
	 *
	 * @param teamSize null when the game printed none, or printed a range
	 */
	private List<String> chambersPartySeen(Integer teamSize, List<String> seenEarlier, Set<String> clanNames)
	{
		var present = Raid.playersInView(client);
		// a teammate who is dead or far off at the end was seen earlier
		var seen = Stream.concat(present.stream(), seenEarlier.stream()).distinct().collect(Collectors.toUnmodifiableList());
		var party = Stream.of(seen, present)
			.filter(names -> teamSize != null && names.size() == teamSize)
			.findFirst()
			.orElse(List.of());
		log.debug("Chambers of Xeric party not listed. Team size: {}. In view: {}. Seen in the raid: {}", teamSize, present, seen);
		if (party.isEmpty() && seen.size() > 1 && seen.stream().map(Names::normalize).allMatch(clanNames::contains))
		{
			say("Sanguine: ", "raid not sent", SUBMIT_BY_HAND);
		}
		return party;
	}

	/** The next frame as a JPEG, without the split private messages. It is sent only for a personal best. */
	private CompletableFuture<byte[]> screenshot()
	{
		var jpeg = new CompletableFuture<byte[]>();
		var privateMessages = client.getWidget(InterfaceID.PmChat.CONTAINER);
		var hidden = privateMessages != null && !privateMessages.isHidden();
		if (hidden)
		{
			privateMessages.setHidden(true);
		}
		drawManager.requestNextFrameListener(frame ->
		{
			if (hidden)
			{
				clientThread.invokeLater(() ->
				{
					var shown = client.getWidget(InterfaceID.PmChat.CONTAINER);
					if (shown != null)
					{
						shown.setHidden(false);
					}
				});
			}
			executor.execute(() ->
			{
				try
				{
					jpeg.complete(Screenshot.jpeg(frame));
				}
				catch (IOException | RuntimeException e)
				{
					log.debug("Screenshot could not be made", e);
					jpeg.completeExceptionally(e);
				}
			});
		});
		return jpeg;
	}

	/** Drops times left over from an earlier raid. */
	private void forgetStaleRaidTimes()
	{
		if (client.getTickCount() - raidTimeTick > RAID_TIME_TICKS)
		{
			forgetRaidTimes();
		}
	}

	private void forgetRaidTimes()
	{
		raidChallengeTime = null;
		raidOverallTime = null;
		raidTeamSize = null;
	}

	private void raidReported(int sent, RaidSubmission submission, Consumer<String> sendScreenshot)
	{
		if (sent != generation)
		{
			return;
		}
		switch (submission.getOutcome())
		{
			case RECORDED:
				say("Sanguine: ", submission.getDetail(), " recorded for clan points.");
				if (submission.getPersonalBestId() != null)
				{
					sendScreenshot.accept(submission.getPersonalBestId());
				}
				break;
			case REFUSED:
				say("Sanguine: ", "raid not recorded", ". " + submission.getDetail() + ".");
				break;
			case UNAUTHORIZED:
				// the token's access has changed, so the next download decides what it may do
				syncWanted = true;
				// fall through
			default:
				say("Sanguine: ", "raid may not have been recorded", SUBMIT_BY_HAND);
		}
	}

	/** Who the member raided with; null before a download has said. */
	private ApiRaids raids()
	{
		return memberData == null ? null : memberData.getRaids();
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
				SwingUtilities.invokeLater(() ->
				{
					panel.showLookup();
					clientToolbar.openPanel(navigationButton);
				});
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

	/** Downloads and uploads whatever is due, then redraws the panel. */
	private void refresh()
	{
		var loggedIn = client.getGameState() == GameState.LOGGED_IN;
		if (loggedIn)
		{
			forgetOtherAccount();
		}
		compareRoster();
		if (loggedIn)
		{
			// the settings panel enforces the range; this guards a hand-edited value
			var interval = Duration.ofMinutes(Math.max(5, config.refreshMinutes()));
			if (lastFailure != SyncFailure.UNAUTHORIZED
				&& RefreshPolicy.syncDue(syncWanted || taskHeld ? null : lastSync, lastAttempt, consecutiveFailures, interval, clock.instant()))
			{
				startSync();
			}
			uploadRosterIfChanged();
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
		// not during a task request or a purchase: the download could return first and show the old standing
		if (syncInFlight || rollInFlight || purchaseInFlight || settingsProblem() != null || credentials == null)
		{
			return;
		}
		syncInFlight = true;
		syncWanted = false;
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
			if (!taskHeld && !purchaseShown)
			{
				taskNotice = null;
			}
			taskHeld = false;
			purchaseShown = false;
			memberData = data.keeping(memberData);
			directory = new ClanDirectory(memberData.getRecords());
			log.debug("Clan data downloaded, {} the staff data", isStaff() ? "with" : "without");
			compareRoster();
			announceBounties();
			announceEvents();
			announceAnnouncements();
			announceApprovals();
			announceFreeTask();
			// only now is it known whether the token may upload
			uploadRosterIfChanged();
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

	/** A rejected token loses access to what it downloaded, the staff records included. */
	private void dropRejectedData()
	{
		memberData = null;
		directory = null;
		lastSync = null;
		lookupQuery = null;
		taskNotice = null;
		compareRoster();
	}

	/** Asks the API for a slayer task: one request per button press, never on its own. */
	void taskPressed(MemberOverview.TaskAction action)
	{
		var discordId = slayerRequestFor(action.isAvailable());
		if (discordId != null)
		{
			rollInFlight = true;
			var sent = generation;
			apiClient.rollSlayerTask(apiUrl(), credentials(), discordId, action.isSkip(), action.getReplacing(),
				roll -> clientThread.invoke(() -> taskRolled(sent, roll)));
		}
		publish();
	}

	private void taskRolled(int sent, TaskRoll roll)
	{
		slayerAnswered(sent, roll.getOutcome() == TaskRoll.Outcome.UNAUTHORIZED, () ->
		{
			if (roll.getOutcome() == TaskRoll.Outcome.ROLLED)
			{
				// memberData is unchanged since the request: no download runs during one, and forgetData() changes the generation
				memberData = memberData.withSlayer(roll.getSlayer());
				log.debug("Slayer task received");
			}
			else
			{
				taskHeld = true;
				taskNotice = MemberOverview.taskNotice(roll, clock.instant(), clock.getZone());
			}
		});
	}

	/** Asks the API to buy skips: one request per confirmed purchase, never on its own. */
	void buySkipsPressed(MemberOverview.SkipOrder order)
	{
		var discordId = slayerRequestFor(true);
		if (discordId != null)
		{
			purchaseInFlight = true;
			var sent = generation;
			apiClient.buySlayerSkips(apiUrl(), credentials(), discordId, order.getQuantity(), order.getPrice(),
				purchase -> clientThread.invoke(() -> skipsBought(sent, purchase)));
		}
		publish();
	}

	private void skipsBought(int sent, SkipPurchase purchase)
	{
		slayerAnswered(sent, purchase.getOutcome() == SkipPurchase.Outcome.UNAUTHORIZED, () ->
		{
			if (purchase.getOutcome() == SkipPurchase.Outcome.BOUGHT)
			{
				// memberData is unchanged since the request: no download runs during one, and forgetData() changes the generation
				memberData = memberData.withSlayer(purchase.getSlayer());
				purchaseShown = true;
				syncWanted = true;
				log.debug("Slayer skips bought");
			}
			else
			{
				// what was downloaded offered a purchase the API would not make: download again before offering another
				taskHeld = true;
			}
			taskNotice = MemberOverview.purchaseNotice(purchase);
		});
	}

	/**
	 * Readies a slayer request, task or purchase, if {@code wanted} and one can be sent now: none in
	 * flight, and the login and data usable. Returns the member's Discord id to send it for, with the
	 * last notice cleared; null when none can be sent.
	 */
	private String slayerRequestFor(boolean wanted)
	{
		forgetOtherAccount();
		var discordId = memberData == null ? null : memberData.getMe().getDiscordId();
		if (!wanted || rollInFlight || purchaseInFlight || !taskOffered() || discordId == null)
		{
			return null;
		}
		taskNotice = null;
		return discordId;
	}

	/** Takes the answer to a slayer request, unless it is for data since forgotten: a rejected token drops the data, any other answer goes to {@code onAnswer}. */
	private void slayerAnswered(int sent, boolean unauthorized, Runnable onAnswer)
	{
		if (sent != generation)
		{
			return;
		}
		// only one slayer request is in flight at a time, and this was it
		rollInFlight = false;
		purchaseInFlight = false;
		if (unauthorized)
		{
			lastFailure = SyncFailure.UNAUTHORIZED;
			dropRejectedData();
		}
		else
		{
			onAnswer.run();
		}
		refresh();
	}

	/** Why neither slayer button can send a request right now; null when they can. */
	private String slayerBlocked()
	{
		if (taskOffered())
		{
			return null;
		}
		if (credentials() == null)
		{
			return "log in first";
		}
		return settingsProblem() != null ? "see above" : "updating...";
	}

	/**
	 * A slayer button as the panel shows it: disabled, with the reason, while it cannot send its
	 * request. Left as it is while its own request is in flight, which the panel shows instead.
	 *
	 * @param otherBusy the reason while the other slayer button's request is in flight; null while it is not
	 */
	private <T extends MemberOverview.SlayerButton<T>> T asShown(T button, boolean ownInFlight, String otherBusy)
	{
		if (button == null || ownInFlight || !button.isAvailable())
		{
			return button;
		}
		var blocked = otherBusy != null ? otherBusy : slayerBlocked();
		return blocked == null ? button : button.withUnavailable(blocked);
	}

	/** Whether the task button is offered: logged in, with a usable token, and the data not known to be stale. */
	private boolean taskOffered()
	{
		return !taskHeld && !syncInFlight && settingsProblem() == null && credentials() != null;
	}

	private boolean isStaff()
	{
		return memberData != null && memberData.getMe().isStaff();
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
		syncWanted = false;
		rollInFlight = false;
		purchaseInFlight = false;
		taskNotice = null;
		taskHeld = false;
		purchaseShown = false;
		uploadInFlight = false;
		lookupQuery = null;
		awaitedTask = null;
		compareRoster();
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

	/** For a new API address or token: what the previous one was sent no longer counts either. */
	private void forgetApi()
	{
		forgetData();
		uploadedRoster = null;
		lastUploaded = null;
		uploadFailed = false;
	}

	/** Why the API settings cannot be used, or null when they can. */
	private String settingsProblem()
	{
		var url = apiUrl();
		var token = config.apiToken().trim();
		if (url == null)
		{
			return "API address in settings isn't a valid URL.";
		}
		if (!ClanApiClient.isSafeForToken(url))
		{
			return "API address must start with https://.";
		}
		if (token.isEmpty())
		{
			return "Enter your API token in settings. Get one with /apitoken create in the clan Discord.";
		}
		if (!SENDABLE_TOKEN.matcher(token).matches())
		{
			return "API token has spaces or invalid characters.";
		}
		return null;
	}

	private HttpUrl apiUrl()
	{
		return HttpUrl.parse(config.apiUrl().trim());
	}

	private void uploadRosterIfChanged()
	{
		var credentials = credentials();
		if (!isStaff() || credentials == null || !config.uploadRoster()
			|| uploadInFlight || lastFailure == SyncFailure.UNAUTHORIZED || settingsProblem() != null
			|| !RefreshPolicy.elapsed(lastUploadAttempt, RefreshPolicy.UPLOAD_SPACING, clock.instant()))
		{
			return;
		}
		// as compareRoster() read it a moment ago
		var current = roster;
		if (current == null || current.isEmpty() || current.equals(uploadedRoster))
		{
			return;
		}

		uploadInFlight = true;
		lastUploadAttempt = clock.instant();
		var sent = generation;
		var upload = new RosterUpload(Text.toJagexName(client.getClanSettings().getName()), current);
		apiClient.uploadRoster(apiUrl(), credentials, upload,
			() -> clientThread.invoke(() -> uploadFinished(sent, current, null)),
			failure -> clientThread.invoke(() -> uploadFinished(sent, current, failure)));
	}

	private void uploadFinished(int sent, List<RosterMember> roster, SyncFailure failure)
	{
		if (sent != generation)
		{
			return;
		}
		uploadInFlight = false;
		uploadFailed = failure != null;
		if (failure == null)
		{
			uploadedRoster = roster;
			lastUploaded = clock.instant();
			log.debug("Clan roster uploaded: {} members", roster.size());
		}
		else if (failure == SyncFailure.UNAUTHORIZED || failure == SyncFailure.FORBIDDEN)
		{
			// the token's access has changed, so the next download decides what it may do
			syncWanted = true;
		}
		publish();
	}

	private void announceGuest(ClanChannelMember member)
	{
		var setting = config.guestNotice();
		if (setting == SanguineClanConfig.GuestNotice.OFF || !isStaff() || !ClanRank.GUEST.equals(member.getRank()) || inAnotherClan())
		{
			return;
		}
		var guest = GuestEntry.of(Text.toJagexName(member.getName()), member.getWorld(), directory);
		if (setting == SanguineClanConfig.GuestNotice.UNKNOWN_ONLY && !guest.isConcerning())
		{
			return;
		}
		// a guest hopping worlds leaves and joins again, so each is announced once
		if (!announcedGuests.add(Names.normalize(guest.getName())))
		{
			return;
		}

		say("Guest ", guest.getName(), " joined the clan chat: " + guest.describe());
	}

	/**
	 * Announces each open bounty once, including those already open at login, and once more when
	 * a download no longer lists it (claimed, expired or cancelled).
	 */
	private void announceBounties()
	{
		var open = MemberOverview.of(memberData, clock.instant(), clock.getZone()).getBounties();
		var openIds = open.stream().map(MemberOverview.Card::getId).collect(Collectors.toUnmodifiableSet());
		var opened = open.stream()
			.filter(bounty -> !announcedBounties.containsKey(bounty.getId()))
			.collect(Collectors.toUnmodifiableList());
		var closed = announcedBounties.entrySet().stream()
			.filter(known -> !openIds.contains(known.getKey()))
			.map(Map.Entry::getValue)
			.collect(Collectors.toUnmodifiableList());

		announcedBounties.keySet().retainAll(openIds);
		opened.forEach(bounty -> announcedBounties.put(bounty.getId(), bounty.getTitle()));
		if (config.bountyNotice())
		{
			opened.forEach(bounty -> say("Sanguine bounty: ", bounty.getTitle(), bounty.terms()));
			closed.forEach(boss -> say("Sanguine bounty closed: ", boss, "."));
		}
	}

	/** Announces once each event and vote that began within the last day, so one that began while logged out is not missed. */
	private void announceEvents()
	{
		if (memberData.getEvents() == null)
		{
			return;
		}
		for (var event : memberData.getEvents())
		{
			var started = MemberOverview.instant(event.getStartsAt());
			if (started != null && started.isAfter(clock.instant().minus(NEW_EVENT))
				&& announcedEvents.add(event.getTitle() + event.getStartsAt()) && config.eventNotice())
			{
				var ends = MemberOverview.instant(event.getEndsAt());
				say("Sanguine event: ", event.getTitle(), ends == null ? "." : ", ends " + MemberOverview.format(ends, clock.instant(), clock.getZone()) + ".");
			}
		}
	}

	/**
	 * Tells chat, in two lines at most, about announcements posted since the newest one noticed,
	 * across sessions. The first download only sets the mark, so there is no backlog.
	 */
	private void announceAnnouncements()
	{
		var noticed = MemberOverview.instant(config.announcementsNoticed());
		// the API lists them newest first
		var fresh = memberData.getAnnouncements() == null || noticed == null ? List.<ApiAnnouncement>of() : memberData.getAnnouncements().stream()
			.filter(announcement ->
			{
				var posted = MemberOverview.instant(announcement.getPostedAt());
				return posted != null && posted.isAfter(noticed);
			})
			.collect(Collectors.toUnmodifiableList());
		newestAnnouncement()
			.filter(newest -> noticed == null || newest.isAfter(noticed))
			.ifPresent(newest -> config.announcementsNoticed(newest.toString()));
		if (!config.announcementNotice())
		{
			return;
		}
		fresh.stream().limit(fresh.size() > 2 ? 1 : 2).forEach(announcement -> say("Sanguine announcement: ", MemberOverview.headline(announcement), ""));
		if (fresh.size() > 2)
		{
			say("", (fresh.size() - 1) + " more", " Sanguine announcements in the side panel.");
		}
	}

	/** Announces a staff queue that has grown since it was last seen; on the first look, any that is not empty. */
	private void announceApprovals()
	{
		var queues = isStaff() ? directory.getApprovals() : null;
		if (queues == null)
		{
			return;
		}
		for (var queue : queues)
		{
			var before = announcedApprovals.put(queue.getLabel(), queue.getCount());
			if (queue.getCount() > (before == null ? 0 : before) && config.approvalNotice())
			{
				say(queue.getCount() + " waiting on staff: ", queue.getLabel(), ".");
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
				say("Sanguine slayer: free new task available to replace ", task.getBoss(), ".");
			}
		}
	}

	/**
	 * A chat message only this client sees, with {@code name} highlighted.
	 * Tags are removed because parts come from the API, some typed in Discord.
	 */
	private void say(String lead, String name, String rest)
	{
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(new ChatMessageBuilder()
				.append(ChatColorType.NORMAL)
				.append(Text.removeTags(lead))
				.append(ChatColorType.HIGHLIGHT)
				.append(Text.removeTags(name))
				.append(ChatColorType.NORMAL)
				.append(Text.removeTags(rest))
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
	 * Replaces {@code box} unless it already stands for the same thing, in which case it only takes
	 * the newer tooltip.
	 *
	 * @param wanted the data to show; null for no box
	 * @return the box now on screen; null for none
	 */
	private ClanInfoBox onScreen(ClanInfoBox box, Object wanted, Supplier<ClanInfoBox> make)
	{
		var made = wanted == null ? null : make.get();
		if (box != null && made != null && box.getKey().equals(made.getKey()))
		{
			box.setTooltip(made.getTooltip());
			return box;
		}
		if (box != null)
		{
			infoBoxManager.removeInfoBox(box);
		}
		if (made == null)
		{
			return null;
		}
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

	void toggleSection(String title)
	{
		var collapsed = collapsedSections();
		if (!collapsed.remove(title))
		{
			collapsed.add(title);
		}
		config.collapsedSections(String.join("\n", collapsed));
		publish();
	}

	/** Marks the announcements shown as seen, so they stop being New. */
	void panelClosed()
	{
		var seen = announcementsSeen();
		newestAnnouncement()
			.filter(newest -> seen == null || newest.isAfter(seen))
			.ifPresent(newest ->
			{
				config.announcementsSeen(newest.toString());
				publish();
			});
	}

	private Optional<Instant> newestAnnouncement()
	{
		return memberData == null || memberData.getAnnouncements() == null ? Optional.empty() : memberData.getAnnouncements().stream()
			.map(announcement -> MemberOverview.instant(announcement.getPostedAt()))
			.filter(Objects::nonNull)
			.max(Comparator.naturalOrder());
	}

	/** Null until the panel has been closed once, so a first look marks nothing new. */
	private Instant announcementsSeen()
	{
		return MemberOverview.instant(config.announcementsSeen());
	}

	private Set<String> collapsedSections()
	{
		return Arrays.stream(config.collapsedSections().split("\n"))
			.filter(title -> !title.isEmpty())
			.collect(Collectors.toCollection(TreeSet::new));
	}

	PanelModel buildModel()
	{
		var lookedUp = lookupQuery == null ? null : clanTitle(lookupQuery);
		var model = PanelModel.builder()
			.notice(notice())
			.collapsed(collapsedSections())
			.lookupRankIcon(rankIcon(lookedUp));
		if (memberData != null)
		{
			var overview = MemberOverview.of(memberData, clock.instant(), clock.getZone(), announcementsSeen());
			model.dataLine("Updated " + time(lastSync))
				.accountName(syncedAccount)
				.rankIcon(rankIcon(clanTitle(syncedAccount)))
				.pointsRankIcon(overview.getProgress() == null ? null : rankIcon(clanTitleNamed(overview.getProgress().getRank())))
				.nextRankIcon(overview.getProgress() == null ? null : rankIcon(clanTitleNamed(overview.getProgress().getNext())))
				// the button stays during a request, to show that one is in flight
				.overview(overview
					.withTaskAction(asShown(overview.getTaskAction(), rollInFlight, purchaseInFlight ? "buying skips..." : null))
					.withSkipOffer(asShown(overview.getSkipOffer(), purchaseInFlight, rollInFlight ? "getting a task..." : null)))
				.taskBusy(rollInFlight)
				.purchaseBusy(purchaseInFlight)
				.taskNotice(taskNotice);
		}
		if (!isStaff())
		{
			return model.lookup(lookupQuery == null ? null : MemberLookup.profile(lookupQuery, directory, lookedUp == null ? null : lookedUp.getName(), raids())).build();
		}

		var today = LocalDate.now(clock);
		var guests = guests();
		model.staff(true)
			.uploadLine(uploadLine())
			.lookup(lookupQuery == null ? null : MemberLookup.find(lookupQuery, directory, roster, raids(), today))
			.approvals(directory.getApprovals())
			.applicants(Applicant.find(directory, roster, guests))
			.guests(guests)
			.rosterAgeDays(rosterAgeDays());
		if (rosterReport == null)
		{
			model.rosterNote(rosterNote);
		}
		else
		{
			model.roster(rosterReport)
				.recentJoins(recentJoins)
				.inactive(inactive)
				.inactiveDays(config.inactiveDays());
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

	/**
	 * Reads the in-game member list and compares it with the clan's data. Runs with refresh(), after
	 * a download and when the clan loads, not each time someone joins or leaves the clan chat.
	 */
	private void compareRoster()
	{
		roster = isStaff() ? readRoster() : null;
		rosterNote = isStaff() && roster == null ? rosterProblem() : null;
		rosterReport = null;
		recentJoins = null;
		inactive = null;
		if (roster != null)
		{
			var today = LocalDate.now(clock);
			var inactiveDays = config.inactiveDays();
			rosterReport = RosterReport.compare(roster, directory);
			recentJoins = RecentJoin.find(roster, directory, today);
			inactive = inactiveDays > 0 ? Inactivity.find(roster, directory, inactiveDays, today) : null;
		}
	}

	private String notice()
	{
		var problem = settingsProblem();
		if (problem != null)
		{
			return problem;
		}
		if (memberData == null && credentials() == null)
		{
			return "Log in to load clan data.";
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
				return "Token rejected. It only works on your main or a registered alt, while your main is in the clan.";
			case NETWORK:
				return "Couldn't reach the clan API. Retrying later.";
			default:
				return "Clan API error. Retrying later.";
		}
	}

	private String uploadLine()
	{
		if (!config.uploadRoster() || lastFailure == SyncFailure.UNAUTHORIZED)
		{
			return null;
		}
		if (uploadFailed)
		{
			return "Roster upload failed. Retrying later.";
		}
		return lastUploaded == null ? null : "Roster uploaded " + time(lastUploaded);
	}

	private String time(Instant instant)
	{
		return updatedTime(instant, clock.getZone());
	}

	static String updatedTime(Instant instant, ZoneId zone)
	{
		return UPDATED_TIME.format(instant.atZone(zone));
	}

	/** Whole days since the API was last sent a roster, this client's own uploads counted; null when it has none. */
	private Long rosterAgeDays()
	{
		var received = MemberOverview.instant(directory.getRosterReceivedAt());
		var newest = lastUploaded != null && (received == null || lastUploaded.isAfter(received)) ? lastUploaded : received;
		return newest == null ? null : ChronoUnit.DAYS.between(newest, clock.instant());
	}

	/** The guests in the clan chat, the concerning ones first; null when not in this clan's chat. */
	private List<GuestEntry> guests()
	{
		var clanChat = client.getGameState() == GameState.LOGGED_IN ? client.getClanChannel() : null;
		if (clanChat == null || inAnotherClan())
		{
			return null;
		}
		return clanChat.getMembers().stream()
			.filter(member -> ClanRank.GUEST.equals(member.getRank()))
			.map(member -> GuestEntry.of(Text.toJagexName(member.getName()), member.getWorld(), directory))
			.sorted(Comparator.comparing((GuestEntry guest) -> !guest.isConcerning())
				.thenComparing(GuestEntry::getName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());
	}

	/** Why the in-game member list cannot be compared, or null when it can. */
	private String rosterProblem()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return "Log in to compare ranks.";
		}
		var clan = client.getClanSettings();
		if (clan == null)
		{
			return "Not in a clan, or the clan hasn't loaded yet.";
		}
		if (inAnotherClan())
		{
			return "This account is in " + Text.toJagexName(clan.getName()) + ", not " + CLAN_NAME + ". Ranks not compared.";
		}
		return null;
	}

	/** Whether the account is in a clan that is not {@link #CLAN_NAME}. */
	private boolean inAnotherClan()
	{
		var clan = client.getClanSettings();
		return clan != null && !Names.normalize(CLAN_NAME).equals(Names.normalize(clan.getName()));
	}

	/** The member list of the account's clan, or null when {@link #rosterProblem()} says why not. */
	private List<RosterMember> readRoster()
	{
		if (rosterProblem() != null)
		{
			return null;
		}
		var clan = client.getClanSettings();
		return clan.getMembers().stream()
			// a member whose name the game has not resolved
			.filter(member -> !member.getName().startsWith("[#"))
			.map(member ->
			{
				var title = clan.titleForRank(member.getRank());
				var joined = member.getJoinDate();
				return new RosterMember(
					Text.toJagexName(member.getName()),
					title == null ? NO_TITLE : title.getName(),
					joined == null ? null : joined.toString());
			})
			.collect(Collectors.toUnmodifiableList());
	}
}
