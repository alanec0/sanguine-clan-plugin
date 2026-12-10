package com.sanguine;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import static com.sanguine.Fixtures.NOW;
import com.sanguine.api.ApiTask;
import com.sanguine.api.ClanApiClient;
import com.sanguine.api.Credentials;
import com.sanguine.api.MemberData;
import com.sanguine.api.SyncFailure;
import com.sanguine.api.TaskRoll;
import java.awt.image.BufferedImage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ClientToolbar;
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
	/** One member, Main One with the alt Alt_One; no bounty open and no slayer event running. */
	private static final MemberData DATA = Fixtures.download(null);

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

	private Instant now = NOW;
	private int downloads;
	private int downloadsStopped;
	private Consumer<MemberData> onDownloaded;
	private Consumer<SyncFailure> onDownloadFailed;
	private int taskRequests;
	private Consumer<TaskRoll> onTaskAnswered;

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

		when(clock.instant()).thenAnswer(call -> now);
		when(clock.getZone()).thenReturn(ZoneOffset.UTC);

		when(config.syncEnabled()).thenReturn(true);
		when(config.apiUrl()).thenReturn("https://clan.example");
		when(config.apiToken()).thenReturn("secret-token");
		when(config.refreshMinutes()).thenReturn(30);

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
	public void turningTheConnectionOffEndsTheDownloadInFlightAndForgetsWhatWasDownloaded()
	{
		logInWithData();
		after(Duration.ofMinutes(30));
		assertEquals(2, downloads);
		var inFlight = onDownloaded;

		when(config.syncEnabled()).thenReturn(false);
		changeSetting("syncEnabled");

		assertEquals(1, downloadsStopped);
		assertNull(plugin.buildModel().getOverview());
		// an answer that was already on its way is not shown either
		inFlight.accept(DATA);
		assertNull(plugin.buildModel().getOverview());
	}

	@Test
	public void withDownloadingTurnedOffNothingIsRequestedAndThePanelSaysSo()
	{
		when(config.syncEnabled()).thenReturn(false);

		logIn();
		plugin.refreshPressed();

		assertEquals(0, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("turned off"));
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
		assertTrue(plugin.buildModel().getNotice().contains("Could not reach"));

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
		assertTrue(plugin.buildModel().getNotice().contains("rejected the token"));

		changeSetting("apiToken");
		assertEquals(2, downloads);
	}

	@Test
	public void aRejectedTokenAlsoDropsWhatWasDownloadedWithIt()
	{
		logInWithData();
		assertNotNull(plugin.buildModel().getOverview());

		after(Duration.ofMinutes(30));
		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);

		var model = plugin.buildModel();
		assertNull(model.getDataLine());
		assertNull(model.getOverview());
		assertTrue(model.getNotice().contains("rejected the token"));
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
		onDownloadFailed.accept(SyncFailure.SERVER_ERROR);

		assertNotNull(plugin.buildModel().getOverview());
		assertTrue(plugin.buildModel().getNotice().contains("returned an error"));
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
		assertNotNull(plugin.buildModel().getDataLine());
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
		assertFalse(String.valueOf(plugin.buildModel().getNotice()).contains("rejected the token"));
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
	public void aSlayerStandingThatCouldNotBeAskedForStaysAsItWasDownloadedBefore()
	{
		logIn();
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(Fixtures.task("Vorkath"))));

		after(Duration.ofMinutes(30));
		onDownloaded.accept(new MemberData(DATA.getMe(), Collections.emptyList(), null, true, null, DATA.getMembers()));

		assertEquals("Vorkath", plugin.buildModel().getOverview().getSlayerTask().getTitle());
	}

	@Test
	public void aSlayerStandingThatHasNeverBeenLoadedIsSaidToBeMissingNotAbsent()
	{
		logIn();
		onDownloaded.accept(new MemberData(DATA.getMe(), Collections.emptyList(), null, true, null, DATA.getMembers()));

		assertTrue(plugin.buildModel().getOverview().getSlayerNotes().get(0).contains("could not be loaded"));

		// and once the API says there is none, that is what is shown
		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		assertEquals(Collections.singletonList("No slayer event is running."), plugin.buildModel().getOverview().getSlayerNotes());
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
		assertEquals("Log in to the game to download from the clan API.", plugin.buildModel().getNotice());

		logIn();
		plugin.refreshPressed();
		assertEquals(1, downloads);
		assertEquals("Downloading clan data...", plugin.buildModel().getNotice());

		onDownloadFailed.accept(SyncFailure.UNAUTHORIZED);
		plugin.refreshPressed();
		// pressing too soon changes nothing, least of all the reason nothing is being downloaded
		assertEquals(1, downloads);
		assertTrue(plugin.buildModel().getNotice().contains("rejected the token"));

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

		changeSetting("bountyNotice");

		assertEquals(1, downloads);
		assertNotNull(plugin.buildModel().getDataLine());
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
		assertEquals("Alt of Main One", lookup.getSummary());
		assertEquals(Arrays.asList("Points: 250, clan points: 40", "Slayer tasks: 12"), lookup.getDetails());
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
	public void thePanelDrawsTheOverviewAndTheLookup() throws Exception
	{
		logIn();
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(Fixtures.task("Vorkath")),
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
		var entry = menuEntry(MenuAction.CC_OP, InterfaceID.ClansSidepanel.PLAYERLIST, "Add ignore");
		click(offerLookup(entry), entry);

		var model = plugin.buildModel();
		assertEquals("Vorkath", model.getOverview().getSlayerTask().getTitle());
		assertEquals("Zulrah", model.getOverview().getBounties().get(0).getTitle());
		assertNotNull(model.getLookup());

		// an exception while drawing fails the test here; on the real event thread it would only be logged
		assertNotNull(model.getOverview().getTaskAction());
		SwingUtilities.invokeAndWait(() -> new SanguineClanPanel(() -> { }, name -> { }, action -> { }, spriteManager).setModel(model));
	}

	/** Presses the button the panel is showing; when it shows none, one for a task as it would with nothing in hand. */
	private void press(boolean skip)
	{
		var overview = plugin.buildModel().getOverview();
		var shown = overview == null ? null : overview.getTaskAction();
		plugin.taskPressed(shown != null ? shown : new MemberOverview.TaskAction(skip, "Get a task", null, null));
	}

	/** Logged in, in the standing event with two skips: no task in hand, or one that is not free to replace yet. */
	private void logInToSlayer(String bossInHand)
	{
		logIn();
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(bossInHand == null ? null : Fixtures.task(bossInHand))));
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
		var later = Fixtures.task("Vorkath");
		later.setAssignedAt("2026-12-07T12:20:00.000Z");
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(later)));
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
		assertEquals("You still have a task. A new task is free from 16:00.", refused.getTaskNotice());
		// what was downloaded said there was no task, and it was wrong
		assertNull(refused.getOverview().getTaskAction());
		press(false);
		assertEquals(1, taskRequests);

		// that download is not waited an interval for, only the minute between any two
		after(Duration.ofMinutes(1));
		assertEquals(2, downloads);
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(Fixtures.task("Zulrah"))));

		var downloaded = plugin.buildModel();
		// the refusal is still there to explain the task that has appeared
		assertEquals(refused.getTaskNotice(), downloaded.getTaskNotice());
		assertEquals("Skip task", downloaded.getOverview().getTaskAction().getLabel());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(Fixtures.task("Zulrah"))));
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
		assertNull(plugin.buildModel().getOverview().getTaskAction());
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
		assertTrue(model.getNotice().contains("rejected the token"));
		after(Duration.ofHours(5));
		assertEquals(1, downloads);
	}

	@Test
	public void aTaskIsOnlyOfferedWhileLoggedInConnectedAndNotDownloading()
	{
		logInToSlayer(null);
		assertNotNull(plugin.buildModel().getOverview().getTaskAction());

		setGameState(GameState.LOGIN_SCREEN);
		assertNotNull(plugin.buildModel().getOverview());
		assertNull(plugin.buildModel().getOverview().getTaskAction());
		press(false);

		logIn();
		when(config.syncEnabled()).thenReturn(false);
		assertNull(plugin.buildModel().getOverview().getTaskAction());
		press(false);

		when(config.syncEnabled()).thenReturn(true);
		after(Duration.ofMinutes(30));
		// the download now on its way could be answered with the task as it was before
		assertEquals(2, downloads);
		assertNull(plugin.buildModel().getOverview().getTaskAction());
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

	@Test
	public void aTokenThatBelongsToNoMemberIsOfferedNoTaskAndAsksForNone()
	{
		logIn();
		onDownloaded.accept(new MemberData(Fixtures.me(null), Collections.emptyList(), null, false, null, DATA.getMembers()));

		assertNull(plugin.buildModel().getOverview().getTaskAction());
		press(false);

		assertEquals(0, taskRequests);
	}

	@Test
	public void eachBountyIsAnnouncedOnceIncludingOnesOpenAtLogin()
	{
		when(config.bountyNotice()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.download(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));

		var message = onlyChatMessage();
		assertTrue(message, message.contains("Zulrah") && message.contains(". 10 clan points. Open until claimed."));

		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.download(null,
			Fixtures.bounty("b2", Fixtures.task("Vorkath"), null), Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));

		verify(chatMessageManager, times(2)).queue(any());
	}

	@Test
	public void bountiesAreNotAnnouncedWhenTurnedOffNorAgainOnceTurnedOn()
	{
		logIn();
		onDownloaded.accept(Fixtures.download(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
		when(config.bountyNotice()).thenReturn(true);
		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.download(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));

		verify(chatMessageManager, never()).queue(any());
	}

	@Test
	public void aBountyThatIsNoLongerListedIsSaidToBeClosedOnce()
	{
		logIn();
		onDownloaded.accept(Fixtures.download(null, Fixtures.bounty("b1", Fixtures.task("Zulrah"), null)));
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
		logInWithData();
		assertEquals("Main One", plugin.buildModel().getAccountName());
		assertNull(plugin.buildModel().getRankIcon());

		// the game names the clan's members a moment after login
		var clan = mock(ClanSettings.class);
		var legend = new ClanTitle(9, "Legend");
		var sage = new ClanTitle(7, "Sage");
		var icon = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
		var altIcon = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
		// as the game spells names, which is not always as the clan's records do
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
		onDownloaded.accept(new MemberData(DATA.getMe(), DATA.getBounties(), null, false, Fixtures.rank("Sage", "Myth", 50), DATA.getMembers()));

		var model = plugin.buildModel();
		assertEquals(50, model.getOverview().getProgress().getPercent());
		assertEquals(icon, model.getRankIcon());
		// the ends of the bar carry the icons of the ranks they name
		assertEquals(altIcon, model.getPointsRankIcon());
		assertEquals(mythIcon, model.getNextRankIcon());
		// a lookup shows the rank of the account looked up, here the alt
		assertEquals(altIcon, model.getLookupRankIcon());
		assertEquals("Rank: Sage", model.getLookup().getDetails().get(0));
		SwingUtilities.invokeAndWait(() -> new SanguineClanPanel(() -> { }, name -> { }, action -> { }, spriteManager).setModel(model));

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
		var task = Fixtures.task("Vorkath");
		task.setMetric("vorkath");
		task.setFreeNewTaskAt(freeNewTaskAt);
		return task;
	}

	@Test
	public void aNewTaskComingFreeWhilePlayingIsAnnouncedOnce()
	{
		when(config.freeTaskNotice()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(taskFreeAt("2026-12-07T12:10:00.000Z"))));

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
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(taskFreeAt("2026-12-07T11:00:00.000Z"))));

		after(Duration.ofMinutes(5));

		verify(chatMessageManager, never()).queue(any());
	}

	@Test
	public void theTaskInHandIsShownAsOneInfoBoxUntilThereIsNoneOrItIsTurnedOff()
	{
		when(config.taskInfoBox()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.download(Fixtures.slayer(taskFreeAt("2026-12-07T16:00:00.000Z"))));
		after(Duration.ofMinutes(1));

		var shown = ArgumentCaptor.forClass(InfoBox.class);
		verify(infoBoxManager).addInfoBox(shown.capture());
		assertEquals("Sanguine slayer task: Vorkath</br>Free new task from 16:00", shown.getValue().getTooltip());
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
	public void theOpenBountiesShareOneInfoBoxThatGoesWhenTheLastOneCloses()
	{
		when(config.bountyInfoBox()).thenReturn(true);
		logIn();
		onDownloaded.accept(Fixtures.download(null,
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), null), Fixtures.bounty("b2", Fixtures.task("Vorkath"), "2026-12-07T18:30:00.000Z")));

		var shown = ArgumentCaptor.forClass(InfoBox.class);
		verify(infoBoxManager).addInfoBox(shown.capture());
		assertEquals("2", shown.getValue().getText());
		assertEquals("Sanguine bounties</br>Zulrah. 10 clan points. Open until claimed.</br>Vorkath. 10 clan points. Ends 18:30.",
			shown.getValue().getTooltip());

		// the same two a download later: the box stays as it is
		after(Duration.ofMinutes(30));
		onDownloaded.accept(Fixtures.download(null,
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), null), Fixtures.bounty("b2", Fixtures.task("Vorkath"), "2026-12-07T18:30:00.000Z")));
		verify(infoBoxManager, never()).removeInfoBox(any());

		after(Duration.ofMinutes(30));
		onDownloaded.accept(DATA);
		verify(infoBoxManager).removeInfoBox(shown.getValue());
		verify(infoBoxManager, times(1)).addInfoBox(any());
	}
}
