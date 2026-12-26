package com.sanguine;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import static com.sanguine.Fixtures.NOW;
import com.sanguine.api.ApiAnnouncement;
import com.sanguine.api.ApiEvent;
import com.sanguine.api.ApiKnownName;
import com.sanguine.api.ApiRaidGroups;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiTask;
import com.sanguine.api.ClanApiClient;
import com.sanguine.api.ClanData;
import com.sanguine.api.Credentials;
import com.sanguine.api.MemberData;
import com.sanguine.api.RaidGroupChange;
import com.sanguine.api.RaidGroupRequest;
import com.sanguine.api.RaidReport;
import com.sanguine.api.RaidSubmission;
import com.sanguine.api.RosterMember;
import com.sanguine.api.RosterUpload;
import com.sanguine.api.SyncFailure;
import com.sanguine.api.SkipPurchase;
import com.sanguine.api.TaskRoll;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.Player;
import net.runelite.api.MenuEntry;
import net.runelite.api.WorldView;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.ClanMemberJoined;
import net.runelite.api.events.ClanMemberLeft;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.PlayerSpawned;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.ui.overlay.infobox.InfoBox;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;
import okhttp3.HttpUrl;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Drives the plugin against stand-ins for the game client and the clan API, with the test
 * thread playing the client thread. It cannot show that the game raises events the way the
 * plugin expects; only a run in the real client can.
 */
public class PluginBehaviourTest
{
	private static final ClanData RECORDS = new ClanData(
		Collections.singletonList(Fixtures.member("Main One", "Sage", "Alt One")),
		Arrays.asList(
			Fixtures.known("Main One", ApiKnownName.KIND_MEMBER),
			Fixtures.known("Alt One", ApiKnownName.KIND_ALT, "Main One", null),
			Fixtures.known("Bad Egg", ApiKnownName.KIND_BLACKLISTED, null, "scammed")),
		Collections.singletonList(Fixtures.queue("Applications", 1, "https://discord.com/channels/1/2")),
		null);
	private static final MemberData DATA = Fixtures.staffDownload(RECORDS);

	private final Client client = mock(Client.class);
	private final ClientThread clientThread = mock(ClientThread.class);
	private final ClientToolbar clientToolbar = mock(ClientToolbar.class);
	private final ChatMessageManager chatMessageManager = mock(ChatMessageManager.class);
	private final SpriteManager spriteManager = mock(SpriteManager.class);
	private final ChatIconManager chatIconManager = mock(ChatIconManager.class);
	private final InfoBoxManager infoBoxManager = mock(InfoBoxManager.class);
	private final SanguineClanConfig config = mock(SanguineClanConfig.class);
	private final ClanApiClient apiClient = mock(ClanApiClient.class);
	private final Clock clock = mock(Clock.class);
	private final DrawManager drawManager = mock(DrawManager.class);
	private final ScheduledExecutorService executor = mock(ScheduledExecutorService.class);

	private Instant now = NOW;
	private int downloads;
	private int downloadsStopped;
	private Consumer<MemberData> onDownloaded;
	private Consumer<SyncFailure> onDownloadFailed;
	private int taskRequests;
	private Consumer<TaskRoll> onTaskAnswered;
	private int purchaseRequests;
	private Consumer<SkipPurchase> onPurchaseAnswered;
	private final List<RosterUpload> uploads = new ArrayList<>();
	private Runnable onUploaded;
	private Consumer<SyncFailure> onUploadFailed;
	private final List<RaidReport> raidReports = new ArrayList<>();
	private Consumer<RaidSubmission> onRaidAnswered;
	private Consumer<Image> onNextFrame;
	private int groupChecks;
	private Consumer<ApiRaidGroups> onGroupsChecked;
	private Consumer<SyncFailure> onGroupsCheckFailed;
	private final List<RaidGroupRequest> groupChanges = new ArrayList<>();
	private Consumer<RaidGroupChange> onGroupChanged;

	private final Player account = mock(Player.class);

	private SanguineClanPlugin plugin;

	@Before
	public void setUp()
	{
		doAnswer(call ->
		{
			call.<Runnable>getArgument(0).run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));
		doAnswer(call ->
		{
			call.<Runnable>getArgument(0).run();
			return null;
		}).when(clientThread).invokeLater(any(Runnable.class));
		doAnswer(call -> call.<BooleanSupplier>getArgument(0).getAsBoolean()).when(clientThread).invoke(any(BooleanSupplier.class));
		when(account.getName()).thenReturn("Main One");
		when(client.getLocalPlayer()).thenReturn(account);

		doAnswer(call ->
		{
			downloads++;
			onDownloaded = call.getArgument(2);
			onDownloadFailed = call.getArgument(3);
			return (Runnable) () -> downloadsStopped++;
		}).when(apiClient).fetch(any(), any(), any(), any());
		doAnswer(call ->
		{
			taskRequests++;
			onTaskAnswered = call.getArgument(5);
			return null;
		}).when(apiClient).rollSlayerTask(any(), any(), any(), anyBoolean(), any(), any());
		doAnswer(call ->
		{
			purchaseRequests++;
			onPurchaseAnswered = call.getArgument(5);
			return null;
		}).when(apiClient).buySlayerSkips(any(), any(), any(), anyInt(), anyInt(), any());
		doAnswer(call ->
		{
			uploads.add(call.getArgument(2));
			onUploaded = call.getArgument(3);
			onUploadFailed = call.getArgument(4);
			return null;
		}).when(apiClient).uploadRoster(any(), any(), any(), any(), any());
		doAnswer(call ->
		{
			raidReports.add(call.getArgument(2));
			onRaidAnswered = call.getArgument(3);
			return null;
		}).when(apiClient).reportRaid(any(), any(), any(), any());
		doAnswer(call ->
		{
			onNextFrame = call.getArgument(0);
			return null;
		}).when(drawManager).requestNextFrameListener(any());
		doAnswer(call ->
		{
			groupChecks++;
			onGroupsChecked = call.getArgument(2);
			onGroupsCheckFailed = call.getArgument(3);
			return null;
		}).when(apiClient).fetchRaidGroups(any(), any(), any(), any());
		doAnswer(call ->
		{
			groupChanges.add(call.getArgument(3));
			onGroupChanged = call.getArgument(4);
			return null;
		}).when(apiClient).changeRaidGroup(any(), any(), any(), any(), any());
		doAnswer(call ->
		{
			call.<Runnable>getArgument(0).run();
			return null;
		}).when(executor).execute(any());

		when(clock.instant()).thenAnswer(call -> now);
		when(clock.getZone()).thenReturn(ZoneOffset.UTC);

		when(config.apiUrl()).thenReturn("https://clan.example");
		when(config.apiToken()).thenReturn("secret-token");
		when(config.refreshMinutes()).thenReturn(30);
		when(config.inactiveDays()).thenReturn(60);
		when(config.guestNotice()).thenReturn(SanguineClanConfig.GuestNotice.UNKNOWN_ONLY);
		when(config.collapsedSections()).thenReturn("");

		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);

		plugin = Guice.createInjector(new AbstractModule()
		{
			@Override
			protected void configure()
			{
				bind(Client.class).toInstance(client);
				bind(ClientThread.class).toInstance(clientThread);
				bind(ClientToolbar.class).toInstance(clientToolbar);
				bind(ChatMessageManager.class).toInstance(chatMessageManager);
				bind(SpriteManager.class).toInstance(spriteManager);
				bind(ChatIconManager.class).toInstance(chatIconManager);
				bind(InfoBoxManager.class).toInstance(infoBoxManager);
				bind(SanguineClanConfig.class).toInstance(config);
				bind(ClanApiClient.class).toInstance(apiClient);
				bind(Clock.class).toInstance(clock);
				bind(DrawManager.class).toInstance(drawManager);
				bind(ScheduledExecutorService.class).toInstance(executor);
			}
		}).getInstance(SanguineClanPlugin.class);
		plugin.startUp();
	}

	private void setGameState(GameState state)
	{
		when(client.getGameState()).thenReturn(state);
		var event = new GameStateChanged();
		event.setGameState(state);
		plugin.onGameStateChanged(event);
	}

	private void logIn()
	{
		setGameState(GameState.LOGGED_IN);
	}

	/** Lets time pass, then the once-a-minute recheck. */
	private void after(Duration duration)
	{
		now = now.plus(duration);
		plugin.onGameTick(new GameTick());
	}

	private void logInWithData()
	{
		logIn();
		onDownloaded.accept(DATA);
	}

	private void changeSetting(String key)
	{
		var event = new ConfigChanged();
		event.setGroup(SanguineClanConfig.GROUP);
		event.setKey(key);
		plugin.onConfigChanged(event);
	}

	/** Puts the account in a clan whose only member is Main One, ranked Natural. */
	private ClanSettings inClan(String clanName)
	{
		var member = mock(ClanMember.class);
		when(member.getName()).thenReturn("Main One");
		when(member.getRank()).thenReturn(new ClanRank(10));
		when(member.getJoinDate()).thenReturn(LocalDate.parse("2021-06-19"));
		var settings = mock(ClanSettings.class);
		when(settings.getName()).thenReturn(clanName);
		when(settings.getMembers()).thenReturn(Collections.singletonList(member));
		when(settings.titleForRank(any())).thenReturn(new ClanTitle(10, "Natural"));
		when(client.getClanSettings()).thenReturn(settings);
		return settings;
	}

	private void uploadingRosterOf(String clanName)
	{
		when(config.uploadRoster()).thenReturn(true);
		inClan(clanName);
	}

	private static ClanChannelMember inChat(String name, ClanRank rank)
	{
		var member = mock(ClanChannelMember.class);
		when(member.getName()).thenReturn(name);
		when(member.getRank()).thenReturn(rank);
		when(member.getWorld()).thenReturn(330);
		return member;
	}

	private ClanChannel clanChat(ClanChannelMember... members)
	{
		var channel = mock(ClanChannel.class);
		when(channel.getMembers()).thenReturn(Arrays.asList(members));
		when(client.getClanChannel()).thenReturn(channel);
		return channel;
	}

	private String onlyChatMessage()
	{
		var message = ArgumentCaptor.forClass(QueuedMessage.class);
		verify(chatMessageManager).queue(message.capture());
		return message.getValue().getRuneLiteFormattedMessage();
	}

	private static MenuEntry menuEntry(MenuAction type, int componentId, String option)
	{
		var entry = mock(MenuEntry.class);
		when(entry.getType()).thenReturn(type);
		when(entry.getParam1()).thenReturn(componentId);
		when(entry.getOption()).thenReturn(option);
		when(entry.getTarget()).thenReturn("<col=ffffff>Alt_One</col>");
		return entry;
	}

	@Test
	public void nothingIsDownloadedWhileLoggedOut()
	{
		after(Duration.ofHours(1));

		assertEquals(0, downloads);
	}

	@Test
	public void theUpdatedTimeSaysAmOrPmAndTheTimezone()
	{
		assertEquals("9:05 AM EST", SanguineClanPlugin.updatedTime(Instant.parse("2026-12-07T14:05:00Z"), ZoneId.of("America/New_York")));
		assertEquals("10:30 PM GMT", SanguineClanPlugin.updatedTime(Instant.parse("2026-12-07T22:30:00Z"), ZoneId.of("Europe/London")));
	}

	@Test
	public void loggingInDownloadsOnceWithTheConfiguredAddressAndToken()
	{
		logInWithData();
		// loading screens and rechecks seconds later
		logIn();
		after(Duration.ofSeconds(30));

		assertEquals(1, downloads);
		verify(apiClient).fetch(eq(HttpUrl.parse("https://clan.example")), eq(new Credentials("secret-token", "Main One")), any(), any());
		var model = plugin.buildModel();
		assertTrue(model.getDataLine(), model.getDataLine().startsWith("Updated "));
		assertEquals(RECORDS.getApprovals(), model.getApprovals());
		assertNull(model.getNotice());
	}

	@Test
	public void theNextDownloadWaitsForTheRefreshInterval()
	{
		logInWithData();

		after(Duration.ofMinutes(29));
		assertEquals(1, downloads);

		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
	}

	@Test
	public void clearingTheTokenEndsTheDownloadInFlightAndForgetsWhatWasDownloaded()
	{
		logInWithData();
		after(Duration.ofMinutes(30));
		assertEquals(2, downloads);
		var inFlight = onDownloaded;

		when(config.apiToken()).thenReturn("");
		changeSetting("apiToken");

		assertEquals(1, downloadsStopped);
		assertNull(plugin.buildModel().getOverview());
		// an answer that was already on its way is not shown either
		inFlight.accept(DATA);
		assertNull(plugin.buildModel().getOverview());
	}

	@Test
	public void withoutATokenNothingIsRequestedAndThePanelAsksForOne()
	{
		when(config.apiToken()).thenReturn("");

		logIn();
		plugin.refreshPressed();

		assertEquals(0, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("Enter your API token"));
	}

	@Test
	public void anAddressThatWouldSendTheTokenUnprotectedIsNeverUsed()
	{
		when(config.apiUrl()).thenReturn("http://clan.example");

		logIn();

		assertEquals(0, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("https://"));
	}

	@Test
	public void aFailedDownloadIsRetriedAfterAMinuteNotStraightAway()
	{
		logIn();
		onDownloadFailed.accept(SyncFailure.NETWORK);

		after(Duration.ofSeconds(59));
		assertEquals(1, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("Couldn't reach"));

		after(Duration.ofSeconds(1));
		assertEquals(2, downloads);
	}

	@Test
	public void aRejectedTokenStopsAutomaticDownloadsUntilTheTokenChanges()
	{
		logIn();
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);

		after(Duration.ofHours(5));
		assertEquals(1, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("Token rejected"));

		changeSetting("apiToken");
		assertEquals(2, downloads);
	}

	@Test
	public void aRejectedTokenAlsoDropsWhatWasDownloadedWithIt()
	{
		logInWithData();
		assertTrue(plugin.buildModel().isStaff());

		after(Duration.ofMinutes(30));
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);

		var model = plugin.buildModel();
		assertFalse(model.isStaff());
		assertNull(model.getDataLine());
		assertNull(model.getOverview());
		assertTrue(model.getNotice().contains("Token rejected"));
	}

	@Test
	public void droppingTheDataClosesAnOpenLookup()
	{
		logInWithData();
		var entry = menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore");
		click(offerLookup(entry), entry);
		assertNotNull(plugin.buildModel().getLookup());

		after(Duration.ofMinutes(30));
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);
		assertNull(plugin.buildModel().getLookup());

		now = now.plus(Duration.ofMinutes(1));
		changeSetting("apiToken");
		onDownloaded.accept(DATA);
		click(offerLookup(entry), entry);
		assertNotNull(plugin.buildModel().getLookup());

		changeSetting("apiToken");
		assertNull(plugin.buildModel().getLookup());
	}

	@Test
	public void anyOtherFailedDownloadKeepsWhatWasDownloadedBefore()
	{
		logInWithData();

		after(Duration.ofMinutes(30));
		onDownloadFailed.accept(SyncFailure.FORBIDDEN);

		assertTrue(plugin.buildModel().isStaff());
		assertTrue(plugin.buildModel().getNotice().contains("Clan API error"));
		// and it is asked for again, as a rejected token is not
		after(Duration.ofMinutes(1));
		assertEquals(3, downloads);
	}

	@Test
	public void loggingInToAnotherAccountDropsTheDataAndDownloadsForThatOne()
	{
		logInWithData();

		setGameState(GameState.LOGIN_SCREEN);
		when(account.getName()).thenReturn("Other Guy");
		now = now.plus(Duration.ofMinutes(2));
		logIn();

		// well inside the refresh interval, which is for the account the data belongs to
		assertEquals(2, downloads);
		verify(apiClient).fetch(any(), eq(new Credentials("secret-token", "Other Guy")), any(), any());
		assertFalse(plugin.buildModel().isStaff());
		assertNull(plugin.buildModel().getDataLine());
	}

	@Test
	public void loggingBackInToTheSameAccountKeepsTheData()
	{
		logInWithData();

		setGameState(GameState.LOGIN_SCREEN);
		now = now.plus(Duration.ofMinutes(2));
		logIn();

		assertEquals(1, downloads);
		assertTrue(plugin.buildModel().isStaff());
	}

	@Test
	public void aTokenRejectedOnOneAccountIsTriedAgainOnAnother()
	{
		when(account.getName()).thenReturn("Not Registered");
		logIn();
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);

		setGameState(GameState.LOGIN_SCREEN);
		when(account.getName()).thenReturn("Main One");
		now = now.plus(Duration.ofMinutes(2));
		logIn();

		assertEquals(2, downloads);
		assertFalse(String.valueOf(plugin.buildModel().getNotice()).contains("Token rejected"));
	}

	@Test
	public void aResponseForTheAccountLoggedOutOfIsIgnored()
	{
		logIn();
		var earlier = onDownloaded;

		setGameState(GameState.LOGIN_SCREEN);
		when(account.getName()).thenReturn("Other Guy");
		logIn();
		earlier.accept(DATA);

		assertNull(plugin.buildModel().getDataLine());
	}

	@Test
	public void staffAreToldHowOldTheNewestRosterTheApiHoldsIs()
	{
		var check = Fixtures.with(Fixtures.rosterCheck(Collections.emptyList()),
			"rosterReceivedAt", Fixtures.NOW.minus(Duration.ofHours(73)).toString());
		logIn();
		onDownloaded.accept(Fixtures.staffDownload(new ClanData(RECORDS.getMembers(), RECORDS.getNames(), RECORDS.getApprovals(), check)));

		assertEquals(Long.valueOf(3), plugin.buildModel().getRosterAgeDays());
	}

	@Test
	public void anExtraThatCouldNotBeAskedForStaysAsItWasDownloadedBefore()
	{
		inClan("Sanguine PvM");
		var checked = new ClanData(RECORDS.getMembers(), RECORDS.getNames(), RECORDS.getApprovals(),
			Fixtures.rosterCheck(Collections.emptyList(), "Gone Away"));
		logIn();
		onDownloaded.accept(new MemberData(DATA.getMe(), new ArrayList<>(), Fixtures.slayer(Fixtures.task("Vorkath")), false, null, checked,
			Arrays.asList(Fixtures.event("December Bingo", null, null, null)),
			Arrays.asList(Fixtures.announcement("A Mod", "2026-12-07T09:30:00.000Z", "Raid night")),
			Arrays.asList(Fixtures.pointChange("2026-12-07T09:00:00.000Z", 10, "points", "Drop: Onyx", null)), null, null));

		after(Duration.ofMinutes(30));
		var missed = new ClanData(
			Arrays.asList(Fixtures.member("Main One", "Sage", "Alt One"), Fixtures.member("Gone Away", "Natural")),
			RECORDS.getNames(), null, true, null, true);
		onDownloaded.accept(new MemberData(DATA.getMe(), new ArrayList<>(), null, true, null, missed, null, null, null, null, null));

		var model = plugin.buildModel();
		assertEquals("Vorkath", model.getOverview().getSlayerTask().getTitle());
		assertEquals("December Bingo", model.getOverview().getEvents().get(0).getTitle());
		assertEquals(Collections.singletonList("Drop: Onyx"), model.getOverview().getRecentPoints().get(0).texts());
		assertEquals("Raid night", model.getOverview().getAnnouncements().get(0).getTitle());
		assertEquals(RECORDS.getApprovals(), model.getApprovals());
		// what did arrive is the new download's: the member the earlier roster check is about
		assertEquals(Collections.singletonList("Gone Away"), model.getRoster().getLeftClan());
		assertFalse(model.getRoster().isUnchecked());
	}

	@Test
	public void anExtraThatHasNeverBeenLoadedIsSaidToBeMissingNotAbsent()
	{
		inClan("Sanguine PvM");
		logIn();
		onDownloaded.accept(new MemberData(DATA.getMe(), new ArrayList<>(), null, true, null,
			new ClanData(RECORDS.getMembers(), RECORDS.getNames(), null, true, null, true), null, null, null, null, null));

		var model = plugin.buildModel();
		assertTrue(model.getOverview().getSlayerNotes().get(0).contains("Couldn't load"));
		assertTrue(model.getRoster().isUnchecked());

		// and once the API says there is none, that is what is shown
		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		assertEquals(Collections.singletonList("No slayer event is running."), plugin.buildModel().getOverview().getSlayerNotes());
		assertFalse(plugin.buildModel().getRoster().isUnchecked());
	}

	@Test
	public void theFirstDownloadWaitsUntilTheGameHasNamedTheAccount()
	{
		when(client.getLocalPlayer()).thenReturn(null);
		logIn();
		assertEquals(0, downloads);

		// the client thread runs this again for as long as it answers false
		var login = ArgumentCaptor.forClass(BooleanSupplier.class);
		verify(clientThread).invoke(login.capture());
		assertFalse(login.getValue().getAsBoolean());

		when(client.getLocalPlayer()).thenReturn(account);
		assertTrue(login.getValue().getAsBoolean());
		assertEquals(1, downloads);
	}

	@Test
	public void theRefreshButtonWorksOnceAMinuteAndOnlyWhileLoggedIn()
	{
		// the API wants to know which account the token is used from
		plugin.refreshPressed();
		assertEquals(0, downloads);
		assertEquals("Log in to load clan data.", plugin.buildModel().getNotice());

		logIn();
		plugin.refreshPressed();
		assertEquals(1, downloads);
		assertEquals("Downloading clan data...", plugin.buildModel().getNotice());

		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);
		plugin.refreshPressed();
		// pressing too soon changes nothing, least of all the reason nothing is being downloaded
		assertEquals(1, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("Token rejected"));

		now = now.plus(Duration.ofMinutes(1));
		plugin.refreshPressed();
		assertEquals(2, downloads);
	}

	@Test
	public void changingTheTokenDropsTheDataButNotTheSpacingBetweenRequests()
	{
		logInWithData();

		changeSetting("apiToken");
		assertNull(plugin.buildModel().getDataLine());
		assertEquals(1, downloads);

		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
	}

	@Test
	public void aResponseToARequestMadeWithEarlierSettingsIsIgnored()
	{
		logIn();
		var earlier = onDownloaded;

		changeSetting("apiUrl");
		earlier.accept(DATA);

		assertNull(plugin.buildModel().getDataLine());
	}

	@Test
	public void otherSettingsKeepTheData()
	{
		logInWithData();

		changeSetting("inactiveDays");

		assertEquals(1, downloads);
		assertTrue(plugin.buildModel().getDataLine() != null);
	}

	@Test
	public void theInGameRanksAreComparedOnceBothListsAreThere()
	{
		inClan("Sanguine PvM");
		logIn();
		assertNull(plugin.buildModel().getRoster());

		onDownloaded.accept(DATA);

		var roster = plugin.buildModel().getRoster();
		assertEquals(Collections.singletonList(new RosterReport.RankMismatch("Main One", "Natural", "Sage", null)), roster.getRankMismatches());
		assertTrue(plugin.buildModel().getInactive().isEmpty());
	}

	@Test
	public void aRankWithoutATitleIsStillCompared()
	{
		when(inClan("Sanguine PvM").titleForRank(any())).thenReturn(null);

		logInWithData();

		assertEquals("No title -> Sage", plugin.buildModel().getRoster().getRankMismatches().get(0).change());
	}

	@Test
	public void aMemberWithoutAResolvedNameIsLeftOut()
	{
		var settings = inClan("Sanguine PvM");
		var unresolved = mock(ClanMember.class);
		when(unresolved.getName()).thenReturn("[#ABC123]");
		var named = settings.getMembers().get(0);
		when(settings.getMembers()).thenReturn(Arrays.asList(named, unresolved));

		logInWithData();

		assertTrue(plugin.buildModel().getRoster().getUnknownInClan().isEmpty());
	}

	@Test
	public void anotherClanIsNotCompared()
	{
		inClan("Some Other Clan");

		logInWithData();

		var model = plugin.buildModel();
		assertNull(model.getRoster());
		assertTrue(model.getRosterNote(), model.getRosterNote().contains("Some Other Clan"));
	}

	@Test
	public void theRosterIsNotUploadedUnlessTurnedOnAndOnlyFromTheClanItself()
	{
		inClan("Sanguine PvM");
		logInWithData();
		assertTrue(uploads.isEmpty());

		when(config.uploadRoster()).thenReturn(true);
		inClan("Some Other Clan");
		after(Duration.ofMinutes(1));
		assertTrue(uploads.isEmpty());
	}

	@Test
	public void theRosterIsUploadedOnceAndNotAgainWhileItIsUnchanged()
	{
		uploadingRosterOf("Sanguine PvM");

		logInWithData();
		onUploaded.run();
		logIn();
		after(Duration.ofHours(1));

		assertEquals(Collections.singletonList(new RosterUpload("Sanguine PvM",
			Collections.singletonList(new RosterMember("Main One", "Natural", "2021-06-19")))), uploads);
		assertTrue(plugin.buildModel().getUploadLine().startsWith("Roster uploaded "));
	}

	@Test
	public void aChangedRosterIsUploadedOnceTenMinutesHavePassed()
	{
		uploadingRosterOf("Sanguine PvM");
		logInWithData();
		onUploaded.run();

		// a rank is changed in game
		when(client.getClanSettings().titleForRank(any())).thenReturn(new ClanTitle(20, "Sage"));
		after(Duration.ofMinutes(9));
		assertEquals(1, uploads.size());

		after(Duration.ofMinutes(1));
		assertEquals(2, uploads.size());
		assertEquals("Sage", uploads.get(1).getMembers().get(0).getRank());
	}

	@Test
	public void aFailedUploadIsTriedAgainAfterTenMinutes()
	{
		uploadingRosterOf("Sanguine PvM");
		logInWithData();
		onUploadFailed.accept(SyncFailure.SERVER_ERROR);
		assertTrue(plugin.buildModel().getUploadLine().contains("failed"));

		after(Duration.ofMinutes(9));
		assertEquals(1, uploads.size());

		after(Duration.ofMinutes(1));
		assertEquals(2, uploads.size());
	}

	@Test
	public void aRefusedUploadDownloadsAgainRatherThanStoppingTheDownloads()
	{
		uploadingRosterOf("Sanguine PvM");
		logInWithData();

		// the mod role went after the download that said the token was staff's
		onUploadFailed.accept(SyncFailure.FORBIDDEN);
		assertNull(plugin.buildModel().getNotice());

		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
		onDownloaded.accept(Fixtures.memberDownload(null));

		assertFalse(plugin.buildModel().isStaff());
		assertNull(plugin.buildModel().getNotice());
		after(Duration.ofHours(1));
		assertEquals(1, uploads.size());
	}

	@Test
	public void theRosterIsUploadedAgainAfterLoggingBackIn()
	{
		uploadingRosterOf("Sanguine PvM");
		logInWithData();
		onUploaded.run();

		setGameState(GameState.LOGIN_SCREEN);
		now = now.plus(Duration.ofMinutes(10));
		logIn();

		assertEquals(2, uploads.size());
	}

	@Test
	public void turningThePluginOffAndOnKeepsWhatWasUploaded()
	{
		uploadingRosterOf("Sanguine PvM");
		logInWithData();
		onUploaded.run();

		plugin.shutDown();
		plugin.startUp();
		after(Duration.ofHours(1));
		onDownloaded.accept(DATA);

		assertEquals(1, uploads.size());
		assertTrue(plugin.buildModel().getUploadLine().startsWith("Roster uploaded "));
	}

	private void finishRaidWith(List<String> party, String... clanMembers)
	{
		finishRaidIn("Sanguine PvM", party, clanMembers);
	}

	/** Finishes a Theatre of Blood in a party of those names, on an account in a clan of {@code clanMembers}. */
	private void finishRaidIn(String clanName, List<String> party, String... clanMembers)
	{
		clanOf(clanName, clanMembers);
		for (var place = 0; place < 5; place++)
		{
			when(client.getVarcStrValue(VarClientID.TOB_CLIENT_NAME0 + place)).thenReturn(place < party.size() ? party.get(place) : "");
		}
		plugin.onChatMessage(raidCompletedMessage(ChatMessageType.GAMEMESSAGE));
	}

	/** Puts the account in a clan of that name with those members. */
	private void clanOf(String clanName, String... clanMembers)
	{
		var members = Arrays.stream(clanMembers).map(name ->
		{
			var member = mock(ClanMember.class);
			when(member.getName()).thenReturn(name);
			return member;
		}).collect(Collectors.toList());
		when(inClan(clanName).getMembers()).thenReturn(members);
	}

	/** The game's line for a finished raid, as it arrives: the count is coloured. */
	private static ChatMessage raidCompletedMessage(ChatMessageType type)
	{
		var message = gameMessage("Your completed Theatre of Blood: Hard Mode count is: <col=ff0000>5</col>.");
		message.setType(type);
		return message;
	}

	private static ChatMessage gameMessage(String text)
	{
		var message = new ChatMessage();
		message.setType(ChatMessageType.GAMEMESSAGE);
		message.setMessage(text);
		return message;
	}

	@Test
	public void aRaidFinishedWithOnlyClanMembersIsReportedWithItsParty()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		finishRaidWith(List.of("Main\u00a0One", "Team Mate"), "Main One", "Team_Mate", "Someone Else");

		assertEquals(List.of(new RaidReport("Theatre of Blood: Hard Mode", List.of("Main One", "Team Mate"), null, null, null)), raidReports);
		onRaidAnswered.accept(new RaidSubmission(RaidSubmission.Outcome.RECORDED, "Theatre Of Blood (HM)", null));
		var message = onlyChatMessage();
		assertTrue(message, message.contains("Theatre Of Blood (HM)") && message.contains("recorded for clan points"));
	}

	@Test
	public void aRaidThatSetAPersonalBestSendsAScreenshotOfTheNextFrame()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		onNextFrame.accept(new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB));
		onRaidAnswered.accept(new RaidSubmission(RaidSubmission.Outcome.RECORDED, "Theatre Of Blood (HM)", "pb-1"));

		var jpeg = ArgumentCaptor.forClass(byte[].class);
		verify(apiClient).sendPbScreenshot(any(), any(), eq("pb-1"), jpeg.capture());
		assertEquals(0xff, jpeg.getValue()[0] & 0xff);
		assertEquals(0xd8, jpeg.getValue()[1] & 0xff);
	}

	@Test
	public void theScreenshotIsSentWhenTheAnswerComesBeforeTheFrame()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		onRaidAnswered.accept(new RaidSubmission(RaidSubmission.Outcome.RECORDED, "Theatre Of Blood (HM)", "pb-1"));
		verify(apiClient, never()).sendPbScreenshot(any(), any(), any(), any());
		onNextFrame.accept(new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB));

		verify(apiClient).sendPbScreenshot(any(), any(), eq("pb-1"), any());
	}

	@Test
	public void noScreenshotLeavesTheClientForARaidThatSetNoPersonalBest()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		onNextFrame.accept(new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB));
		onRaidAnswered.accept(new RaidSubmission(RaidSubmission.Outcome.RECORDED, "Theatre Of Blood (HM)", null));

		verify(apiClient, never()).sendPbScreenshot(any(), any(), any(), any());
	}

	@Test
	public void splitPrivateMessagesAreHiddenForTheScreenshotOnly()
	{
		var privateMessages = mock(Widget.class);
		when(client.getWidget(InterfaceID.PmChat.CONTAINER)).thenReturn(privateMessages);
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		verify(privateMessages).setHidden(true);
		verify(privateMessages, never()).setHidden(false);

		onNextFrame.accept(new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB));
		verify(privateMessages).setHidden(false);
	}

	@Test
	public void privateMessagesTheGameHasHiddenStayHiddenAfterTheScreenshot()
	{
		var privateMessages = mock(Widget.class);
		when(privateMessages.isHidden()).thenReturn(true);
		when(client.getWidget(InterfaceID.PmChat.CONTAINER)).thenReturn(privateMessages);
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		onNextFrame.accept(new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB));

		verify(privateMessages, never()).setHidden(anyBoolean());
	}

	@Test
	public void noScreenshotIsTakenWithoutARaidToReport()
	{
		logInWithData();

		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		when(config.submitRaids()).thenReturn(true);
		finishRaidWith(List.of("Main One", "Stranger"), "Main One", "Team Mate");

		verify(drawManager, never()).requestNextFrameListener(any());
	}

	@Test
	public void aRaidIsReportedWithTheTimesTheGamePrintedJustBeforeIt()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		plugin.onChatMessage(gameMessage("Theatre of Blood completion time: <col=ff0000>17:00.20</col> (new personal best)"));
		plugin.onChatMessage(gameMessage("Theatre of Blood total completion time: <col=ff0000>24:40.20</col>. Personal best: 20:45.00"));
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		// the first raid's times are not reused for the second
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		assertEquals(Arrays.asList("17:00.20", null), raidReports.stream().map(RaidReport::getChallengeTime).collect(Collectors.toList()));
		assertEquals(Arrays.asList("24:40.20", null), raidReports.stream().map(RaidReport::getOverallTime).collect(Collectors.toList()));
	}

	@Test
	public void aTimeTheGameSendsAsAFriendsChatNotificationIsRead()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		// how Chambers of Xeric says its time
		var time = gameMessage("<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: <col=ff0000>3 players</col>"
			+ " Duration:</col> <col=ff0000>41:10</col> Personal best: </col><col=ff0000>40:03</col>");
		time.setType(ChatMessageType.FRIENDSCHATNOTIFICATION);
		plugin.onChatMessage(time);
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		assertEquals("41:10", raidReports.get(0).getOverallTime());
	}

	@Test
	public void aChambersPartyTheGameIsNotListingIsThePlayersInView()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Third Wheel");
		inView("Main One", "Team\u00a0Mate", "Third Wheel");

		finishChambersOf(3);

		assertEquals(List.of(new RaidReport("Chambers of Xeric", List.of("Main One", "Team Mate", "Third Wheel"), null, "41:10", null)), raidReports);
		assertEquals(List.of(), chatMessages());
	}

	@Test
	public void aRaidingPartyListLeftFromEarlierIsPassedOverForThePlayersInView()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Earlier Mate");
		var earlier = mock(Widget.class);
		when(earlier.getName()).thenReturn("Earlier Mate");
		var account = mock(Widget.class);
		when(account.getName()).thenReturn("Main One");
		var list = mock(Widget.class);
		when(list.getChildren()).thenReturn(new Widget[]{account, earlier});
		when(list.isHidden()).thenReturn(true);
		when(client.getWidget(InterfaceID.RaidsSidepanel.LIST)).thenReturn(list);
		inView("Main One", "Team Mate");

		finishChambersOf(2);

		assertEquals(List.of("Main One", "Team Mate"), raidReports.get(0).getParticipants());
	}

	@Test
	public void aChambersTeammateOutOfViewAtTheEndWasSeenSinceTheRaidBegan()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Third Wheel");
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		// someone who left the lobby before the raid began is not in it
		plugin.onPlayerSpawned(new PlayerSpawned(player("Lobby Guest")));
		inView("Main One", "Team Mate");
		beginChambers();
		plugin.onPlayerSpawned(new PlayerSpawned(player("Third Wheel")));

		finishChambersOf(3);

		assertEquals(List.of("Main One", "Team Mate", "Third Wheel"), raidReports.get(0).getParticipants());
	}

	@Test
	public void aChambersPartyThatCannotBeReadIsToldInChatAndNotSent()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Third Wheel");
		inView("Main One", "Team Mate");

		finishChambersOf(3);

		assertTrue(raidReports.isEmpty());
		var message = onlyChatMessage();
		assertTrue(message, message.contains("raid not sent"));
	}

	@Test
	public void aLargeChambersTeamTheGameSizesAsARangeIsToldInChatAndNotSent()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		inView("Main One", "Team Mate");

		finishChambers("11-15 players");

		assertTrue(raidReports.isEmpty());
		assertTrue(onlyChatMessage().contains("raid not sent"));
	}

	@Test
	public void aChambersPartyThatCannotBeReadSaysNothingAloneOrWithAnOutsider()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		inView("Main One");
		finishChambers("Solo");
		inView("Main One", "Outsider");

		finishChambersOf(3);

		assertTrue(raidReports.isEmpty());
		assertEquals(List.of(), chatMessages());
	}

	@Test
	public void aChambersPartyIsThePlayersInViewWhenSomeoneSeenEarlierHasLeft()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Left Early");
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		plugin.onPlayerSpawned(new PlayerSpawned(player("Left Early")));
		inView("Main One", "Team Mate");

		finishChambersOf(2);

		assertEquals(List.of("Main One", "Team Mate"), raidReports.get(0).getParticipants());
	}

	@Test
	public void thePlayersSeenInOneChambersAreForgottenWhenItEnds()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		plugin.onPlayerSpawned(new PlayerSpawned(player("Team Mate")));
		inView("Main One");
		finishChambersOf(2);

		// the next raid's teammate is never seen
		finishChambersOf(2);

		assertEquals(1, raidReports.size());
		assertEquals(List.of(), chatMessages());
	}

	@Test
	public void aPlayerSeenOutsideTheChambersOrWithTheSettingOffIsNotRemembered()
	{
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Third Wheel");
		inView("Main One", "Team Mate");
		// outside the Chambers, with the setting on
		when(config.submitRaids()).thenReturn(true);
		plugin.onPlayerSpawned(new PlayerSpawned(player("Third Wheel")));
		// inside it, with the setting off
		when(config.submitRaids()).thenReturn(false);
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		plugin.onPlayerSpawned(new PlayerSpawned(player("Third Wheel")));
		when(config.submitRaids()).thenReturn(true);

		finishChambersOf(3);

		assertTrue(raidReports.isEmpty());
	}

	@Test
	public void withTheSettingOffNoPlayersAreReadForAChambers()
	{
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		inView("Main One", "Team Mate");
		var teammate = player("Team Mate");

		plugin.onPlayerSpawned(new PlayerSpawned(teammate));
		finishChambersOf(2);

		assertTrue(raidReports.isEmpty());
		assertEquals(List.of(), chatMessages());
		verify(client, never()).getTopLevelWorldView();
	}

	@Test
	public void thePlayersInViewWhenAChambersBeginsAreNotRememberedOutsideItOrWithTheSettingOff()
	{
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Third Wheel");
		inView("Main One", "Team Mate", "Third Wheel");
		// outside the Chambers, with the setting on
		when(config.submitRaids()).thenReturn(true);
		beginChambers();
		// inside it, with the setting off
		when(config.submitRaids()).thenReturn(false);
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		beginChambers();
		when(config.submitRaids()).thenReturn(true);
		inView("Main One", "Team Mate");

		finishChambersOf(3);

		assertTrue(raidReports.isEmpty());
	}

	@Test
	public void thePlayersSeenAreForgottenWhenAChambersBeginsEvenWithTheSettingOff()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		plugin.onPlayerSpawned(new PlayerSpawned(player("Team Mate")));
		when(config.submitRaids()).thenReturn(false);
		beginChambers();
		when(config.submitRaids()).thenReturn(true);
		inView("Main One");

		finishChambersOf(2);

		assertTrue(raidReports.isEmpty());
	}

	@Test
	public void thePlayersSeenAreForgottenWhenTheSettingIsTurnedOff()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		plugin.onPlayerSpawned(new PlayerSpawned(player("Team Mate")));
		when(config.submitRaids()).thenReturn(false);
		changeSetting("submitRaids");
		when(config.submitRaids()).thenReturn(true);
		inView("Main One");

		finishChambersOf(2);

		assertTrue(raidReports.isEmpty());
	}

	@Test
	public void aRaidingPartyListThatIsShowingIsThePartyWhoeverIsInView()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate", "Passer By");
		var account = mock(Widget.class);
		when(account.getName()).thenReturn("Main One");
		var teammate = mock(Widget.class);
		when(teammate.getName()).thenReturn("Team Mate");
		var list = mock(Widget.class);
		when(list.getChildren()).thenReturn(new Widget[]{account, teammate});
		when(client.getWidget(InterfaceID.RaidsSidepanel.LIST)).thenReturn(list);
		inView("Main One", "Team Mate", "Passer By");

		finishChambersOf(3);

		assertEquals(List.of("Main One", "Team Mate"), raidReports.get(0).getParticipants());
	}

	private void beginChambers()
	{
		var begun = gameMessage("The raid has begun!");
		begun.setType(ChatMessageType.FRIENDSCHATNOTIFICATION);
		plugin.onChatMessage(begun);
	}

	private void finishChambersOf(int players)
	{
		finishChambers(players + " players");
	}

	/** Finishes a Chambers of Xeric with the Raiding Party tab not showing, its team size as the game prints it. */
	private void finishChambers(String teamSize)
	{
		var time = gameMessage("<col=ef20ff>Congratulations - your raid is complete!</col><br>Team size: <col=ff0000>" + teamSize + "</col>"
			+ " Duration:</col> <col=ff0000>41:10</col> Personal best: </col><col=ff0000>40:03</col>");
		time.setType(ChatMessageType.FRIENDSCHATNOTIFICATION);
		plugin.onChatMessage(time);
		plugin.onChatMessage(gameMessage("Your completed Chambers of Xeric count is: <col=ff0000>57</col>."));
	}

	/** Puts players of those names in the client's view. */
	@SuppressWarnings("unchecked")
	private void inView(String... names)
	{
		var players = Arrays.stream(names).map(PluginBehaviourTest::player).collect(Collectors.toList());
		IndexedObjectSet<Player> shown = mock(IndexedObjectSet.class);
		when(shown.stream()).thenAnswer(call -> players.stream());
		var worldView = mock(WorldView.class);
		doReturn(shown).when(worldView).players();
		when(client.getTopLevelWorldView()).thenReturn(worldView);
	}

	private static Player player(String name)
	{
		var player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		return player;
	}

	@Test
	public void aTombsOfAmascutRaidIsReportedWithItsLevel()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		clanOf("Sanguine PvM", "Main One", "Team Mate");
		when(client.getVarcStrValue(VarClientID.TOA_CLIENT_NAME0)).thenReturn("Main One");
		when(client.getVarcStrValue(VarClientID.TOA_CLIENT_NAME0 + 1)).thenReturn("Team Mate");
		when(client.getVarbitValue(VarbitID.TOA_CLIENT_RAID_LEVEL)).thenReturn(385);

		plugin.onChatMessage(gameMessage("Your completed Tombs of Amascut: Expert Mode count is: <col=ff0000>9</col>."));

		assertEquals(List.of(new RaidReport("Tombs of Amascut: Expert Mode", List.of("Main One", "Team Mate"), null, null, 385)), raidReports);
	}

	@Test
	public void noRaidIsReportedWithoutATokenOrWithOneTheApiRejected()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		when(config.apiToken()).thenReturn("");
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		when(config.apiToken()).thenReturn("secret-token");
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		assertEquals(0, raidReports.size());
	}

	@Test
	public void aTimePrintedLongBeforeARaidEndsIsNotThatRaids()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		plugin.onChatMessage(gameMessage("Theatre of Blood completion time: <col=ff0000>17:00.20</col> (new personal best)"));
		var printedAt = client.getTickCount();
		when(client.getTickCount()).thenReturn(printedAt + 11);
		// a raid that prints only an overall time does not pick up the earlier raid's challenge time
		plugin.onChatMessage(gameMessage("The Fractured Archive: Total completion time: <col=ef1020>30:25.80</col> (new personal best)"));
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		when(client.getTickCount()).thenReturn(printedAt + 22);
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		assertEquals(Arrays.asList(null, null), raidReports.stream().map(RaidReport::getChallengeTime).collect(Collectors.toList()));
		assertEquals(Arrays.asList("30:25.80", null), raidReports.stream().map(RaidReport::getOverallTime).collect(Collectors.toList()));
	}

	@Test
	public void aRaidIsNotReportedAloneWithAnOutsiderOrFromAnotherClan()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();

		finishRaidWith(List.of("Main One"), "Main One", "Team Mate");
		finishRaidWith(List.of("Main One", "Team Mate", "Outsider"), "Main One", "Team Mate");
		finishRaidIn("Some Other Clan", List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		// a party the account is not in is one the client still holds from an earlier raid
		finishRaidWith(List.of("Team Mate", "Third Wheel"), "Main One", "Team Mate", "Third Wheel");

		assertTrue(raidReports.isEmpty());
		assertEquals(List.of(), chatMessages());
	}

	@Test
	public void aPlayerTypingTheGamesLineReportsNothing()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		plugin.onChatMessage(raidCompletedMessage(ChatMessageType.PUBLICCHAT));

		assertEquals(1, raidReports.size());
	}

	@Test
	public void anUnauthorizedRaidReportTriggersADownload()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		onRaidAnswered.accept(RaidSubmission.of(RaidSubmission.Outcome.UNAUTHORIZED));
		after(Duration.ofMinutes(1));

		assertEquals(2, downloads);
		var message = onlyChatMessage();
		assertTrue(message, message.contains("raid may not have been recorded"));
	}

	@Test
	public void anAnswerForATokenSinceChangedIsNotToldInChat()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		changeSetting("apiToken");
		onRaidAnswered.accept(new RaidSubmission(RaidSubmission.Outcome.RECORDED, "Theatre Of Blood (HM)", null));

		assertEquals(List.of(), chatMessages());
	}

	@Test
	public void withTheSettingOffAClanRaidOnlyShowsTheHintOnce()
	{
		logInWithData();

		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		assertTrue(raidReports.isEmpty());
		var message = onlyChatMessage();
		assertTrue(message, message.contains("Submit clan raids"));
	}

	@Test
	public void whatThePluginSaysGoesInTheClanChatTab()
	{
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		var said = ArgumentCaptor.forClass(QueuedMessage.class);
		verify(chatMessageManager).queue(said.capture());
		assertEquals(ChatMessageType.CLAN_MESSAGE, said.getValue().getType());
	}

	@Test
	public void aRefusedOrUnansweredRaidReportIsToldInChat()
	{
		when(config.submitRaids()).thenReturn(true);
		logInWithData();
		finishRaidWith(List.of("Main One", "Team Mate"), "Main One", "Team Mate");

		onRaidAnswered.accept(new RaidSubmission(RaidSubmission.Outcome.REFUSED, "A group raid needs at least two clan members", null));
		onRaidAnswered.accept(RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN));

		var messages = chatMessages();
		assertEquals(2, messages.size());
		assertTrue(messages.get(0), messages.get(0).contains("raid not recorded") && messages.get(0).contains("A group raid needs at least two clan members."));
		assertTrue(messages.get(1), messages.get(1).contains("raid may not have been recorded") && messages.get(1).contains("/submitraid"));
	}

	@Test
	public void anUnknownGuestIsAnnouncedOnceHoweverOftenTheyHop()
	{
		logInWithData();
		var stranger = inChat("Who Dis", ClanRank.GUEST);
		var channel = clanChat(stranger);

		plugin.onClanMemberJoined(new ClanMemberJoined(channel, stranger));
		plugin.onClanMemberLeft(new ClanMemberLeft(channel, stranger));
		plugin.onClanMemberJoined(new ClanMemberJoined(channel, stranger));

		var message = onlyChatMessage();
		assertTrue(message, message.contains("Who Dis") && message.contains("Unknown"));
	}

	@Test
	public void aBlacklistedGuestIsAnnouncedWithTheReason()
	{
		logInWithData();
		var blacklisted = inChat("Bad_Egg", ClanRank.GUEST);

		plugin.onClanMemberJoined(new ClanMemberJoined(clanChat(blacklisted), blacklisted));

		assertTrue(onlyChatMessage().contains("Blacklisted: scammed"));
	}

	@Test
	public void anApplicantGuestIsAnnouncedAndListedAsInTheChat()
	{
		logIn();
		onDownloaded.accept(Fixtures.staffDownload(new ClanData(RECORDS.getMembers(),
			Collections.singletonList(Fixtures.known("New Person", ApiKnownName.KIND_APPLICANT)), RECORDS.getApprovals(), null)));
		var applicant = inChat("New Person", ClanRank.GUEST);

		plugin.onClanMemberJoined(new ClanMemberJoined(clanChat(applicant), applicant));

		assertTrue(onlyChatMessage().contains("Applicant"));
		assertEquals(Collections.singletonList(new Applicant("New Person", null, false, true)), plugin.buildModel().getApplicants());
	}

	@Test
	public void knownGuestsClanMembersAndOtherChatsAreNotAnnounced()
	{
		logInWithData();
		var alt = inChat("Alt One", ClanRank.GUEST);
		var clanMember = inChat("Main One", new ClanRank(10));
		var stranger = inChat("Who Dis", ClanRank.GUEST);
		var channel = clanChat(alt, clanMember);

		plugin.onClanMemberJoined(new ClanMemberJoined(channel, alt));
		plugin.onClanMemberJoined(new ClanMemberJoined(channel, clanMember));
		plugin.onClanMemberJoined(new ClanMemberJoined(mock(ClanChannel.class), stranger));

		verify(chatMessageManager, never()).queue(any());
	}

	@Test
	public void guestsOfAnotherClanAreNeitherAnnouncedNorListed()
	{
		inClan("Some Other Clan");
		logInWithData();
		var stranger = inChat("Who Dis", ClanRank.GUEST);

		plugin.onClanMemberJoined(new ClanMemberJoined(clanChat(stranger), stranger));

		verify(chatMessageManager, never()).queue(any());
		assertNull(plugin.buildModel().getGuests());
	}

	@Test
	public void someoneJoiningOrLeavingTheChatDoesNotCompareTheRosterAgain()
	{
		inClan("Sanguine PvM");
		logInWithData();
		var stranger = inChat("Who Dis", ClanRank.GUEST);
		var channel = clanChat(stranger);
		var compared = plugin.buildModel().getRoster();

		plugin.onClanMemberJoined(new ClanMemberJoined(channel, stranger));
		plugin.onClanMemberLeft(new ClanMemberLeft(channel, stranger));

		assertTrue(compared == plugin.buildModel().getRoster());
		assertEquals(1, plugin.buildModel().getGuests().size());

		// the once-a-minute recheck is what compares it again
		after(Duration.ofMinutes(1));
		assertTrue(compared != plugin.buildModel().getRoster());
	}

	@Test
	public void everyGuestIsAnnouncedWhenAskedFor()
	{
		when(config.guestNotice()).thenReturn(SanguineClanConfig.GuestNotice.ALL);
		logInWithData();
		var alt = inChat("Alt One", ClanRank.GUEST);

		plugin.onClanMemberJoined(new ClanMemberJoined(clanChat(alt), alt));

		assertTrue(onlyChatMessage().contains("Member's alt (Main One)"));
	}

	@Test
	public void thePanelListsGuestsWithTheOnesWorthALookFirst()
	{
		logInWithData();
		clanChat(inChat("Alt One", ClanRank.GUEST), inChat("Main One", new ClanRank(10)),
			inChat("Who Dis", ClanRank.GUEST), inChat("Bad Egg", ClanRank.GUEST));

		var guests = plugin.buildModel().getGuests();

		assertEquals(Arrays.asList("Bad Egg", "Who Dis", "Alt One"),
			Arrays.asList(guests.get(0).getName(), guests.get(1).getName(), guests.get(2).getName()));
		assertEquals(3, guests.size());
	}

	@Test
	public void clickingTheLookupOptionLooksThePlayerUpAndOpensThePanel() throws Exception
	{
		logInWithData();
		var clanListEntry = menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore");

		var added = offerLookup(clanListEntry);

		verify(added).setOption("Sanguine lookup");
		// a RuneLite-only entry: the game is sent nothing when it is clicked
		verify(added).setType(MenuAction.RUNELITE);

		click(added, clanListEntry);
		SwingUtilities.invokeAndWait(() -> { });

		var lookup = plugin.buildModel().getLookup();
		assertEquals("Alt One", lookup.getName());
		assertEquals("Alt of Main One", lookup.getSummary());
		verify(clientToolbar).openPanel(any());
		assertEquals(1, downloads);
	}

	/** Has the plugin add its lookup option to the entry's menu; returns the option it added. */
	private MenuEntry offerLookup(MenuEntry entry)
	{
		when(config.lookupMenu()).thenReturn(true);
		var menu = mock(Menu.class);
		var added = mock(MenuEntry.class, RETURNS_SELF);
		when(client.getMenu()).thenReturn(menu);
		when(menu.createMenuEntry(-2)).thenReturn(added);
		plugin.onMenuEntryAdded(new MenuEntryAdded(entry));
		return added;
	}

	private static void click(MenuEntry added, MenuEntry clicked)
	{
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Consumer<MenuEntry>> onClick = ArgumentCaptor.forClass(Consumer.class);
		verify(added).onClick(onClick.capture());
		onClick.getValue().accept(clicked);
	}

	private static List<MaterialTab> tabsOf(Container container)
	{
		var tabs = new ArrayList<MaterialTab>();
		for (var child : container.getComponents())
		{
			if (child instanceof MaterialTab)
			{
				tabs.add((MaterialTab) child);
			}
			else if (child instanceof Container)
			{
				tabs.addAll(tabsOf((Container) child));
			}
		}
		return tabs;
	}

	@Test
	public void theLookupOptionStaysOffOtherMenusAndCanBeTurnedOff()
	{
		logInWithData();
		var menu = mock(Menu.class);
		when(client.getMenu()).thenReturn(menu);

		when(config.lookupMenu()).thenReturn(true);
		plugin.onMenuEntryAdded(new MenuEntryAdded(menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Kick")));
		plugin.onMenuEntryAdded(new MenuEntryAdded(menuEntry(MenuAction.CC_OP, InterfaceID.Inventory.ITEMS, "Add ignore")));
		plugin.onMenuEntryAdded(new MenuEntryAdded(menuEntry(MenuAction.PLAYER_FIRST_OPTION, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore")));
		when(config.lookupMenu()).thenReturn(false);
		plugin.onMenuEntryAdded(new MenuEntryAdded(menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore")));

		verify(menu, never()).createMenuEntry(anyInt());
	}

	@Test
	public void playerNamesInChatAndTheClanAndFriendsListsGetTheOption()
	{
		logInWithData();

		verify(menuOf(InterfaceID.ClansSidepanel.PLAYERLIST, "Remove friend")).createMenuEntry(-2);
		verify(menuOf(InterfaceID.ClansGuestSidepanel.PLAYERLIST, "Add ignore")).createMenuEntry(-2);
		verify(menuOf(InterfaceID.Chatbox.SCROLLAREA, "Message")).createMenuEntry(-2);
		verify(menuOf(InterfaceID.Friends.LIST_CONTAINER, "Delete")).createMenuEntry(-2);
		verify(menuOf(InterfaceID.Chatbox.SCROLLAREA, "Report"), never()).createMenuEntry(anyInt());
	}

	/** The menu of a name in this component, after the plugin has had its chance to add to it. */
	private Menu menuOf(int componentId, String option)
	{
		offerLookup(menuEntry(MenuAction.CC_OP, componentId, option));
		return client.getMenu();
	}

	@Test
	public void shuttingDownRemovesThePanelAndIgnoresAResponseStillOnItsWay()
	{
		logIn();

		plugin.shutDown();
		onDownloaded.accept(DATA);

		verify(clientToolbar, times(1)).removeNavigation(any());
		assertNull(plugin.buildModel().getDataLine());
	}

	@Test
	public void thePanelDrawsEverySectionUnderItsTab() throws Exception
	{
		when(config.uploadRoster()).thenReturn(true);
		when(config.inactiveDays()).thenReturn(1);
		var settings = inClan("Sanguine PvM");
		var blacklisted = mock(ClanMember.class);
		when(blacklisted.getName()).thenReturn("Bad Egg");
		var renamed = mock(ClanMember.class);
		when(renamed.getName()).thenReturn("New Name");
		when(renamed.getJoinDate()).thenReturn(LocalDate.parse("2026-12-05"));
		var main = settings.getMembers().get(0);
		when(settings.getMembers()).thenReturn(Arrays.asList(main, blacklisted, renamed));
		clanChat(inChat("Who Dis", ClanRank.GUEST), inChat("Alt One", ClanRank.GUEST));
		var data = new ClanData(
			Arrays.asList(
				Fixtures.dated(Fixtures.member("Main One", "Sage", "Alt One"), "2020-01-01T00:00:00.000Z", null),
				Fixtures.member("Not Joined", "Natural"),
				Fixtures.member("Gone Away", "Natural")),
			RECORDS.getNames(), RECORDS.getApprovals(),
			Fixtures.rosterCheck(Collections.singletonList(Fixtures.renamed("Alt One", "New Name", true)), "Gone Away"));
		logIn();
		onDownloaded.accept(Fixtures.download(DATA.getMe(),
			Collections.singletonList(Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)),
			Fixtures.slayer(Fixtures.task("Vorkath")), data));
		onUploadFailed.accept(SyncFailure.NETWORK);
		var entry = menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore");
		click(offerLookup(entry), entry);

		var model = plugin.buildModel();
		assertEquals(1, model.getRoster().getRankMismatches().size());
		assertEquals(1, model.getRoster().getBlacklistedInClan().size());
		assertEquals(1, model.getRoster().getNameChanges().size());
		assertEquals(1, model.getRoster().getLeftClan().size());
		assertEquals(1, model.getRoster().getUnknownInClan().size());
		assertEquals(1, model.getRoster().getMissingFromClan().size());
		assertEquals(1, model.getInactive().size());
		assertEquals("New Name", model.getRecentJoins().get(0).getName());
		assertEquals(2, model.getGuests().size());
		assertTrue(model.getLookup() != null && model.getUploadLine() != null);
		assertEquals("Vorkath", model.getOverview().getSlayerTask().getTitle());
		assertNotNull(model.getOverview().getTaskAction());

		// an exception while drawing fails the test here; on the real event thread it would only be logged
		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, title -> { }, () -> { }, spriteManager);
			panel.setModel(model);
			// the member view comes first; the staff tabs are not in the panel until their view is chosen
			assertEquals(Arrays.asList("Clan", "Raids", "History", "Staff 6"), titles(tabsOf(panel)));
			assertTrue(tabsOf(panel).get(0).isSelected());
			// every count at its widest still fits on one row
			var views = views(tabsOf(panel));
			tabsOf(panel).get(1).setText("Raids 99+");
			tabsOf(panel).get(3).setText("Staff 99+");
			assertTrue(String.valueOf(views.getPreferredSize().width), views.getPreferredSize().width <= PluginPanel.PANEL_WIDTH - 20);
			panel.setModel(model);

			panel.showLookup();
			var tabs = tabsOf(panel);
			// one application; a rank change and a blacklisted member; a rename, a leaver and a stranger
			assertEquals(Arrays.asList("Clan", "Raids", "History", "Staff 6", "Now 1", "Ranks 2", "Roster 3"), titles(tabs));
			assertTrue(tabs.get(3).isSelected() && tabs.get(4).isSelected());

			((MaterialTabGroup) tabs.get(5).getParent()).select(tabs.get(5));
			panel.showLookup();
			assertTrue(tabs.get(4).isSelected());
		});

		// the roster's sections hide under their headers, the count still showing
		when(config.collapsedSections()).thenReturn("Left the clan");
		var collapsed = plugin.buildModel();
		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, plugin::toggleSection, () -> { }, spriteManager);
			panel.setModel(model);
			panel.showLookup();
			var roster = tabsOf(panel).get(6);
			((MaterialTabGroup) roster.getParent()).select(roster);
			assertNotNull(labelWith(panel, "Gone Away"));
			panel.setModel(collapsed);
			assertNull(labelWith(panel, "Gone Away"));
			assertNotNull(labelWith(panel, "Left the clan, still verified (1)"));

			var header = labelWith(panel, "Quiet for 1+ days (1)").getParent();
			header.dispatchEvent(new MouseEvent(header, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
		});
		verify(config).collapsedSections("Left the clan\nQuiet");
	}

	private static MaterialTabGroup views(List<MaterialTab> tabs)
	{
		return (MaterialTabGroup) tabs.get(0).getParent();
	}

	private static List<String> titles(List<MaterialTab> tabs)
	{
		return tabs.stream().map(MaterialTab::getText).collect(Collectors.toList());
	}

	@Test
	public void aMemberGetsTheOverviewAndTheProfileLookupButNoStaffTools() throws Exception
	{
		uploadingRosterOf("Sanguine PvM");
		clanChat(inChat("Who Dis", ClanRank.GUEST));
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(null), Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
		after(Duration.ofMinutes(1));
		var entry = menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore");
		click(offerLookup(entry), entry);

		var model = plugin.buildModel();
		assertFalse(model.isStaff());
		assertEquals("Alt of Main One", model.getLookup().getSummary());
		assertEquals(Arrays.asList("Drop points: 250, clan points: 40", "Slayer tasks: 12"), model.getLookup().getDetails());
		assertNull(model.getGuests());
		assertNull(model.getRoster());
		assertTrue(model.getDataLine(), model.getDataLine().startsWith("Updated "));
		assertEquals("Zulrah", model.getOverview().getBounties().get(0).getTitle());
		assertNull(model.getNotice());
		assertTrue(uploads.isEmpty());

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, title -> { }, () -> { }, spriteManager);
			panel.setModel(model);
			var tabs = tabsOf(panel);
			assertEquals(Arrays.asList("Clan", "Raids", "History"), titles(tabs));

			// the history has a tab of its own, which a redraw leaves chosen
			views(tabs).select(tabs.get(2));
			panel.setModel(model);
			assertNull(labelWith(panel, "Zulrah"));
			assertNotNull(labelWith(panel, "Monthly leaderboard"));

			// a lookup has no staff view to bring forward: it is on the member view
			panel.showLookup();
			assertTrue(tabs.get(0).isSelected());
			assertNotNull(labelWith(panel, "Zulrah"));
		});
	}

	private static List<JLabel> labelsOf(Container container)
	{
		var labels = new ArrayList<JLabel>();
		for (var child : container.getComponents())
		{
			if (child instanceof JLabel)
			{
				labels.add((JLabel) child);
			}
			else if (child instanceof Container)
			{
				labels.addAll(labelsOf((Container) child));
			}
		}
		return labels;
	}

	private static JLabel labelWith(Container container, String text)
	{
		return labelsOf(container).stream().filter(label -> String.valueOf(label.getText()).contains(text)).findFirst().orElse(null);
	}

	@Test
	public void aSectionOfTheMemberViewIsHiddenUnderItsHeaderAndShownAgainAndTheChoiceIsKept() throws Exception
	{
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(null), Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
		var open = plugin.buildModel();
		when(config.collapsedSections()).thenReturn("Bounties");
		var collapsed = plugin.buildModel();
		assertEquals(Collections.singleton("Bounties"), collapsed.getCollapsed());

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, plugin::toggleSection, () -> { }, spriteManager);
			panel.setModel(open);
			assertNotNull(labelWith(panel, "Zulrah"));
			panel.setModel(collapsed);
			assertNull(labelWith(panel, "Zulrah"));

			for (var title : Arrays.asList("Slayer task", "Bounties (1)"))
			{
				var header = labelWith(panel, title).getParent();
				header.dispatchEvent(new MouseEvent(header, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
			}
		});

		verify(config).collapsedSections("Bounties\nSlayer task");
		verify(config).collapsedSections("");
	}

	@Test
	public void theHistorySectionsHideUnderTheirHeadersToo() throws Exception
	{
		logIn();
		var data = Fixtures.memberDownload(null);
		onDownloaded.accept(new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), null, null, null,
			Fixtures.raids(2, Fixtures.raidPartner("7", "Raid Buddy", 2)), Fixtures.monthly()));
		var open = plugin.buildModel();
		when(config.collapsedSections()).thenReturn("Raided with");
		var collapsed = plugin.buildModel();

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, plugin::toggleSection, () -> { }, spriteManager);
			panel.setModel(open);
			var tabs = tabsOf(panel);
			views(tabs).select(tabs.get(2));
			assertNotNull(labelWith(panel, "Raid Buddy"));
			panel.setModel(collapsed);
			assertNull(labelWith(panel, "Raid Buddy"));

			var header = labelWith(panel, "Monthly leaderboard").getParent();
			header.dispatchEvent(new MouseEvent(header, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
		});

		verify(config).collapsedSections("Monthly leaderboard\nRaided with");
	}

	private static MemberData withEvents(ApiEvent... events)
	{
		var data = Fixtures.memberDownload(null);
		return new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), Arrays.asList(events), null, null, null, null);
	}

	@Test
	public void anEventOrVoteThatBeganInTheLastDayIsAnnouncedOnceAndAnOlderOneNotAtAll()
	{
		when(config.eventNotice()).thenReturn(true);
		var events = new ApiEvent[]{
			Fixtures.began(Fixtures.event("Raid of the Week vote", null, "2026-12-08T09:00:00.000Z", null), "2026-12-07T09:00:00.000Z"),
			Fixtures.began(Fixtures.event("December Bingo", null, null, null), "2026-12-01T00:00:00.000Z")};
		logIn();
		onDownloaded.accept(withEvents(events));

		var message = onlyChatMessage();
		assertTrue(message, message.contains("Raid of the Week vote") && message.contains(", ends 8 Dec 9:00 AM."));

		after(Duration.ofMinutes(30));
		onDownloaded.accept(withEvents(events));

		verify(chatMessageManager, times(1)).queue(any());
	}

	@Test
	public void eventsAreNotAnnouncedWhenTurnedOffNorAgainOnceTurnedOn()
	{
		var event = Fixtures.began(Fixtures.event("December Bingo", null, null, null), "2026-12-07T09:00:00.000Z");
		logIn();
		onDownloaded.accept(withEvents(event));
		when(config.eventNotice()).thenReturn(true);
		after(Duration.ofMinutes(30));
		onDownloaded.accept(withEvents(event));

		verify(chatMessageManager, never()).queue(any());
	}

	private static MemberData withNews(ApiAnnouncement... announcements)
	{
		var data = Fixtures.memberDownload(null);
		return new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), null, Arrays.asList(announcements), null, null, null);
	}

	private static ApiAnnouncement news(String postedAt, String headline)
	{
		return Fixtures.with(Fixtures.announcement("A Mod", postedAt, headline + " and more"), "headline", headline);
	}

	/** Keeps the newest announcement told in chat, as the config would. */
	private void keepAnnouncementMarks()
	{
		var mark = new String[]{""};
		when(config.announcementsNoticed()).thenAnswer(call -> mark[0]);
		doAnswer(call -> mark[0] = call.getArgument(0)).when(config).announcementsNoticed(any());
	}

	private List<String> chatMessages()
	{
		var messages = ArgumentCaptor.forClass(QueuedMessage.class);
		verify(chatMessageManager, org.mockito.Mockito.atLeast(0)).queue(messages.capture());
		return messages.getAllValues().stream().map(QueuedMessage::getRuneLiteFormattedMessage).collect(Collectors.toList());
	}

	@Test
	public void anAnnouncementIsToldInChatOnceAndTheFirstDownloadOnlyTakesNote()
	{
		when(config.announcementNotice()).thenReturn(true);
		keepAnnouncementMarks();
		logIn();
		onDownloaded.accept(withNews(news("2026-12-06T09:00:00.000Z", "Old news")));
		assertEquals(List.of(), chatMessages());

		after(Duration.ofMinutes(30));
		var raidNight = news("2026-12-07T10:00:00.000Z", "Raid night on Friday");
		onDownloaded.accept(withNews(raidNight, news("2026-12-06T09:00:00.000Z", "Old news")));
		var message = onlyChatMessage();
		assertTrue(message, message.contains("Sanguine announcement: ") && message.contains("Raid night on Friday"));

		// told once, whether or not the panel was opened
		after(Duration.ofMinutes(30));
		onDownloaded.accept(withNews(raidNight));
		verify(chatMessageManager, times(1)).queue(any());
	}

	@Test
	public void anAnnouncementsTagsDoNotReachChat()
	{
		when(config.announcementNotice()).thenReturn(true);
		keepAnnouncementMarks();
		logIn();
		onDownloaded.accept(withNews(news("2026-12-06T09:00:00.000Z", "Old news")));

		onDownloaded.accept(withNews(news("2026-12-07T10:00:00.000Z", "<col=ff0000><img=1>Raid night</col>"),
			news("2026-12-06T09:00:00.000Z", "Old news")));
		var message = onlyChatMessage();
		assertTrue(message, message.contains("Raid night") && !message.contains("ff0000") && !message.contains("<img"));
	}

	@Test
	public void manyNewAnnouncementsTakeTwoChatLines()
	{
		when(config.announcementNotice()).thenReturn(true);
		keepAnnouncementMarks();
		logIn();
		onDownloaded.accept(withNews(news("2026-12-01T12:00:00.000Z", "Told before")));

		onDownloaded.accept(withNews(news("2026-12-07T11:00:00.000Z", "Newest"), news("2026-12-07T10:00:00.000Z", "Second"),
			news("2026-12-07T09:00:00.000Z", "Third"), news("2026-12-01T12:00:00.000Z", "Told before")));

		var messages = chatMessages();
		assertEquals(2, messages.size());
		assertTrue(messages.get(0), messages.get(0).contains("Newest"));
		assertTrue(messages.get(1), messages.get(1).contains("2 more") && messages.get(1).contains("in the side panel"));
	}

	@Test
	public void announcementsAreNotToldWhenTurnedOffNorAgainOnceTurnedOn()
	{
		keepAnnouncementMarks();
		logIn();
		onDownloaded.accept(withNews(news("2026-12-06T09:00:00.000Z", "Old news")));
		var raidNight = withNews(news("2026-12-07T10:00:00.000Z", "Raid night on Friday"));
		onDownloaded.accept(raidNight);
		when(config.announcementNotice()).thenReturn(true);
		onDownloaded.accept(raidNight);

		verify(chatMessageManager, never()).queue(any());
	}

	@Test
	public void workWaitingOnStaffIsAnnouncedAtLoginAndAgainOnlyWhenAQueueGrows()
	{
		when(config.approvalNotice()).thenReturn(true);
		logInWithData();

		var message = onlyChatMessage();
		assertTrue(message, message.contains("1 waiting on staff: ") && message.contains("Applications"));

		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		verify(chatMessageManager, times(1)).queue(any());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.staffDownload(new ClanData(RECORDS.getMembers(), RECORDS.getNames(),
			Collections.singletonList(Fixtures.queue("Applications", 3, null)), null)));
		verify(chatMessageManager, times(2)).queue(any());
	}

	@Test
	public void eachBountyIsAnnouncedOnceIncludingOnesOpenAtLogin()
	{
		when(config.bountyNotice()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));

		var message = onlyChatMessage();
		assertTrue(message, message.contains("Zulrah") && message.contains(". 10 clan points. Open until claimed."));

		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.memberDownload(null,
			Fixtures.bounty("b2", Fixtures.task("Vorkath"), null), Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));

		verify(chatMessageManager, times(2)).queue(any());
	}

	@Test
	public void bountiesAreNotAnnouncedWhenTurnedOffNorAgainOnceTurnedOn()
	{
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
		when(config.bountyNotice()).thenReturn(true);
		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.memberDownload(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));

		verify(chatMessageManager, never()).queue(any());
	}

	/** Presses the button the panel is showing; when it shows none, one for a task as it would with nothing in hand. */
	private void press(boolean skip)
	{
		var overview = plugin.buildModel().getOverview();
		var shown = overview == null ? null : overview.getTaskAction();
		plugin.taskPressed(shown != null ? shown : new MemberOverview.TaskAction(skip, "Get a task", null, null, null));
	}

	/** Logged in, in the standing event with two skips: no task in hand, or one that is not free to replace yet. */
	private void logInToSlayer(String bossInHand)
	{
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(bossInHand == null ? null : Fixtures.task(bossInHand))));
	}

	@Test
	public void askingForATaskSendsOneRequestForTheMembersOwnIdAndShowsTheTaskItIsAnsweredWith()
	{
		logInToSlayer(null);
		assertEquals("Get a task", plugin.buildModel().getOverview().getTaskAction().getLabel());

		press(false);
		// a second press while the first is on its way
		press(false);

		assertEquals(1, taskRequests);
		verify(apiClient).rollSlayerTask(eq(HttpUrl.parse("https://clan.example")), eq(new Credentials("secret-token", "Main One")),
			eq("1"), eq(false), eq(null), any());
		assertTrue(plugin.buildModel().isTaskBusy());
		assertNotNull(plugin.buildModel().getOverview().getTaskAction());

		onTaskAnswered.accept(new TaskRoll(TaskRoll.Outcome.ROLLED, Fixtures.slayer(Fixtures.task("Vorkath")), null));

		var model = plugin.buildModel();
		assertEquals("Vorkath", model.getOverview().getSlayerTask().getTitle());
		assertFalse(model.isTaskBusy());
		assertNull(model.getTaskNotice());
		// the task just handed out can be skipped in turn
		assertEquals("Skip task", model.getOverview().getTaskAction().getLabel());
	}

	@Test
	public void aSkipIsAskedForAsASkipOfTheTaskTheMemberWasAskedAbout()
	{
		logInToSlayer("Zulrah");
		var askedAbout = plugin.buildModel().getOverview().getTaskAction();

		// by the time they answer, the panel has a task handed out later
		after(Duration.ofMinutes(30));
		var later = Fixtures.with(Fixtures.task("Vorkath"), "assignedAt", "2026-12-07T12:20:00.000Z");
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(later)));
		plugin.taskPressed(askedAbout);

		// so the API, which holds Vorkath, gives up nothing
		verify(apiClient).rollSlayerTask(any(), any(), eq("1"), eq(true), eq("2026-12-07T08:00:00.000Z"), any());
	}

	@Test
	public void aRefusalIsShownAndNothingIsOfferedAgainUntilTheNextDownload()
	{
		logInToSlayer(null);
		press(false);

		onTaskAnswered.accept(new TaskRoll(TaskRoll.Outcome.TASK_IN_HAND, null, "2026-12-07T16:00:00.000Z"));

		var refused = plugin.buildModel();
		assertEquals("You still have a task. Free new task in 4h.", refused.getTaskNotice());
		// what was downloaded said there was no task, and it was wrong
		assertFalse(refused.getOverview().getTaskAction().isAvailable());
		press(false);
		assertEquals(1, taskRequests);

		// that download is not waited an interval for, only the minute between any two
		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(Fixtures.task("Zulrah"))));

		var downloaded = plugin.buildModel();
		// the refusal is still there to explain the task that has appeared
		assertEquals(refused.getTaskNotice(), downloaded.getTaskNotice());
		assertEquals("Skip task", downloaded.getOverview().getTaskAction().getLabel());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(Fixtures.task("Zulrah"))));
		assertNull(plugin.buildModel().getTaskNotice());
	}

	@Test
	public void aRefusalMoreThanAMinuteAfterTheLastDownloadStartsTheNextAtOnce()
	{
		logInToSlayer("Zulrah");
		after(Duration.ofMinutes(5));
		press(true);

		onTaskAnswered.accept(TaskRoll.of(TaskRoll.Outcome.TASK_CHANGED));

		assertEquals(2, downloads);
	}

	@Test
	public void aRequestThatGotNoAnswerIsNotOfferedAgainEitherSoNoSkipIsSpentTwice()
	{
		logInToSlayer("Zulrah");
		press(true);

		onTaskAnswered.accept(TaskRoll.of(TaskRoll.Outcome.UNKNOWN));

		assertTrue(plugin.buildModel().getTaskNotice().contains("may or may not have changed"));
		assertFalse(plugin.buildModel().getOverview().getTaskAction().isAvailable());
		press(true);
		assertEquals(1, taskRequests);
	}

	@Test
	public void aTokenRejectedWhileAskingForATaskDropsTheDataLikeAnyOtherRejection()
	{
		logInToSlayer(null);
		press(false);

		onTaskAnswered.accept(TaskRoll.of(TaskRoll.Outcome.UNAUTHORIZED));

		var model = plugin.buildModel();
		assertNull(model.getOverview());
		assertTrue(model.getNotice().contains("Token rejected"));
		after(Duration.ofHours(5));
		assertEquals(1, downloads);
	}

	@Test
	public void aTaskIsOnlyOfferedWhileLoggedInWithATokenAndNotDownloading()
	{
		logInToSlayer(null);
		assertNotNull(plugin.buildModel().getOverview().getTaskAction());

		setGameState(GameState.LOGIN_SCREEN);
		assertNotNull(plugin.buildModel().getOverview());
		assertEquals("Get a task (log in first)", plugin.buildModel().getOverview().getTaskAction().shownLabel());
		press(false);

		logIn();
		when(config.apiToken()).thenReturn("");
		assertFalse(plugin.buildModel().getOverview().getTaskAction().isAvailable());
		press(false);

		when(config.apiToken()).thenReturn("secret-token");
		after(Duration.ofMinutes(30));
		// the download now on its way could be answered with the task as it was before
		assertEquals(2, downloads);
		assertFalse(plugin.buildModel().getOverview().getTaskAction().isAvailable());
		press(false);

		assertEquals(0, taskRequests);
	}

	@Test
	public void noDownloadStartsWhileATaskIsBeingAskedFor()
	{
		logInToSlayer(null);
		press(false);

		after(Duration.ofMinutes(30));
		plugin.refreshPressed();
		assertEquals(1, downloads);

		onTaskAnswered.accept(new TaskRoll(TaskRoll.Outcome.ROLLED, Fixtures.slayer(Fixtures.task("Vorkath")), null));
		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
	}

	@Test
	public void anAnswerAboutATaskForTheAccountLoggedOutOfIsIgnored()
	{
		logInToSlayer(null);
		press(false);
		var earlier = onTaskAnswered;

		setGameState(GameState.LOGIN_SCREEN);
		when(account.getName()).thenReturn("Other Guy");
		now = now.plus(Duration.ofMinutes(2));
		logIn();
		earlier.accept(new TaskRoll(TaskRoll.Outcome.ROLLED, Fixtures.slayer(Fixtures.task("Vorkath")), null));

		assertNull(plugin.buildModel().getOverview());
		assertFalse(plugin.buildModel().isTaskBusy());
	}

	/** Buys {@code quantity} skips at the price the panel shows, or at 3 when it offers none. */
	private void buy(int quantity)
	{
		var overview = plugin.buildModel().getOverview();
		var offer = overview == null ? null : overview.getSkipOffer();
		plugin.buySkipsPressed(new MemberOverview.SkipOrder(quantity, offer == null ? 3 : offer.getPrice()));
	}

	/** The standing the API answers a purchase of two skips with: four skips and 34 clan points left to spend. */
	private static SkipPurchase bought()
	{
		var after = Fixtures.with(Fixtures.slayer(null), "skips", 4, "skipShop", new ApiSlayer.SkipShop(3, 34));
		return new SkipPurchase(SkipPurchase.Outcome.BOUGHT, after, 2, 6, null, null);
	}

	@Test
	public void buyingSkipsSendsOneRequestAtTheShownPriceAndShowsTheStandingItIsAnsweredWith()
	{
		logInToSlayer(null);
		assertEquals("Buy skips (3 clan points each)", plugin.buildModel().getOverview().getSkipOffer().shownLabel());

		buy(2);
		// a second press while the first is on its way, and a task request, which waits for it
		buy(2);
		press(false);

		assertEquals(1, purchaseRequests);
		assertEquals(0, taskRequests);
		verify(apiClient).buySlayerSkips(eq(HttpUrl.parse("https://clan.example")), eq(new Credentials("secret-token", "Main One")),
			eq("1"), eq(2), eq(3), any());
		assertTrue(plugin.buildModel().isPurchaseBusy());
		assertEquals("Get a task (buying skips...)", plugin.buildModel().getOverview().getTaskAction().shownLabel());
		assertTrue(plugin.buildModel().getOverview().getSkipOffer().isAvailable());

		onPurchaseAnswered.accept(bought());

		var model = plugin.buildModel();
		assertFalse(model.isPurchaseBusy());
		assertEquals("Bought 2 skips for 6 clan points.", model.getTaskNotice());
		assertTrue(model.getOverview().getSlayerNotes().contains("34 clan points to spend"));
		assertEquals(34, model.getOverview().getSkipOffer().getSpendableClanPoints());
	}

	@Test
	public void aPurchaseIsFollowedByADownloadThatKeepsItsNotice()
	{
		logInToSlayer(null);
		buy(2);
		onPurchaseAnswered.accept(bought());

		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(null)));
		assertEquals("Bought 2 skips for 6 clan points.", plugin.buildModel().getTaskNotice());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(null)));
		assertNull(plugin.buildModel().getTaskNotice());
	}

	@Test
	public void aRefusedPurchaseIsShownAndNothingIsOfferedAgainUntilTheNextDownload()
	{
		logInToSlayer(null);
		buy(1);

		onPurchaseAnswered.accept(new SkipPurchase(SkipPurchase.Outcome.PRICE_CHANGED, null, 0, 0, 5, null));

		var refused = plugin.buildModel();
		assertEquals("Skip price changed to 5 clan points. Nothing bought.", refused.getTaskNotice());
		// shown, but disabled until the download that follows
		assertEquals("Buy skips (updating...)", refused.getOverview().getSkipOffer().shownLabel());
		assertFalse(refused.getOverview().getSkipOffer().isAvailable());
		buy(1);
		assertEquals(1, purchaseRequests);
	}

	@Test
	public void theSkipButtonStaysWhenNoPurchaseCanBeSentAndSaysWhy()
	{
		logInToSlayer(null);
		press(false);
		assertEquals("Buy skips (getting a task...)", plugin.buildModel().getOverview().getSkipOffer().shownLabel());

		onTaskAnswered.accept(new TaskRoll(TaskRoll.Outcome.ROLLED, Fixtures.slayer(Fixtures.task("Vorkath")), null));
		assertTrue(plugin.buildModel().getOverview().getSkipOffer().isAvailable());

		setGameState(GameState.LOGIN_SCREEN);
		assertEquals("Buy skips (log in first)", plugin.buildModel().getOverview().getSkipOffer().shownLabel());
		buy(1);
		assertEquals(0, purchaseRequests);
	}

	@Test
	public void aTokenRejectedWhileBuyingDropsTheDataLikeAnyOtherRejection()
	{
		logInToSlayer(null);
		buy(1);

		onPurchaseAnswered.accept(SkipPurchase.of(SkipPurchase.Outcome.UNAUTHORIZED));

		assertNull(plugin.buildModel().getOverview());
		assertTrue(plugin.buildModel().getNotice().contains("Token rejected"));
	}

	@Test
	public void noDownloadStartsWhileSkipsAreBeingBought()
	{
		logInToSlayer(null);
		buy(1);

		after(Duration.ofMinutes(30));
		plugin.refreshPressed();

		assertEquals(1, downloads);
	}

	@Test
	public void aTokenThatBelongsToNoMemberIsOfferedNoTaskAndAsksForNone()
	{
		logIn();
		onDownloaded.accept(new MemberData(Fixtures.me(null), Collections.emptyList(), null, false, null, DATA.getRecords(), null, null, null, null, null));

		assertNull(plugin.buildModel().getOverview().getTaskAction());
		press(false);

		assertEquals(0, taskRequests);
	}

	@Test
	public void aBountyThatIsNoLongerListedIsSaidToBeClosedOnce()
	{
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
		when(config.bountyNotice()).thenReturn(true);

		// a download that failed says nothing about the bounty
		after(Duration.ofMinutes(30));
		onDownloadFailed.accept(SyncFailure.SERVER_ERROR);
		verify(chatMessageManager, never()).queue(any());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		assertTrue(onlyChatMessage(), onlyChatMessage().contains("bounty closed") && onlyChatMessage().contains("Zulrah"));

		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		verify(chatMessageManager, times(1)).queue(any());
	}

	@Test
	public void theStandingIsHeadedByTheAccountAndTheIconOfItsRankInTheClan() throws Exception
	{
		var own = Fixtures.memberDownload(null);
		logIn();
		onDownloaded.accept(own);
		assertEquals("Main One", plugin.buildModel().getAccountName());
		assertNull(plugin.buildModel().getRankIcon());

		// the game names the clan's members a moment after login
		var clan = mock(ClanSettings.class);
		var legend = new ClanTitle(9, "Legend");
		var sage = new ClanTitle(7, "Sage");
		var icon = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
		var altIcon = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
		// as the game spells names, which is not always as the clan does
		var listed = Arrays.asList(clanMember("Main\u00a0One", 40), clanMember("Alt One", 20));
		when(clan.getMembers()).thenReturn(listed);
		when(clan.titleForRank(new ClanRank(40))).thenReturn(legend);
		when(clan.titleForRank(new ClanRank(20))).thenReturn(sage);
		when(chatIconManager.getRankImage(legend)).thenReturn(icon);
		when(chatIconManager.getRankImage(sage)).thenReturn(altIcon);
		var myth = new ClanTitle(11, "Myth");
		var mythIcon = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
		when(clan.titleForRank(new ClanRank(50))).thenReturn(myth);
		when(chatIconManager.getRankImage(myth)).thenReturn(mythIcon);
		when(client.getClanSettings()).thenReturn(clan);
		plugin.onClanChannelChanged(new ClanChannelChanged(null, 0, false));
		var entry = menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore");
		click(offerLookup(entry), entry);

		// with points that earn another rank than the one held in game, and a rank to progress to
		onDownloaded = null;
		now = now.plus(Duration.ofMinutes(30));
		plugin.onGameTick(new GameTick());
		onDownloaded.accept(new MemberData(own.getMe(), own.getBounties(), null, false, Fixtures.rank("Sage", "Myth", 50), own.getRecords(), null, null, null, null, null));

		var model = plugin.buildModel();
		assertEquals(50, model.getOverview().getProgress().getPercent());
		assertEquals(icon, model.getRankIcon());
		// the ends of the bar carry the icons of the ranks they name
		assertEquals(altIcon, model.getPointsRankIcon());
		assertEquals(mythIcon, model.getNextRankIcon());
		// a lookup shows the rank of the account looked up, here the alt
		assertEquals(altIcon, model.getLookupRankIcon());
		assertEquals("Rank: Sage", model.getLookup().getDetails().get(0));
		SwingUtilities.invokeAndWait(() -> new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, title -> { }, () -> { }, spriteManager).setModel(model));

		setGameState(GameState.LOGIN_SCREEN);
		assertEquals("Main One", plugin.buildModel().getAccountName());
		assertNull(plugin.buildModel().getRankIcon());
		assertNull(plugin.buildModel().getNextRankIcon());
	}

	private static ClanMember clanMember(String name, int rank)
	{
		var member = mock(ClanMember.class);
		when(member.getName()).thenReturn(name);
		when(member.getRank()).thenReturn(new ClanRank(rank));
		return member;
	}

	private static ApiTask taskFreeAt(String freeNewTaskAt)
	{
		return Fixtures.with(Fixtures.task("Vorkath"), "metric", "vorkath", "freeNewTaskAt", freeNewTaskAt);
	}

	@Test
	public void aNewTaskComingFreeWhilePlayingIsAnnouncedOnce()
	{
		when(config.freeTaskNotice()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(taskFreeAt("2026-12-07T12:10:00.000Z"))));

		after(Duration.ofMinutes(9));
		verify(chatMessageManager, never()).queue(any());

		after(Duration.ofMinutes(1));
		assertTrue(onlyChatMessage(), onlyChatMessage().contains("free new task") && onlyChatMessage().contains("Vorkath"));

		after(Duration.ofMinutes(5));
		verify(chatMessageManager, times(1)).queue(any());
	}

	@Test
	public void aTaskThatWasAlreadyFreeToReplaceAtLoginIsNotAnnounced()
	{
		when(config.freeTaskNotice()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(taskFreeAt("2026-12-07T11:00:00.000Z"))));

		after(Duration.ofMinutes(5));

		verify(chatMessageManager, never()).queue(any());
	}

	@Test
	public void theTaskInHandIsShownAsOneInfoBoxUntilThereIsNoneOrItIsTurnedOff()
	{
		when(config.taskInfoBox()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(taskFreeAt("2026-12-07T16:00:00.000Z"))));
		after(Duration.ofMinutes(1));

		var shown = ArgumentCaptor.forClass(InfoBox.class);
		verify(infoBoxManager).addInfoBox(shown.capture());
		assertEquals("Sanguine slayer task: Vorkath</br>Free new task in 4h", shown.getValue().getTooltip());
		verify(spriteManager).getSpriteAsync(anyInt(), eq(0), eq(shown.getValue()));

		when(config.taskInfoBox()).thenReturn(false);
		changeSetting("taskInfoBox");
		verify(infoBoxManager).removeInfoBox(shown.getValue());

		when(config.taskInfoBox()).thenReturn(true);
		changeSetting("taskInfoBox");
		plugin.shutDown();
		verify(infoBoxManager, times(2)).addInfoBox(any());
		verify(infoBoxManager, times(2)).removeInfoBox(any());
	}

	@Test
	public void theTaskInfoBoxWrapsItsListOfDrops()
	{
		when(config.taskInfoBox()).thenReturn(true);
		logIn();
		var drops = List.of("Dragonbone necklace", "Skeletal visage", "Draconic visage", "Jar of Decay", "Vorki");
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(Fixtures.with(taskFreeAt("2026-12-07T16:00:00.000Z"), "drops", drops))));
		after(Duration.ofMinutes(1));

		var shown = ArgumentCaptor.forClass(InfoBox.class);
		verify(infoBoxManager).addInfoBox(shown.capture());
		assertEquals("Sanguine slayer task: Vorkath</br>Drops that count: Dragonbone necklace, Skeletal visage,</br>"
			+ "Draconic visage, Jar of Decay, Vorki</br>Free new task in 4h", shown.getValue().getTooltip());
	}

	@Test
	public void clickingTheDropCountListsTheDropsAndIsRemembered() throws Exception
	{
		logIn();
		var drops = List.of("Dragonbone necklace", "Skeletal visage", "Draconic visage", "Jar of Decay", "Vorki");
		onDownloaded.accept(Fixtures.memberDownload(Fixtures.slayer(Fixtures.with(taskFreeAt("2026-12-07T16:00:00.000Z"), "drops", drops))));
		var shut = plugin.buildModel();
		when(config.collapsedSections()).thenReturn("Slayer task drops");
		var opened = plugin.buildModel();
		when(config.collapsedSections()).thenReturn("");

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, plugin::toggleSection, () -> { }, spriteManager);
			panel.setModel(opened);
			var list = labelWith(panel, "Drops that count: Dragonbone necklace, Skeletal visage");
			// the list wraps, and still does with the pointer over it
			var height = list.getPreferredSize().height;
			assertTrue(String.valueOf(height), height > labelWith(panel, "Free new task").getPreferredSize().height);
			list.getParent().dispatchEvent(new MouseEvent(list.getParent(), MouseEvent.MOUSE_ENTERED, 0, 0, 1, 1, 0, false));
			assertEquals(height, list.getPreferredSize().height);

			panel.setModel(shut);
			assertNull(labelWith(panel, "Dragonbone necklace"));
			var count = labelWith(panel, "Show the 5 drops that count").getParent();
			count.dispatchEvent(new MouseEvent(count, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
		});
		verify(config).collapsedSections("Slayer task drops");
	}

	@Test
	public void theOpenBountiesShareOneInfoBoxThatGoesWhenTheLastOneCloses()
	{
		when(config.bountyInfoBox()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.memberDownload(null,
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), null), Fixtures.bounty("b2", Fixtures.task("Vorkath"), "2026-12-07T18:30:00.000Z")));

		var shown = ArgumentCaptor.forClass(InfoBox.class);
		verify(infoBoxManager).addInfoBox(shown.capture());
		assertEquals("2", shown.getValue().getText());
		assertEquals("Sanguine bounties</br>Zulrah. 10 clan points. Open until claimed.</br>Vorkath. 10 clan points. Ends in 7h.",
			shown.getValue().getTooltip());

		// the same two a download later: the box stays as it is
		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.memberDownload(null,
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), null), Fixtures.bounty("b2", Fixtures.task("Vorkath"), "2026-12-07T18:30:00.000Z")));
		verify(infoBoxManager, never()).removeInfoBox(any());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		verify(infoBoxManager).removeInfoBox(shown.getValue());
		verify(infoBoxManager, times(1)).addInfoBox(any());
	}

	private static final ApiRaidGroups.Member ME = Fixtures.raider("1", "Main One", "range");
	private static final ApiRaidGroups.Member MATE = Fixtures.raider("2", "Team Mate", "nfrz");
	private static final ApiRaidGroups.Member THIRD = Fixtures.raider("3", "Third One", "melee");
	/** A group for four that Team Mate leads alone. */
	private static final ApiRaidGroups.Group THEIRS = Fixtures.raidGroup("g1", 4, MATE);

	/** Logged in with the data downloaded and the first check of the raid groups answered with these. */
	private void logInWithGroups(ApiRaidGroups.Group... groups)
	{
		logInWithData();
		onGroupsChecked.accept(Fixtures.raidGroups(groups));
	}

	/** A minute later, the check of the raid groups that is then due is answered with these. */
	private void nextCheckFinds(ApiRaidGroups.Group... groups)
	{
		after(Duration.ofMinutes(1));
		onGroupsChecked.accept(Fixtures.raidGroups(groups));
	}

	private RaidBoard raidBoard()
	{
		return plugin.buildModel().getRaids();
	}

	@Test
	public void theRaidGroupsAreCheckedOnceTheDownloadIsInThenEveryMinuteWhileLoggedIn()
	{
		logIn();
		// not before the download has shown that the token is taken
		assertEquals(0, groupChecks);
		assertNull(plugin.buildModel().getRaids());

		onDownloaded.accept(DATA);
		assertEquals(1, groupChecks);
		verify(apiClient).fetchRaidGroups(eq(HttpUrl.parse("https://clan.example")), eq(new Credentials("secret-token", "Main One")), any(), any());
		assertEquals("Raid groups show here once downloaded.", raidBoard().getNote());

		onGroupsChecked.accept(Fixtures.raidGroups(THEIRS));
		assertNull(raidBoard().getNote());
		assertEquals("g1", raidBoard().getOpen().get(0).getId());

		after(Duration.ofSeconds(30));
		assertEquals(1, groupChecks);
		after(Duration.ofSeconds(30));
		assertEquals(2, groupChecks);
		// not again while that one is unanswered
		after(Duration.ofMinutes(1));
		assertEquals(2, groupChecks);

		setGameState(GameState.LOGIN_SCREEN);
		after(Duration.ofMinutes(5));
		assertEquals(2, groupChecks);
		// the downloads keep their own pace
		assertEquals(1, downloads);
	}

	@Test
	public void whileTheClanHasTheRaidFinderOffNothingShowsAndItIsAskedOncePerDownloadInterval()
	{
		logInWithData();
		onGroupsChecked.accept(null);

		assertNull(plugin.buildModel().getRaids());
		after(Duration.ofMinutes(29));
		assertEquals(1, groupChecks);
		after(Duration.ofMinutes(1));
		assertEquals(2, groupChecks);

		onGroupsChecked.accept(Fixtures.raidGroups());
		assertTrue(raidBoard().getOpen().isEmpty());
		after(Duration.ofMinutes(1));
		assertEquals(3, groupChecks);
	}

	@Test
	public void aFailedCheckOfTheRaidGroupsWaitsAMinuteThenTwoAndKeepsWhatWasShown()
	{
		logInWithGroups(THEIRS);

		after(Duration.ofMinutes(1));
		onGroupsCheckFailed.accept(SyncFailure.NETWORK);
		assertEquals("g1", raidBoard().getOpen().get(0).getId());
		after(Duration.ofSeconds(50));
		assertEquals(2, groupChecks);
		after(Duration.ofSeconds(10));
		assertEquals(3, groupChecks);

		onGroupsCheckFailed.accept(SyncFailure.SERVER_ERROR);
		after(Duration.ofMinutes(1));
		assertEquals(3, groupChecks);
		after(Duration.ofMinutes(1));
		assertEquals(4, groupChecks);

		// and no longer than that, so the leader of a group is not silent for long once the API is back
		onGroupsCheckFailed.accept(SyncFailure.SERVER_ERROR);
		after(Duration.ofMinutes(2));
		assertEquals(5, groupChecks);

		// back to once a minute after one that worked
		onGroupsChecked.accept(Fixtures.raidGroups());
		after(Duration.ofMinutes(1));
		assertEquals(6, groupChecks);
	}

	@Test
	public void aTokenRejectedWhileCheckingTheRaidGroupsDropsTheDataLikeAnyOtherRejection()
	{
		logInWithGroups(THEIRS);

		after(Duration.ofMinutes(1));
		onGroupsCheckFailed.accept(SyncFailure.UNAUTHORIZED);

		var model = plugin.buildModel();
		assertNull(model.getOverview());
		assertNull(model.getRaids());
		assertTrue(model.getNotice(), model.getNotice().startsWith("Token rejected."));
		after(Duration.ofHours(1));
		assertEquals(2, groupChecks);
		assertEquals(1, downloads);
	}

	@Test
	public void loggingOutDropsTheGroupsAndTheNextLoginChecksAtOnce()
	{
		logInWithGroups(THEIRS);
		after(Duration.ofMinutes(1));
		var unanswered = onGroupsChecked;

		setGameState(GameState.LOGIN_SCREEN);
		assertEquals("Log in to see raid groups.", raidBoard().getNote());
		// an answer that arrives after logging out is not shown either
		unanswered.accept(Fixtures.raidGroups(THEIRS));
		assertEquals("Log in to see raid groups.", raidBoard().getNote());

		now = now.plus(Duration.ofSeconds(5));
		logIn();
		assertEquals(3, groupChecks);
	}

	@Test
	public void aLoginOnAnotherAccountChecksTheGroupsAsSoonAsItsDownloadIsIn()
	{
		logInWithGroups(THEIRS);
		nextCheckFinds(THEIRS);
		assertEquals(2, groupChecks);

		setGameState(GameState.LOGIN_SCREEN);
		when(account.getName()).thenReturn("Alt One");
		now = now.plus(Duration.ofSeconds(5));
		logIn();
		assertEquals(2, downloads);
		assertEquals(2, groupChecks);
		onDownloaded.accept(DATA);

		// without waiting out the minute since the first account's last check
		assertEquals(3, groupChecks);
	}

	@Test
	public void aGroupWithRoomIsAnnouncedOnceIncludingOnesOpenAtLogin()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		var full = Fixtures.raidGroup("g2", 2, THIRD, Fixtures.raider("4", "Fourth One", "any"));

		logInWithGroups(THEIRS, full);

		var message = onlyChatMessage();
		assertTrue(message, message.contains("Sanguine raid group: ") && message.contains("Theatre Of Blood") && message.contains(", 3 spots left, started by Team Mate."));

		nextCheckFinds(THEIRS, full, Fixtures.raidGroup("g3", 3, THIRD));
		assertEquals(2, chatMessages().size());
		// a group first seen full is announced when a spot in it opens
		nextCheckFinds(Fixtures.raidGroup("g2", 2, THIRD));
		assertEquals(3, chatMessages().size());
		// and not again when it fills and then has room
		nextCheckFinds(full);
		nextCheckFinds(Fixtures.raidGroup("g2", 2, THIRD));
		nextCheckFinds();
		assertEquals(3, chatMessages().size());
	}

	@Test
	public void aGroupsIntensityIsSaidWithItWhenItsLeaderGaveOne()
	{
		when(config.raidGroupNotice()).thenReturn(true);

		logInWithGroups(Fixtures.with(THEIRS, "intensity", new ApiRaidGroups.Intensity("learner", "Learner")));

		assertTrue(onlyChatMessage(), onlyChatMessage().contains(", learner, 3 spots left, started by Team Mate."));
		assertEquals(Arrays.asList("Learner", "Split"), raidBoard().getOpen().get(0).getTags());
	}

	@Test
	public void manyGroupsOpenAtLoginTakeOneChatLine()
	{
		when(config.raidGroupNotice()).thenReturn(true);

		logInWithGroups(THEIRS, Fixtures.raidGroup("g2", 4, THIRD), Fixtures.raidGroup("g3", 4, Fixtures.raider("4", "Fourth One", "any")));

		assertTrue(onlyChatMessage(), onlyChatMessage().contains("Sanguine raid groups: ") && onlyChatMessage().contains("3 new") && onlyChatMessage().contains(" in the side panel."));
	}

	@Test
	public void raidGroupsAreNotAnnouncedWhenTurnedOffNorAgainOnceTurnedOnNorWhileInAGroup()
	{
		logInWithGroups(THEIRS);
		when(config.raidGroupNotice()).thenReturn(true);
		nextCheckFinds(THEIRS);
		verify(chatMessageManager, never()).queue(any());

		// in a group of their own, another one opening is not for them, now or once they have left
		var own = Fixtures.raidGroup("g2", 4, THIRD, ME);
		nextCheckFinds(THEIRS, own);
		nextCheckFinds(THEIRS, own, Fixtures.raidGroup("g3", 4, Fixtures.raider("4", "Fourth One", "any")));
		plugin.raidGroupPressed(RaidGroupRequest.leave("g2"));
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.DONE));
		onGroupsChecked.accept(Fixtures.raidGroups(THEIRS, Fixtures.raidGroup("g2", 4, THIRD), Fixtures.raidGroup("g3", 4, Fixtures.raider("4", "Fourth One", "any"))));

		verify(chatMessageManager, never()).queue(any());
	}

	@Test
	public void inTheirOwnGroupTheMemberIsToldWhoJoinedOrLeftAndWhenItCloses()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(Fixtures.raidGroup("g1", 3, ME));
		// the member's own group is not announced to them
		verify(chatMessageManager, never()).queue(any());

		nextCheckFinds(Fixtures.raidGroup("g1", 3, ME, MATE));
		nextCheckFinds(Fixtures.raidGroup("g1", 3, ME, MATE, THIRD));
		nextCheckFinds(Fixtures.raidGroup("g1", 3, ME, THIRD));
		nextCheckFinds();
		nextCheckFinds();

		var said = chatMessages();
		assertEquals(4, said.size());
		assertTrue(said.get(0), said.get(0).contains("Team Mate") && said.get(0).contains(" joined, 1 spot left."));
		assertTrue(said.get(1), said.get(1).contains("Third One") && said.get(1).contains(" joined, the group is full."));
		assertTrue(said.get(2), said.get(2).contains("Team Mate") && said.get(2).contains(" left, 1 spot left."));
		assertTrue(said.get(3), said.get(3).contains("Theatre Of Blood") && said.get(3).contains(" closed."));
	}

	@Test
	public void whoJoinedOrLeftAGroupInItsRaidIsToldWithoutTheRoomNobodyCanTake()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(Fixtures.raidGroup("g1", 4, MATE, ME));

		// Third One joined and the leader went inside between two checks
		nextCheckFinds(Fixtures.with(Fixtures.raidGroup("g1", 4, MATE, ME, THIRD), "inRaid", true, "openRoles", List.of()));
		nextCheckFinds(Fixtures.with(Fixtures.raidGroup("g1", 4, MATE, ME), "inRaid", true, "openRoles", List.of()));

		var said = chatMessages();
		assertEquals(2, said.size());
		assertTrue(said.get(0), said.get(0).contains("Third One") && said.get(0).contains(" joined."));
		assertTrue(said.get(1), said.get(1).contains("Third One") && said.get(1).contains(" left."));
	}

	@Test
	public void joiningSendsOneRequestForTheMembersOwnIdAndShowsTheGroupItIsAnsweredWith()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(THEIRS);
		assertTrue(raidBoard().isFree());

		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		// a second press before the answer sends nothing
		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));

		assertEquals(Arrays.asList(RaidGroupRequest.join("g1", "range")), groupChanges);
		verify(apiClient).changeRaidGroup(eq(HttpUrl.parse("https://clan.example")), eq(new Credentials("secret-token", "Main One")), eq("1"), any(), any());
		assertEquals("sending...", raidBoard().getUnavailable());

		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g1", 4, MATE, ME), null));

		assertEquals("g1", raidBoard().getMine().getId());
		assertNull(raidBoard().getUnavailable());
		assertFalse(raidBoard().isFree());
		// the groups are checked again without waiting for the minute, and the member's own change is not said in chat
		assertEquals(2, groupChecks);
		onGroupsChecked.accept(Fixtures.raidGroups(Fixtures.raidGroup("g1", 4, MATE, ME)));
		assertEquals(1, chatMessages().size());
	}

	@Test
	public void startingAGroupShowsItAndLeavingItAsItsLeaderTakesItAway()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups();

		var started = RaidGroupRequest.start("theatre_of_blood", 4, null, null, true, null, "range");
		plugin.raidGroupPressed(started);
		assertEquals(Arrays.asList(started), groupChanges);
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g9", 4, ME), null));
		assertTrue(raidBoard().getMine().isLed());
		// their own group is never announced to them, so they are told it went out
		var said = onlyChatMessage();
		assertTrue(said, said.contains("Theatre Of Blood") && said.contains(" opened, clan notified."));

		onGroupsChecked.accept(Fixtures.raidGroups(Fixtures.raidGroup("g9", 4, ME)));
		plugin.raidGroupPressed(RaidGroupRequest.leave("g9"));
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.DONE));

		assertNull(raidBoard().getMine());
		assertTrue(raidBoard().isFree());
		assertEquals(3, groupChecks);
	}

	@Test
	public void aGroupShowsTheWorldOfALeaderWhoIsInTheClanChat()
	{
		logInWithGroups(THEIRS);
		assertEquals(Arrays.asList("Split"), raidBoard().getOpen().get(0).getTags());

		clanChat(inChat("Team Mate", ClanRank.OWNER));

		assertEquals(Arrays.asList("Split", "W330"), raidBoard().getOpen().get(0).getTags());
	}

	@Test
	public void theGroupLastStartedIsKeptForTheNextOneToOpenOn() throws Exception
	{
		logInWithGroups();
		assertNull(raidBoard().getLastStart());
		var started = RaidGroupRequest.start("the_fractured_archive", 5, "right", null, false, "chill", "freeze");

		plugin.raidGroupPressed(started);
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g9", 5, ME), null));
		// with the chat notice off, starting says nothing
		assertTrue(chatMessages().isEmpty());
		var kept = ArgumentCaptor.forClass(String.class);
		verify(config).lastRaidGroup(kept.capture());
		when(config.lastRaidGroup()).thenReturn(kept.getValue());
		var board = raidBoard();

		assertEquals(started, board.getLastStart());
		var raids = board.getRaids();
		var intensities = board.getIntensities();
		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(started, new SanguineClanPanel.StartForm(raids, intensities, started).request());
			// without one, and for a raid the finder no longer takes, the usual choices
			var usual = RaidGroupRequest.start("theatre_of_blood", 4, null, null, true, null, "any");
			assertEquals(usual, new SanguineClanPanel.StartForm(raids, intensities, null).request());
			assertEquals(usual, new SanguineClanPanel.StartForm(raids, intensities, RaidGroupRequest.start("gone_raid", 3, null, null, false, null, null)).request());
			// a choice the raid no longer has is left at the usual, and the rest are kept
			var chambers = new SanguineClanPanel.StartForm(raids, intensities, RaidGroupRequest.start("chambers_of_xeric", 40, "left", 350, false, null, "melee"));
			assertEquals(RaidGroupRequest.start("chambers_of_xeric", null, null, null, false, null, null), chambers.request());
			// a raid level is kept within what its raid is run at, and otherwise starts at the lowest
			var expert = RaidGroupRequest.start("tombs_of_amascut_expert", 4, null, 350, true, null, null);
			var tombs = new SanguineClanPanel.StartForm(raids, intensities, expert);
			assertEquals(expert, tombs.request());
			assertEquals(Integer.valueOf(300), new SanguineClanPanel.StartForm(raids, intensities, RaidGroupRequest.start("tombs_of_amascut_expert", 4, null, 150, true, null, null)).request().getLevel());
			// a route with no named roles starts with no role and shows no role choice
			var bmx = new SanguineClanPanel.StartForm(raids, intensities, RaidGroupRequest.start("the_fractured_archive", 5, "bmx", null, true, null, "none"));
			assertEquals(RaidGroupRequest.start("the_fractured_archive", 5, "bmx", null, true, null, "none"), bmx.request());
			// only what the raid has is asked: the raid, team size and loot, then the role, route or raid level it has
			assertEquals(Arrays.asList(10, 8, 10, 10), Stream.of(new SanguineClanPanel.StartForm(raids, intensities, null), chambers, tombs, bmx)
				.map(form -> form.fields().getComponentCount()).collect(Collectors.toList()));
		});

		// a setting that cannot be read is as good as none
		when(config.lastRaidGroup()).thenReturn("{not json");
		assertNull(raidBoard().getLastStart());
	}

	private static VarbitChanged partyStatus(int varbitId, int value)
	{
		var changed = new VarbitChanged();
		changed.setVarbitId(varbitId);
		changed.setValue(value);
		return changed;
	}

	@Test
	public void theGroupTheMemberLeadsClosesToJoinsWhenItsRaidBegins()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(Fixtures.raidGroup("g9", 4, ME, MATE));

		// in the party but still outside, then inside another raid
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 1));
		plugin.onChatMessage(gameMessage("You enter the Tombs of Amascut (Expert Mode)..."));
		assertTrue(groupChanges.isEmpty());

		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));
		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9")), groupChanges);
		var inRaid = Fixtures.with(Fixtures.raidGroup("g9", 4, ME, MATE), "inRaid", true, "openRoles", List.of());
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, inRaid, null));

		assertTrue(raidBoard().getMine().isInRaid());
		var said = onlyChatMessage();
		assertTrue(said, said.contains("Theatre Of Blood") && said.contains(" is in raid, joins closed."));

		// a status that changes while inside is no new raid
		onGroupsChecked.accept(Fixtures.raidGroups(inRaid));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 3));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));
		assertEquals(1, groupChanges.size());

		// the team's next raid moves the group's closing time on, and is not said in chat
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 1));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, inRaid, null));

		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9"), RaidGroupRequest.raidBegan("g9")), groupChanges);
		assertEquals(1, chatMessages().size());
	}

	@Test
	public void aRaidThatBeginsWhileNothingCanBeSentClosesItsGroupOnceSomethingCan()
	{
		logInWithGroups(Fixtures.raidGroup("g9", 4, ME, MATE));

		// between scenes, as on the way into a raid
		setGameState(GameState.LOADING);
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));
		assertTrue(groupChanges.isEmpty());
		setGameState(GameState.LOGGED_IN);
		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9")), groupChanges);
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g9", 4, ME, MATE), null));
		onGroupsChecked.accept(Fixtures.raidGroups(Fixtures.raidGroup("g9", 4, ME, MATE)));

		// while another change is on its way
		plugin.raidGroupPressed(RaidGroupRequest.remove("g9", "2"));
		plugin.onChatMessage(gameMessage("The raid has begun!"));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 1));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));
		assertEquals(2, groupChanges.size());
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.DONE));

		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9"), RaidGroupRequest.remove("g9", "2"), RaidGroupRequest.raidBegan("g9")), groupChanges);

		// and not after a logout, which is the end of that raid for them
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.DONE));
		setGameState(GameState.LOADING);
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 1));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));
		setGameState(GameState.LOGIN_SCREEN);
		setGameState(GameState.LOGGED_IN);
		onGroupsChecked.accept(Fixtures.raidGroups(Fixtures.raidGroup("g9", 4, ME, MATE)));

		assertEquals(3, groupChanges.size());
	}

	@Test
	public void aGroupInItsRaidIsOffTheListAndNewsAgainWhenItsLeaderReopensIt()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(THEIRS);

		nextCheckFinds(Fixtures.with(THEIRS, "inRaid", true, "openRoles", List.of()));
		assertTrue(raidBoard().getOpen().isEmpty());
		nextCheckFinds(THEIRS);

		assertEquals("g1", raidBoard().getOpen().get(0).getId());
		assertEquals(2, chatMessages().size());
	}

	@Test
	public void aMemberTheLeaderRemovedIsToldTheyAreNoLongerInTheGroup()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(Fixtures.raidGroup("g1", 4, MATE, ME));

		nextCheckFinds(THEIRS);

		var said = chatMessages();
		assertTrue(said.get(0), said.get(0).contains("you're no longer in the ") && said.get(0).contains("Theatre Of Blood") && said.get(0).contains(" group."));
		assertTrue(raidBoard().isFree());
	}

	@Test
	public void removingSomeoneKeepsTheGroupShownUntilTheCheckThatFollows()
	{
		logInWithGroups(Fixtures.raidGroup("g9", 4, ME, MATE));

		plugin.raidGroupPressed(RaidGroupRequest.remove("g9", "2"));
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.DONE));

		assertEquals(Arrays.asList(RaidGroupRequest.remove("g9", "2")), groupChanges);
		assertEquals("g9", raidBoard().getMine().getId());
	}

	@Test
	public void aTombsOfAmascutGroupClosesWhenItsLeaderEntersTheTombs()
	{
		logInWithGroups(Fixtures.with(Fixtures.raidGroup("g9", 4, Fixtures.raider("1", "Main One", null)),
			"raid", "Tombs of Amascut (Expert Mode)", "metric", "tombs_of_amascut_expert", "openRoles", List.of()));

		// its party status is 1 at the board and inside alike
		plugin.onVarbitChanged(partyStatus(VarbitID.TOA_CLIENT_PARTYSTATUS, 1));
		plugin.onVarbitChanged(partyStatus(VarbitID.TOA_CLIENT_PARTYSTATUS, 2));
		assertTrue(groupChanges.isEmpty());

		plugin.onChatMessage(gameMessage("You enter the Tombs of Amascut (Expert Mode)..."));
		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9")), groupChanges);
	}

	@Test
	public void aFracturedArchiveGroupClosesWhenItsLeaderEntersTheArchive()
	{
		logInWithGroups(Fixtures.with(Fixtures.raidGroup("g9", 5, Fixtures.raider("1", "Main One", null)),
			"raid", "The Fractured Archive", "metric", "the_fractured_archive", "openRoles", List.of()));

		// its party status is 1 in the lobby and inside alike
		plugin.onVarbitChanged(partyStatus(VarbitID.TFA_CLIENT_PARTYSTATUS, 1));
		plugin.onVarbitChanged(partyStatus(VarbitID.TFA_CLIENT_PARTYSTATUS, 2));
		assertTrue(groupChanges.isEmpty());

		plugin.onChatMessage(gameMessage("You enter the Archive..."));
		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9")), groupChanges);
	}

	@Test
	public void aGroupTheMemberOnlyJoinedStaysOpenWhenTheyGoInside()
	{
		logInWithGroups(Fixtures.raidGroup("g1", 4, MATE, ME));

		plugin.onVarbitChanged(partyStatus(VarbitID.TOB_CLIENT_PARTYSTATUS, 2));

		assertTrue(groupChanges.isEmpty());
	}

	@Test
	public void aChambersGroupClosesWhenTheRaidBeginsForThoseInside()
	{
		logInWithGroups(Fixtures.with(Fixtures.raidGroup("g9", 4, Fixtures.raider("1", "Main One", null)),
			"raid", "Chambers Of Xeric", "metric", "chambers_of_xeric_challenge_mode", "openRoles", List.of()));

		// heard in the raid's chat channel from outside it
		beginChambers();
		assertTrue(groupChanges.isEmpty());

		when(client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON)).thenReturn(1);
		beginChambers();
		assertEquals(Arrays.asList(RaidGroupRequest.raidBegan("g9")), groupChanges);
	}

	@Test
	public void aRefusedChangeSaysWhyThroughTheCheckThatFollowsItAndNoLonger()
	{
		logInWithGroups(THEIRS);

		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.REFUSED, null, "That group is full"));

		assertEquals("That group is full.", raidBoard().getNotice());
		assertNull(raidBoard().getUnavailable());
		// what was shown was out of date
		assertEquals(2, groupChecks);
		var full = Fixtures.raidGroup("g1", 2, MATE, THIRD);
		onGroupsChecked.accept(Fixtures.raidGroups(full));
		assertEquals("That group is full.", raidBoard().getNotice());
		assertTrue(raidBoard().getOpen().isEmpty());

		nextCheckFinds(full);
		assertNull(raidBoard().getNotice());
	}

	@Test
	public void aChangeThatGotNoAnswerSaysSoAndChecksAgain()
	{
		logInWithGroups(THEIRS);

		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN));

		assertEquals("No answer from the clan API. Your group may or may not have changed.", raidBoard().getNotice());
		assertEquals(2, groupChecks);
	}

	@Test
	public void aCheckAnsweredFromBeforeTheMembersChangeIsNotShownOverIt()
	{
		logInWithGroups(THEIRS);
		after(Duration.ofMinutes(1));
		var asked = onGroupsChecked;

		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g1", 4, MATE, ME), null));
		asked.accept(Fixtures.raidGroups(THEIRS));

		assertEquals("g1", raidBoard().getMine().getId());
		// and it is asked again
		assertEquals(3, groupChecks);
	}

	@Test
	public void aCheckAnsweredWhileTheMemberIsChangingAGroupIsNotShownEither()
	{
		when(config.raidGroupNotice()).thenReturn(true);
		logInWithGroups(Fixtures.raidGroup("g1", 3, ME, MATE));
		after(Duration.ofMinutes(1));

		// the API has closed the group, and the check is answered before the change is
		plugin.raidGroupPressed(RaidGroupRequest.leave("g1"));
		onGroupsChecked.accept(Fixtures.raidGroups());

		// so their own closing of it is not told to them as news
		verify(chatMessageManager, never()).queue(any());
		assertEquals("g1", raidBoard().getMine().getId());
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.DONE));
		assertNull(raidBoard().getMine());
		assertEquals(3, groupChecks);
	}

	@Test
	public void aCheckAnsweredBetweenScenesIsAskedForAgain()
	{
		logInWithGroups();
		after(Duration.ofMinutes(1));
		assertEquals(2, groupChecks);

		setGameState(GameState.LOADING);
		onGroupsChecked.accept(Fixtures.raidGroups(THEIRS));
		setGameState(GameState.LOGGED_IN);

		assertEquals(3, groupChecks);
		onGroupsChecked.accept(Fixtures.raidGroups(THEIRS));
		assertEquals("g1", raidBoard().getOpen().get(0).getId());
	}

	@Test
	public void aSlayerAnswerAfterACheckHadTheTokenRejectedChangesNothing()
	{
		logInToSlayer(null);
		press(false);

		onGroupsCheckFailed.accept(SyncFailure.UNAUTHORIZED);
		onTaskAnswered.accept(new TaskRoll(TaskRoll.Outcome.ROLLED, Fixtures.slayer(Fixtures.task("Vorkath")), null));

		var model = plugin.buildModel();
		assertNull(model.getOverview());
		assertTrue(model.getNotice(), model.getNotice().startsWith("Token rejected."));
		assertFalse(model.isTaskBusy());
	}

	@Test
	public void noCheckStartsWhileAChangeIsBeingMade()
	{
		logInWithGroups(THEIRS);

		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		after(Duration.ofMinutes(1));

		assertEquals(1, groupChecks);
	}

	@Test
	public void aTokenRejectedWhileChangingAGroupDropsTheDataLikeAnyOtherRejection()
	{
		logInWithGroups(THEIRS);

		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		onGroupChanged.accept(RaidGroupChange.of(RaidGroupChange.Outcome.UNAUTHORIZED));

		assertNull(plugin.buildModel().getOverview());
		assertTrue(plugin.buildModel().getNotice(), plugin.buildModel().getNotice().startsWith("Token rejected."));
		assertEquals(1, groupChecks);
	}

	@Test
	public void anAnswerAboutAGroupForDataSinceDroppedIsIgnored()
	{
		logInWithGroups(THEIRS);
		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		var answer = onGroupChanged;

		// the token is rejected by the download that was due
		after(Duration.ofMinutes(30));
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);
		answer.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g1", 4, MATE, ME), null));

		assertNull(plugin.buildModel().getRaids());
		assertEquals(1, groupChecks);
	}

	@Test
	public void noGroupIsChangedWithATokenThatBelongsToNoMemberOrWhileLoggedOutOrBeforeTheGroupsAreIn()
	{
		logIn();
		onDownloaded.accept(new MemberData(Fixtures.me(null), Collections.emptyList(), null, false, null, DATA.getRecords(), null, null, null, null, null));
		onGroupsChecked.accept(Fixtures.raidGroups(THEIRS));
		// such a token still sees the groups
		assertEquals("g1", raidBoard().getOpen().get(0).getId());
		assertFalse(raidBoard().isFree());
		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));

		// on an account that can join, once a download is allowed again
		when(account.getName()).thenReturn("Alt One");
		now = now.plus(Duration.ofMinutes(1));
		logIn();
		assertEquals(2, downloads);
		onDownloaded.accept(DATA);
		assertEquals(2, groupChecks);
		// the groups are not in yet
		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		onGroupsChecked.accept(Fixtures.raidGroups(THEIRS));
		assertTrue(raidBoard().isFree());
		setGameState(GameState.LOGIN_SCREEN);
		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));

		assertTrue(groupChanges.isEmpty());
	}

	private static JButton buttonWith(Container container, String text)
	{
		return Arrays.stream(container.getComponents())
			.map(child -> child instanceof JButton && text.equals(((JButton) child).getText()) ? (JButton) child
				: child instanceof Container ? buttonWith((Container) child, text) : null)
			.filter(Objects::nonNull)
			.findFirst()
			.orElse(null);
	}

	@Test
	public void aRoleFollowsTheNameWhereTheTwoDoNotFitOneRow() throws Exception
	{
		logInWithGroups(Fixtures.raidGroup("g1", 5, Fixtures.raider("2", "Twelve Chars", "spellbook")));
		var model = plugin.buildModel();

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, change -> { }, title -> { }, () -> { }, spriteManager);
			panel.setModel(model);
			var tab = (MaterialTab) labelWith(panel, "Raids 1");
			((MaterialTabGroup) tab.getParent()).select(tab);
			assertTrue(labelWith(panel, "Twelve Chars").getText()
				.matches("<html>Twelve Chars <font[^>]+>Standard.spellbook</font><font[^>]+>, </font><font[^>]+>leader</font>.*"));
		});
	}

	@Test
	public void theRaidGroupsDrawOnATabOfTheirOwnUnderTheirRaidsWithAButtonForEachWayIn() throws Exception
	{
		var noRoles = Fixtures.with(Fixtures.raidGroup("g2", 3, Fixtures.raider("3", "Third One", null)), "raid", "Chambers Of Xeric", "metric", "chambers_of_xeric", "openRoles", List.of());
		logInWithGroups(Fixtures.with(THEIRS, "openRoles", Fixtures.raidRoles("range", "any")), noRoles);
		var open = plugin.buildModel();
		when(config.collapsedSections()).thenReturn("Raids: Theatre Of Blood");
		var shut = plugin.buildModel();
		when(config.collapsedSections()).thenReturn("");
		plugin.raidGroupPressed(RaidGroupRequest.join("g1", "range"));
		var sending = plugin.buildModel();
		onGroupChanged.accept(new RaidGroupChange(RaidGroupChange.Outcome.DONE, Fixtures.raidGroup("g1", 4, MATE, ME), null));
		var joined = plugin.buildModel();
		var pressed = new ArrayList<RaidGroupRequest>();

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, pressed::add, title -> { }, () -> { }, spriteManager);
			panel.setModel(open);
			// the tab says how many there are, and they are not on the Clan tab
			assertNull(labelWith(panel, "Team Mate"));
			var tab = (MaterialTab) labelWith(panel, "Raids 2");
			((MaterialTabGroup) tab.getParent()).select(tab);
			assertNotNull(labelWith(panel, "Theatre Of Blood (1)"));
			assertNotNull(labelWith(panel, "Chambers Of Xeric (1)"));
			// the leader's mark follows the name in its own tone, and the role stands apart on the same row
			var name = labelWith(panel, "Team Mate");
			assertTrue(name.getText().matches("<html>Team Mate <font[^>]+>leader</font>.*"));
			assertEquals("North freeze", labelWith(name.getParent(), "North").getText());
			// what the team agreed is in tags, not a sentence
			assertTrue(labelWith(panel, "Split").getText().matches("<html><span[^>]+>&nbsp;Split&nbsp;</span></html>"));
			assertNotNull(labelWith(panel, "Join as"));
			assertNull(buttonWith(panel, "North freeze"));
			assertNull(labelWith(panel, "You're in this group"));
			buttonWith(panel, "Range").doClick();
			buttonWith(panel, "Any role").doClick();
			// a raid without roles has the one button
			buttonWith(panel, "Join").doClick();
			assertTrue(buttonWith(panel, "Start a group").isEnabled());

			panel.setModel(sending);
			assertFalse(buttonWith(panel, "Range").isEnabled());
			assertFalse(buttonWith(panel, "Join (sending...)").isEnabled());
			assertFalse(buttonWith(panel, "Start a group (sending...)").isEnabled());

			// in a group there is none to join or start, only theirs to leave
			panel.setModel(joined);
			assertNotNull(labelWith(panel, "You're in this group"));
			assertNull(buttonWith(panel, "Join"));
			assertNull(buttonWith(panel, "Start a group"));
			buttonWith(panel, "Leave").doClick();

			// a raid's section shuts under its heading, and the other raid's stays open
			panel.setModel(shut);
			assertNotNull(labelWith(panel, "Theatre Of Blood (1)"));
			assertNull(buttonWith(panel, "Range"));
			assertNotNull(buttonWith(panel, "Join"));

			// with the raid finder off the tab goes, and the Clan tab shows in its place
			panel.setModel(PanelModel.builder().build());
			assertNull(tab.getParent());
			assertNull(labelWith(panel, "Chambers Of Xeric (1)"));
			assertNotNull(labelWith(panel, "show here once downloaded"));
		});

		assertEquals(Arrays.asList(RaidGroupRequest.join("g1", "range"), RaidGroupRequest.join("g1", "any"), RaidGroupRequest.join("g2", null),
			RaidGroupRequest.leave("g1")), pressed);
	}

	@Test
	public void aGroupWithOneWayInHasTheOneJoinButtonWhichSendsThatRole() throws Exception
	{
		// the route's freezer is found, so the rest of the team joins with no role
		logInWithGroups(Fixtures.with(Fixtures.raidGroup("g3", 5, Fixtures.raider("2", "Team Mate", "freeze")),
			"raid", "The Fractured Archive", "metric", "the_fractured_archive", "route", Fixtures.rightRoute(), "openRoles", Fixtures.raidRoles("none")));
		var model = plugin.buildModel();
		var pressed = new ArrayList<RaidGroupRequest>();

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, pressed::add, title -> { }, () -> { }, spriteManager);
			panel.setModel(model);
			var tab = (MaterialTab) labelWith(panel, "Raids 1");
			((MaterialTabGroup) tab.getParent()).select(tab);
			assertNull(labelWith(panel, "Join as"));
			assertNull(buttonWith(panel, "No role"));
			buttonWith(panel, "Join").doClick();
		});

		assertEquals(List.of(RaidGroupRequest.join("g3", "none")), pressed);
	}

	@Test
	public void theLeaderCanRemoveSomeoneAndCloseTheirGroupAndReopenItOnceItIsInItsRaid() throws Exception
	{
		logInWithGroups(Fixtures.raidGroup("g9", 4, ME, MATE));
		var led = plugin.buildModel();
		nextCheckFinds(Fixtures.with(Fixtures.raidGroup("g9", 4, ME, MATE), "inRaid", true, "openRoles", List.of()));
		var ledInRaid = plugin.buildModel();
		nextCheckFinds(Fixtures.with(Fixtures.raidGroup("g9", 4, MATE, ME), "inRaid", true, "openRoles", List.of()));
		var joinedInRaid = plugin.buildModel();
		var pressed = new ArrayList<RaidGroupRequest>();

		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new SanguineClanPanel(() -> { }, name -> { }, action -> { }, order -> { }, pressed::add, title -> { }, () -> { }, spriteManager);
			panel.setModel(led);
			var tab = (MaterialTab) labelWith(panel, "Raids 1");
			((MaterialTabGroup) tab.getParent()).select(tab);
			// the other two ask first, so they are only looked for
			assertNotNull(buttonWith(panel, "Remove a member"));
			assertNotNull(buttonWith(panel, "Close group"));
			assertNull(buttonWith(panel, "Reopen"));

			panel.setModel(ledInRaid);
			buttonWith(panel, "Reopen").doClick();

			// someone who only joined can leave, and nothing else
			panel.setModel(joinedInRaid);
			assertNull(buttonWith(panel, "Reopen"));
			assertNull(buttonWith(panel, "Remove a member"));
			assertNotNull(buttonWith(panel, "Leave"));
		});

		assertEquals(List.of(RaidGroupRequest.reopen("g9")), pressed);
	}
}
