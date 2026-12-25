package com.sanguine.api;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.QueueDispatcher;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;

/** Runs the client against a web server on this machine. */
public class ClanApiClientTest
{
	private static final String MEMBERS = "{\"generatedAt\":\"2026-12-07T12:00:00.000Z\",\"members\":["
		+ "{\"discordId\":\"1\",\"rsn\":\"Main One\",\"points\":75,\"clanPoints\":40,"
		+ "\"joinedAt\":\"2024-01-05T00:00:00.000Z\",\"lastActivityAt\":\"2026-11-30T12:00:00.000Z\","
		+ "\"expectedRank\":\"Sage\",\"previousNames\":[{\"name\":\"Old One\",\"changedAt\":\"2026-12-01T10:00:00.000Z\"}],"
		+ "\"alts\":[{\"rsn\":\"Alt One\",\"expectedRank\":\"Sage\",\"previousNames\":[]}]},"
		+ "{\"discordId\":\"2\",\"rsn\":\"Staff Guy\",\"points\":null,\"expectedRank\":null,\"alts\":[]}]}";
	private static final String KNOWN_NAMES = "{\"names\":["
		+ "{\"rsn\":\"Alt One\",\"kind\":\"alt\",\"discordId\":\"1\",\"ownerRsn\":\"Main One\"},"
		+ "{\"rsn\":\"Bad Egg\",\"kind\":\"blacklisted\",\"blacklistReason\":\"scammed\"}]}";
	private static final String APPROVALS = "{\"queues\":["
		+ "{\"kind\":\"application\",\"label\":\"Applications\",\"count\":2,\"url\":\"https://discord.com/channels/1/2\"},"
		+ "{\"kind\":\"raid\",\"label\":\"Raid submissions\",\"count\":0,\"url\":null}]}";
	private static final String ROSTER_CHECK = "{\"clanName\":\"Sanguine\",\"rankChanges\":[],"
		+ "\"nameChanges\":[{\"discordId\":\"1\",\"oldRsn\":\"Alt One\",\"newRsn\":\"Alt Uno\",\"isAlt\":true}],"
		+ "\"leftClan\":[{\"discordId\":\"3\",\"rsn\":\"Gone Away\"}],\"unknownInClan\":[]}";

	private static final String PROFILES = "{\"members\":[{\"discordId\":\"1\",\"rsn\":\"Main One\",\"points\":75,\"clanPoints\":40,"
		+ "\"slayerTasksCompleted\":12,\"alts\":[{\"rsn\":\"Alt One\"}]}]}";

	private static final String ME_STAFF = "{\"discordId\":\"1\",\"rsn\":\"Main One\",\"isStaff\":true}";
	private static final String ME_MEMBER = "{\"discordId\":\"2\",\"rsn\":\"Some Member\",\"isStaff\":false}";
	private static final String BOUNTIES = "{\"bounties\":[{\"id\":\"b1\",\"rewardClanPoints\":10,\"maxWinners\":3,\"slotsRemaining\":2,"
		+ "\"postedAt\":\"2026-12-07T10:00:00.000Z\",\"expiresAt\":\"2026-12-07T18:00:00.000Z\","
		+ "\"task\":{\"boss\":\"Artio\",\"metric\":\"artio\",\"alsoCounts\":[\"Callisto\"],\"onlyItems\":[\"Voidwaker Hilt\"],\"note\":null}}]}";
	private static final String EVENTS = "{\"events\":[{\"kind\":\"boss\",\"title\":\"Boss of the Week: Vorkath\","
		+ "\"startsAt\":\"2026-12-07T00:00:00.000Z\",\"endsAt\":\"2026-12-14T00:00:00.000Z\",\"url\":\"https://wiseoldman.net/competitions/501\"}]}";
	private static final String ANNOUNCEMENTS = "{\"announcements\":[{\"id\":\"100\",\"channel\":\"announcements\",\"author\":\"Staff Guy\","
		+ "\"postedAt\":\"2026-12-07T09:30:00.000Z\",\"text\":\"Raid night\\non Friday\",\"url\":\"https://discord.com/channels/9/30/100\"}]}";
	private static final String POINTS = "{\"changes\":[{\"at\":\"2026-12-07T09:00:00.000Z\",\"points\":10,\"bucket\":\"clanPoints\","
		+ "\"type\":\"BOUNTY\",\"description\":\"Bounty: Zulrah\",\"metric\":\"zulrah\"}]}";
	private static final String RAIDS = "{\"raids\":3,\"submitUrl\":\"https://discord.com/channels/9/40\",\"partners\":["
		+ "{\"discordId\":\"1\",\"rsn\":\"Main One\",\"raids\":2,\"lastRaidAt\":\"2026-12-06T21:00:00.000Z\","
		+ "\"lastRaid\":\"Theatre of Blood\",\"lastRaidMetric\":\"theatre_of_blood\"}]}";
	private static final String RANK = "{\"generatedAt\":\"2026-12-07T12:00:00.000Z\",\"expectedRank\":null,\"pointsRank\":\"Sage\","
		+ "\"rankAbove\":{\"name\":\"Destroyer\",\"pointsNeeded\":25,\"progress\":0.5}}";
	private static final String SLAYER = "{\"event\":{\"name\":\"Sanguine Slayer\",\"isCompetition\":true,\"endsAt\":\"2026-12-14T12:00:00.000Z\"},"
		+ "\"task\":{\"boss\":\"Zulrah\",\"alsoCounts\":[],\"onlyItems\":[],\"drops\":[\"Tanzanite fang\",\"Pet Snakeling\"],\"note\":null,"
		+ "\"assignedAt\":\"2026-12-07T08:00:00.000Z\",\"freeNewTaskAt\":\"2026-12-07T16:00:00.000Z\"},"
		+ "\"tasksCompleted\":4,\"skips\":2}";

	private static final String RAID_GROUP = "{\"id\":\"g1\",\"raid\":\"Theatre Of Blood\",\"metric\":\"theatre_of_blood\",\"size\":4,\"spotsLeft\":2,"
		+ "\"intensity\":{\"id\":\"learner\",\"label\":\"Learner\"},\"split\":true,\"openedAt\":\"2026-12-07T12:00:00.000Z\",\"closesAt\":\"2026-12-07T12:30:00.000Z\",\"members\":["
		+ "{\"discordId\":\"2\",\"rsn\":\"Team Mate\",\"role\":{\"id\":\"nfrz\",\"label\":\"North freeze\"},\"leader\":true,\"you\":false},"
		+ "{\"discordId\":\"1\",\"rsn\":\"Main One\",\"role\":{\"id\":\"any\",\"label\":\"Any role\"},\"leader\":false,\"you\":true}],"
		+ "\"openRoles\":[{\"id\":\"range\",\"label\":\"Range\"},{\"id\":\"any\",\"label\":\"Any role\"}],\"needs\":[],"
		+ "\"url\":\"https://discord.com/channels/9/50/60\"}";
	private static final String RAID_GROUPS = "{\"generatedAt\":\"2026-12-07T12:00:00.000Z\",\"groups\":[" + RAID_GROUP + "],\"raids\":["
		+ "{\"metric\":\"theatre_of_blood\",\"name\":\"Theatre Of Blood\",\"maxSize\":5,\"anySize\":false,\"rolesBySize\":{"
		+ "\"3\":[{\"id\":\"freeze\",\"label\":\"Freeze\"},{\"id\":\"any\",\"label\":\"Any role\"}]},\"routes\":[]},"
		+ "{\"metric\":\"chambers_of_xeric\",\"name\":\"Chambers Of Xeric\",\"maxSize\":10,\"anySize\":true,\"rolesBySize\":{},\"routes\":[]},"
		+ "{\"metric\":\"the_fractured_archive\",\"name\":\"The Fractured Archive\",\"maxSize\":8,\"anySize\":false,\"rolesBySize\":{},\"routes\":["
		+ "{\"id\":\"right\",\"label\":\"Full right\",\"rooms\":\"Bork, Dreadnoth, Xarth\",\"roles\":["
		+ "{\"id\":\"freeze\",\"label\":\"Freeze\"},{\"id\":\"none\",\"label\":\"No role\"}]}],\"levels\":null},"
		+ "{\"metric\":\"tombs_of_amascut_expert\",\"name\":\"Tombs of Amascut (Expert Mode)\",\"maxSize\":8,\"anySize\":false,\"rolesBySize\":{},\"routes\":[],"
		+ "\"levels\":{\"min\":300,\"max\":600,\"step\":5}}],"
		+ "\"intensities\":[{\"id\":\"learner\",\"label\":\"Learner\"},{\"id\":\"chill\",\"label\":\"Chill\"},{\"id\":\"efficient\",\"label\":\"Efficient\"}]}";

	private static final Credentials CREDENTIALS = new Credentials("secret-token", "Main One");

	private MockWebServer server;
	private ClanApiClient client;

	@Before
	public void setUp() throws IOException
	{
		server = new MockWebServer();
		// a request no test queued an answer for gets a 404, as from an API that lacks the resource
		((QueueDispatcher) server.getDispatcher()).setFailFast(true);
		server.start();
		client = new ClanApiClient(new OkHttpClient(), new Gson());
	}

	@After
	public void tearDown() throws IOException
	{
		server.shutdown();
	}

	private static MockResponse json(String body)
	{
		return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
	}

	/** Queues the answers to the four requests every member's token makes. */
	private void enqueueMemberPart(String me)
	{
		server.enqueue(json(me));
		server.enqueue(json(BOUNTIES));
		server.enqueue(json(SLAYER));
		server.enqueue(json(RANK));
	}

	/** The downloaded data, or the failure. */
	private Object fetch(HttpUrl baseUrl) throws Exception
	{
		var result = new CompletableFuture<Object>();
		client.fetch(baseUrl, CREDENTIALS, result::complete, result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	/** Null when the upload was accepted. */
	private SyncFailure upload() throws Exception
	{
		var result = new CompletableFuture<SyncFailure>();
		var roster = new RosterUpload("Sanguine", Arrays.asList(
			new RosterMember("Main One", "Sage", "2021-06-19"),
			new RosterMember("New Guy", "Natural", null)));
		client.uploadRoster(server.url("/"), CREDENTIALS, roster, () -> result.complete(null), result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	@Test
	public void aStoppedDownloadSendsNoneOfTheRequestsStillToCome() throws Exception
	{
		server.enqueue(json(ME_MEMBER).setBodyDelay(300, TimeUnit.MILLISECONDS));
		server.enqueue(json(BOUNTIES));
		var result = new CompletableFuture<Object>();

		var stop = client.fetch(server.url("/"), CREDENTIALS, result::complete, result::complete);
		server.takeRequest(10, TimeUnit.SECONDS);
		stop.run();

		// the answer to the first request arrives, and nothing follows it
		assertNull(server.takeRequest(1, TimeUnit.SECONDS));
		assertEquals(1, server.getRequestCount());
		assertFalse(result.isDone());
	}

	@Test
	public void aMemberTokenDownloadsTheBountiesTheSlayerStandingTheRankAndTheProfilesAndStopsThere() throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));

		var data = (MemberData) fetch(server.url("/"));

		assertFalse(data.getMe().isStaff());
		var bounty = data.getBounties().get(0);
		assertEquals("b1", bounty.getId());
		assertEquals(10, bounty.getRewardClanPoints());
		assertEquals(3, bounty.getMaxWinners());
		assertEquals(2, bounty.getSlotsRemaining());
		assertEquals("2026-12-07T18:00:00.000Z", bounty.getExpiresAt());
		assertEquals("Artio", bounty.getTask().getBoss());
		assertEquals("artio", bounty.getTask().getMetric());
		assertEquals(Arrays.asList("Callisto"), bounty.getTask().getAlsoCounts());
		assertEquals(Arrays.asList("Voidwaker Hilt"), bounty.getTask().getOnlyItems());
		assertTrue(data.getSlayer().getEvent().isCompetition());
		assertEquals("2026-12-14T12:00:00.000Z", data.getSlayer().getEvent().getEndsAt());
		assertEquals("Zulrah", data.getSlayer().getTask().getBoss());
		assertEquals(Arrays.asList("Tanzanite fang", "Pet Snakeling"), data.getSlayer().getTask().getDrops());
		// an older API sends no drops
		assertNull(bounty.getTask().getDrops());
		assertEquals("2026-12-07T16:00:00.000Z", data.getSlayer().getTask().getFreeNewTaskAt());
		assertEquals(4, data.getSlayer().getTasksCompleted());
		assertEquals(2, data.getSlayer().getSkips());
		assertEquals("Sage", data.getRank().getPointsRank());
		assertEquals("Destroyer", data.getRank().getRankAbove().getName());
		assertEquals(25, data.getRank().getRankAbove().getPointsNeeded());
		assertEquals(0.5, data.getRank().getRankAbove().getProgress(), 0);
		var profile = data.getRecords().getMembers().get(0);
		assertEquals("1", profile.getDiscordId());
		assertEquals(Integer.valueOf(12), profile.getSlayerTasksCompleted());
		assertEquals("Alt One", profile.getAlts().get(0).getRsn());
		assertNull(profile.getExpectedRank());
		assertTrue(data.getRecords().getNames().isEmpty());

		assertEquals(10, server.getRequestCount());
		for (var path : Arrays.asList("/me", "/bounties", "/members/2/slayer", "/members/2/rank", "/members", "/events", "/announcements",
			"/members/2/points", "/members/2/raids", "/leaderboard?period=month"))
		{
			var request = server.takeRequest();
			assertEquals(path, request.getPath());
			assertEquals("Bearer secret-token", request.getHeader("Authorization"));
			assertEquals("Main One", request.getHeader("X-Account-Name"));
		}
	}

	@Test
	public void everyTokenAlsoDownloadsTheRunningEventsAndWhatStaffAnnounced() throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));
		server.enqueue(json(EVENTS));
		server.enqueue(json(ANNOUNCEMENTS));

		var data = (MemberData) fetch(server.url("/"));

		var event = data.getEvents().get(0);
		assertEquals("Boss of the Week: Vorkath", event.getTitle());
		assertEquals("2026-12-14T00:00:00.000Z", event.getEndsAt());
		assertEquals("https://wiseoldman.net/competitions/501", event.getUrl());
		var announcement = data.getAnnouncements().get(0);
		assertEquals("Staff Guy", announcement.getAuthor());
		assertEquals("2026-12-07T09:30:00.000Z", announcement.getPostedAt());
		assertEquals("Raid night\non Friday", announcement.getText());
		assertEquals("https://discord.com/channels/9/30/100", announcement.getUrl());
	}

	@Test
	public void aMembersTokenAlsoDownloadsTheirNewestPointChanges() throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));
		server.enqueue(json(EVENTS));
		server.enqueue(json(ANNOUNCEMENTS));
		server.enqueue(json(POINTS));

		var data = (MemberData) fetch(server.url("/"));

		assertEquals("2026-12-07T00:00:00.000Z", data.getEvents().get(0).getStartsAt());
		var change = data.getPointChanges().get(0);
		assertEquals("2026-12-07T09:00:00.000Z", change.getAt());
		assertEquals(10, change.getPoints());
		assertEquals(ApiPointChange.CLAN_POINTS, change.getBucket());
		assertEquals("Bounty: Zulrah", change.getDescription());
		assertEquals("zulrah", change.getMetric());
	}

	@Test
	public void pointChangesThatCannotBeHadOrLackWhatTheApiAlwaysSendsAreLeftOutOfTheDownload() throws Exception
	{
		for (var answer : Arrays.asList(
			new MockResponse().setResponseCode(502),
			json("{\"changes\":[{\"at\":\"2026-12-07T09:00:00.000Z\",\"points\":10}]}")))
		{
			enqueueMemberPart(ME_MEMBER);
			server.enqueue(json(PROFILES));
			server.enqueue(json(EVENTS));
			server.enqueue(json(ANNOUNCEMENTS));
			server.enqueue(answer);

			var data = (MemberData) fetch(server.url("/"));

			assertEquals(1, data.getEvents().size());
			assertNull(data.getPointChanges());
		}
	}

	@Test
	public void aMembersTokenAlsoDownloadsWhoTheyRaidedWith() throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));
		server.enqueue(json(EVENTS));
		server.enqueue(json(ANNOUNCEMENTS));
		server.enqueue(json(POINTS));
		server.enqueue(json(RAIDS));

		var raids = ((MemberData) fetch(server.url("/"))).getRaids();

		assertEquals(3, raids.getRaids());
		assertEquals("https://discord.com/channels/9/40", raids.getSubmitUrl());
		var partner = raids.getPartners().get(0);
		assertEquals("1", partner.getDiscordId());
		assertEquals("Main One", partner.getRsn());
		assertEquals(2, partner.getRaids());
		assertEquals("2026-12-06T21:00:00.000Z", partner.getLastRaidAt());
		assertEquals("Theatre of Blood", partner.getLastRaid());
		assertEquals("theatre_of_blood", partner.getLastRaidMetric());
	}

	@Test
	public void theDownloadEndsWithThisMonthsLeaderboard() throws Exception
	{
		var monthly = fetchWithMonthly(json("{\"month\":\"December\",\"standings\":[{\"discordId\":\"1\",\"rsn\":\"Main One\",\"points\":40}]}"));

		assertEquals("December", monthly.getMonth());
		var standing = monthly.getStandings().get(0);
		assertEquals("1", standing.getDiscordId());
		assertEquals("Main One", standing.getRsn());
		assertEquals(40, standing.getPoints());
	}

	@Test
	public void aMonthlyLeaderboardThatCannotBeHadOrLacksANameIsLeftOutOfTheDownload() throws Exception
	{
		assertNull(fetchWithMonthly(new MockResponse().setResponseCode(502)));
		assertNull(fetchWithMonthly(json("{\"month\":\"December\",\"standings\":[{\"discordId\":\"1\",\"points\":40}]}")));
	}

	private ApiMonthlyLeaderboard fetchWithMonthly(MockResponse answer) throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));
		server.enqueue(json(EVENTS));
		server.enqueue(json(ANNOUNCEMENTS));
		server.enqueue(json(POINTS));
		server.enqueue(json(RAIDS));
		server.enqueue(answer);

		var data = (MemberData) fetch(server.url("/"));
		assertEquals(3, data.getRaids().getRaids());
		return data.getMonthly();
	}

	@Test
	public void raidsThatCannotBeHadOrLackWhatTheApiAlwaysSendsAreLeftOutOfTheDownload() throws Exception
	{
		for (var answer : Arrays.asList(
			new MockResponse().setResponseCode(502),
			json("{\"raids\":3}"),
			json("{\"raids\":3,\"partners\":[{\"rsn\":\"Main One\",\"raids\":2}]}")))
		{
			enqueueMemberPart(ME_MEMBER);
			server.enqueue(json(PROFILES));
			server.enqueue(json(EVENTS));
			server.enqueue(json(ANNOUNCEMENTS));
			server.enqueue(json(POINTS));
			server.enqueue(answer);

			var data = (MemberData) fetch(server.url("/"));

			assertEquals(1, data.getPointChanges().size());
			assertNull(data.getRaids());
		}
	}

	@Test
	public void eventsAndAnnouncementsThatCannotBeHadAreLeftOutOfTheDownload() throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));
		server.enqueue(new MockResponse().setResponseCode(502));
		server.enqueue(json("{\"announcements\":[{\"author\":\"Staff Guy\"}]}"));

		var data = (MemberData) fetch(server.url("/"));

		assertEquals(1, data.getBounties().size());
		assertNull(data.getEvents());
		assertNull(data.getAnnouncements());
	}

	@Test
	public void aMemberWithoutASlayerEventStillGetsTheBounties() throws Exception
	{
		server.enqueue(json(ME_MEMBER));
		server.enqueue(json(BOUNTIES));
		server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"error\":\"No slayer event is running\"}"));
		server.enqueue(json(RANK));
		server.enqueue(json(PROFILES));

		var data = (MemberData) fetch(server.url("/"));

		assertEquals(1, data.getBounties().size());
		assertNull(data.getSlayer());
		// the API said there is none, which is an answer
		assertFalse(data.isSlayerFailed());
	}

	@Test
	public void aSlayerStandingThatCouldNotBeAskedForIsMarkedAsFailedAndNotAsAbsent() throws Exception
	{
		for (var answer : Arrays.asList(new MockResponse().setResponseCode(502), json("<html>gateway page</html>"), json("{}"),
			json(SLAYER.replace("\"boss\":\"Zulrah\",", ""))))
		{
			server.enqueue(json(ME_MEMBER));
			server.enqueue(json(BOUNTIES));
			server.enqueue(answer);
			server.enqueue(json(RANK));
			server.enqueue(json(PROFILES));

			var data = (MemberData) fetch(server.url("/"));

			assertNull(data.getSlayer());
			assertTrue(data.isSlayerFailed());
			assertEquals(1, data.getRecords().getMembers().size());
		}
	}

	@Test
	public void aRankThatCouldNotBeAskedForIsLeftOutOfTheDownload() throws Exception
	{
		for (var answer : Arrays.asList(new MockResponse().setResponseCode(502), new MockResponse().setResponseCode(404),
			json(RANK.replace("\"name\":\"Destroyer\",", ""))))
		{
			server.enqueue(json(ME_MEMBER));
			server.enqueue(json(BOUNTIES));
			server.enqueue(json(SLAYER));
			server.enqueue(answer);
			server.enqueue(json(PROFILES));

			var data = (MemberData) fetch(server.url("/"));

			assertNull(data.getRank());
			assertEquals("Zulrah", data.getSlayer().getTask().getBoss());
			assertEquals(1, data.getRecords().getMembers().size());
		}
	}

	@Test
	public void aTokenThatBelongsToNoMemberAsksForNoSlayerStandingOrRank() throws Exception
	{
		server.enqueue(json("{\"discordId\":null,\"rsn\":null,\"isStaff\":false}"));
		server.enqueue(json(BOUNTIES));
		server.enqueue(json(PROFILES));

		var data = (MemberData) fetch(server.url("/"));

		assertNull(data.getSlayer());
		assertNull(data.getRank());
		assertEquals(6, server.getRequestCount());
	}

	@Test
	public void aStaffTokenAlsoDownloadsTheRecordsWithFourMoreRequests() throws Exception
	{
		enqueueMemberPart(ME_STAFF);
		server.enqueue(json(MEMBERS));
		server.enqueue(json(KNOWN_NAMES));
		server.enqueue(json(APPROVALS));
		server.enqueue(json(ROSTER_CHECK));

		var data = ((MemberData) fetch(server.url("/"))).getRecords();

		var main = data.getMembers().get(0);
		assertEquals("Main One", main.getRsn());
		assertEquals(Integer.valueOf(75), main.getPoints());
		assertEquals(Integer.valueOf(40), main.getClanPoints());
		assertEquals("2024-01-05T00:00:00.000Z", main.getJoinedAt());
		assertEquals("2026-11-30T12:00:00.000Z", main.getLastActivityAt());
		assertEquals("Sage", main.getAlts().get(0).getExpectedRank());
		assertEquals("Old One", main.getPreviousNames().get(0).getName());
		assertTrue(main.getAlts().get(0).getPreviousNames().isEmpty());
		// an older API sends no previous names
		assertNull(data.getMembers().get(1).getPreviousNames());
		assertNull(data.getMembers().get(1).getExpectedRank());
		assertEquals("Main One", data.getNames().get(0).getOwnerRsn());
		assertTrue(data.getNames().get(1).isBlacklisted());
		assertEquals("Applications", data.getApprovals().get(0).getLabel());
		assertEquals(2, data.getApprovals().get(0).getCount());
		assertNull(data.getApprovals().get(1).getUrl());
		var renamed = data.getRosterCheck().getNameChanges().get(0);
		assertEquals("Alt One", renamed.getOldRsn());
		assertEquals("Alt Uno", renamed.getNewRsn());
		assertTrue(renamed.isAlt());
		assertEquals("Gone Away", data.getRosterCheck().getLeftClan().get(0).getRsn());

		assertEquals(13, server.getRequestCount());
		for (var path : Arrays.asList("/me", "/bounties", "/members/1/slayer", "/members/1/rank", "/members", "/known-names", "/approvals", "/roster-check",
			"/events", "/announcements", "/members/1/points", "/members/1/raids", "/leaderboard?period=month"))
		{
			var request = server.takeRequest();
			assertEquals("GET", request.getMethod());
			assertEquals(path, request.getPath());
			assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		}
	}

	@Test
	public void theRestIsStillDeliveredWhenTheOptionalPartsCannotBeHad() throws Exception
	{
		enqueueMemberPart(ME_STAFF);
		server.enqueue(json(MEMBERS));
		server.enqueue(json(KNOWN_NAMES));
		// an API from before the resource existed
		server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"error\":\"Not Found\"}"));
		// no roster has been uploaded yet
		server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"error\":\"No roster has been uploaded\"}"));

		var data = ((MemberData) fetch(server.url("/"))).getRecords();

		assertEquals(2, data.getMembers().size());
		assertNull(data.getApprovals());
		assertNull(data.getRosterCheck());
		assertFalse(data.isApprovalsFailed());
		assertFalse(data.isRosterCheckFailed());
	}

	@Test
	public void anOptionalPartThatCouldNotBeAskedForIsMarkedAsFailedAndNotAsAbsent() throws Exception
	{
		server.enqueue(json(ME_STAFF));
		server.enqueue(json(BOUNTIES));
		server.enqueue(new MockResponse().setResponseCode(502));
		server.enqueue(json(RANK));
		server.enqueue(json(MEMBERS));
		server.enqueue(json(KNOWN_NAMES));
		server.enqueue(json("<html>gateway page</html>"));
		server.enqueue(new MockResponse().setResponseCode(429).setBody("{\"error\":\"Too many requests\"}"));

		var data = (MemberData) fetch(server.url("/"));

		assertNull(data.getSlayer());
		assertTrue(data.isSlayerFailed());
		assertEquals(2, data.getRecords().getMembers().size());
		assertNull(data.getRecords().getApprovals());
		assertTrue(data.getRecords().isApprovalsFailed());
		assertNull(data.getRecords().getRosterCheck());
		assertTrue(data.getRecords().isRosterCheckFailed());
	}

	@Test
	public void aRosterCheckThatLacksWhatTheApiAlwaysSendsCountsAsNotHad() throws Exception
	{
		for (var check : Arrays.asList("{\"nameChanges\":null,\"leftClan\":[]}", ROSTER_CHECK.replace(",\"rsn\":\"Gone Away\"", "")))
		{
			enqueueMemberPart(ME_STAFF);
			server.enqueue(json(MEMBERS));
			server.enqueue(json(KNOWN_NAMES));
			server.enqueue(json(APPROVALS));
			server.enqueue(json(check));

			var data = ((MemberData) fetch(server.url("/"))).getRecords();

			assertEquals(check, 2, data.getApprovals().size());
			assertNull(check, data.getRosterCheck());
			assertTrue(check, data.isRosterCheckFailed());
		}
	}

	@Test
	public void anAddressWithoutATrailingSlashWorksTheSame() throws Exception
	{
		enqueueMemberPart(ME_MEMBER);
		server.enqueue(json(PROFILES));
		var address = server.url("/").toString();

		fetch(HttpUrl.parse(address.substring(0, address.length() - 1)));

		assertEquals("/me", server.takeRequest().getPath());
	}

	@Test
	public void aRejectedTokenStopsAfterTheFirstRequest() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(401));

		assertEquals(SyncFailure.UNAUTHORIZED, fetch(server.url("/")));
		assertEquals(1, server.getRequestCount());
	}

	@Test
	public void aStaffResourceClosedToATokenThatIsGoodIsNotARejectedToken() throws Exception
	{
		// the mod role went between the first request and this one
		enqueueMemberPart(ME_STAFF);
		server.enqueue(json(MEMBERS));
		server.enqueue(new MockResponse().setResponseCode(403));

		assertEquals(SyncFailure.FORBIDDEN, fetch(server.url("/")));
	}

	@Test
	public void aFailureOnALaterListFailsTheDownloadAndNothingIsRetried() throws Exception
	{
		enqueueMemberPart(ME_STAFF);
		server.enqueue(json(MEMBERS));
		server.enqueue(new MockResponse().setResponseCode(503));

		assertEquals(SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		assertEquals(6, server.getRequestCount());
	}

	@Test
	public void aBodyThatIsNotTheDocumentedJsonIsAServerError() throws Exception
	{
		for (var body : Arrays.asList("<html>gateway page</html>", "{}", "", "{\"bounties\":{}}", "[]"))
		{
			server.enqueue(json(ME_MEMBER));
			server.enqueue(json(body));
			assertEquals(body, SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		}
	}

	@Test
	public void aListWithAnEntryThatLacksWhatTheApiAlwaysSendsIsAServerError() throws Exception
	{
		for (var bounties : Arrays.asList(
			BOUNTIES.replace("\"id\":\"b1\",", ""),
			BOUNTIES.replace("\"boss\":\"Artio\",", ""),
			BOUNTIES.replace("\"onlyItems\":[\"Voidwaker Hilt\"],", ""),
			"{\"bounties\":[null]}"))
		{
			server.enqueue(json(ME_MEMBER));
			server.enqueue(json(bounties));
			assertEquals(bounties, SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		}
		for (var members : Arrays.asList(
			PROFILES.replace("\"rsn\":\"Main One\",", ""),
			PROFILES.replace("{\"rsn\":\"Alt One\"}", "{}"),
			PROFILES.replace(",\"alts\":[{\"rsn\":\"Alt One\"}]", "")))
		{
			enqueueMemberPart(ME_MEMBER);
			server.enqueue(json(members));
			assertEquals(members, SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		}
		for (var names : Arrays.asList(
			KNOWN_NAMES.replace("\"rsn\":\"Bad Egg\",", ""),
			KNOWN_NAMES.replace("\"kind\":\"alt\",", "")))
		{
			enqueueMemberPart(ME_STAFF);
			server.enqueue(json(MEMBERS));
			server.enqueue(json(names));
			assertEquals(names, SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		}
	}

	@Test
	public void anUnreachableServerIsANetworkFailure() throws Exception
	{
		var address = server.url("/");
		server.shutdown();

		assertEquals(SyncFailure.NETWORK, fetch(address));
	}

	/** What came of asking for a slayer task for member 2. */
	private TaskRoll roll(HttpUrl baseUrl, boolean skip) throws Exception
	{
		var result = new CompletableFuture<TaskRoll>();
		// a skip gives up the task in hand, which the request then names
		client.rollSlayerTask(baseUrl, CREDENTIALS, "2", skip, skip ? "2026-12-07T08:00:00.000Z" : null, result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	@Test
	public void aSlayerTaskIsAskedForInOnePostAndAnsweredWithTheStandingThatHasIt() throws Exception
	{
		server.enqueue(json(SLAYER).setResponseCode(201));
		server.enqueue(json(SLAYER).setResponseCode(201));

		var rolled = roll(server.url("/"), false);
		roll(server.url("/"), true);

		assertEquals(TaskRoll.Outcome.ROLLED, rolled.getOutcome());
		assertEquals("Zulrah", rolled.getSlayer().getTask().getBoss());
		assertEquals(2, rolled.getSlayer().getSkips());
		var request = server.takeRequest();
		assertEquals("POST", request.getMethod());
		assertEquals("/members/2/slayer/tasks", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertEquals("Main One", request.getHeader("X-Account-Name"));
		assertTrue(request.getHeader("Content-Type").startsWith("application/json"));
		assertEquals("{\"skip\":false}", request.getBody().readUtf8());
		assertEquals("{\"skip\":true,\"replacing\":\"2026-12-07T08:00:00.000Z\"}", server.takeRequest().getBody().readUtf8());
	}

	@Test
	public void aTaskTheRulesRefuseCarriesTheReasonAndWhenANewOneIsFree() throws Exception
	{
		server.enqueue(json("{\"error\":\"You still have a slayer task\",\"reason\":\"TASK_IN_HAND\","
			+ "\"freeNewTaskAt\":\"2026-12-07T16:00:00.000Z\",\"skips\":2,\"skipIsFree\":false}").setResponseCode(409));
		server.enqueue(json("{\"error\":\"You have no task skips left\",\"reason\":\"NO_SKIPS\","
			+ "\"freeNewTaskAt\":\"2026-12-07T16:00:00.000Z\"}").setResponseCode(409));
		server.enqueue(json("{\"error\":\"You already have a slayer task\",\"reason\":\"ALREADY_ROLLED\"}").setResponseCode(409));
		server.enqueue(json("{\"error\":\"Your slayer task is not the one this request names\",\"reason\":\"TASK_CHANGED\"}").setResponseCode(409));

		assertEquals(new TaskRoll(TaskRoll.Outcome.TASK_IN_HAND, null, "2026-12-07T16:00:00.000Z"), roll(server.url("/"), false));
		assertEquals(new TaskRoll(TaskRoll.Outcome.NO_SKIPS, null, "2026-12-07T16:00:00.000Z"), roll(server.url("/"), true));
		assertEquals(TaskRoll.of(TaskRoll.Outcome.ALREADY_ROLLED), roll(server.url("/"), false));
		assertEquals(TaskRoll.of(TaskRoll.Outcome.TASK_CHANGED), roll(server.url("/"), true));
	}

	@Test
	public void aRefusalForAReasonThisVersionDoesNotKnowIsStillARefusal() throws Exception
	{
		for (var body : Arrays.asList("{\"reason\":\"SOMETHING_NEW\"}", "{\"reason\":{\"code\":1}}", "{}"))
		{
			server.enqueue(json(body).setResponseCode(409));

			assertEquals(body, TaskRoll.Outcome.REFUSED, roll(server.url("/"), false).getOutcome());
		}
	}

	@Test
	public void aRejectedTokenAMemberWithoutARankAndNoEventAreToldApart() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(401));
		server.enqueue(json("{\"error\":\"The Slayer Master only assigns tasks to clan members with a rank\"}").setResponseCode(403));
		server.enqueue(json("{\"error\":\"No slayer event is running\"}").setResponseCode(404));

		assertEquals(TaskRoll.Outcome.UNAUTHORIZED, roll(server.url("/"), false).getOutcome());
		assertEquals(TaskRoll.Outcome.NOT_ALLOWED, roll(server.url("/"), false).getOutcome());
		assertEquals(TaskRoll.Outcome.NO_EVENT, roll(server.url("/"), false).getOutcome());
	}

	@Test
	public void anAnswerThatCannotBeReadLeavesItUnknownWhetherTheTaskChanged() throws Exception
	{
		var standingWithoutATask = "{\"event\":{\"name\":\"Sanguine Slayer\",\"isCompetition\":false,\"endsAt\":null},"
			+ "\"task\":null,\"tasksCompleted\":4,\"skips\":2}";
		for (var answer : Arrays.asList(
			new MockResponse().setResponseCode(500),
			new MockResponse().setResponseCode(429),
			json("<html>gateway page</html>").setResponseCode(201),
			json("{}").setResponseCode(201),
			json("").setResponseCode(201),
			json(standingWithoutATask).setResponseCode(201),
			json(SLAYER.replace("\"boss\":\"Zulrah\",", "")).setResponseCode(201),
			json("[]").setResponseCode(409)))
		{
			server.enqueue(answer);

			assertEquals(answer.getStatus(), TaskRoll.Outcome.UNKNOWN, roll(server.url("/"), false).getOutcome());
		}
	}

	/** What came of asking to buy two skips at 3 clan points each for member 2. */
	private SkipPurchase buy(HttpUrl baseUrl) throws Exception
	{
		var result = new CompletableFuture<SkipPurchase>();
		client.buySlayerSkips(baseUrl, CREDENTIALS, "2", 2, 3, result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	private static final String BOUGHT = "{\"bought\":{\"quantity\":2,\"cost\":6},"
		+ "\"event\":{\"name\":\"Sanguine Slayer\",\"isCompetition\":false,\"endsAt\":null},"
		+ "\"task\":null,\"tasksCompleted\":4,\"skips\":4,\"skipShop\":{\"price\":3,\"spendableClanPoints\":34}}";

	@Test
	public void skipsAreBoughtInOnePostAtTheAgreedPriceAndAnsweredWithTheStandingAfterIt() throws Exception
	{
		server.enqueue(json(BOUGHT).setResponseCode(201));

		var bought = buy(server.url("/"));

		assertEquals(SkipPurchase.Outcome.BOUGHT, bought.getOutcome());
		assertEquals(2, bought.getQuantity());
		assertEquals(6, bought.getCost());
		assertEquals(4, bought.getSlayer().getSkips());
		assertEquals(new ApiSlayer.SkipShop(3, 34), bought.getSlayer().getSkipShop());
		var request = server.takeRequest();
		assertEquals("POST", request.getMethod());
		assertEquals("/members/2/slayer/skip-purchases", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertEquals("Main One", request.getHeader("X-Account-Name"));
		assertEquals("{\"quantity\":2,\"price\":3}", request.getBody().readUtf8());
	}

	@Test
	public void aPurchaseTheRulesRefuseCarriesTheReason() throws Exception
	{
		server.enqueue(json("{\"error\":\"x\",\"reason\":\"COMPETITION_ACTIVE\"}").setResponseCode(409));
		server.enqueue(json("{\"error\":\"x\",\"reason\":\"PRICE_CHANGED\",\"price\":5}").setResponseCode(409));
		server.enqueue(json("{\"error\":\"x\",\"reason\":\"NOT_ENOUGH_POINTS\",\"spendableClanPoints\":2,\"cost\":6}").setResponseCode(409));
		server.enqueue(json("{\"error\":\"x\",\"reason\":\"NO_POINTS_RECORD\"}").setResponseCode(409));
		server.enqueue(json("{\"reason\":\"SOMETHING_NEW\"}").setResponseCode(409));
		server.enqueue(new MockResponse().setResponseCode(401));
		server.enqueue(json("{}").setResponseCode(403));
		server.enqueue(json("{}").setResponseCode(404));

		assertEquals(SkipPurchase.of(SkipPurchase.Outcome.COMPETITION_ACTIVE), buy(server.url("/")));
		assertEquals(new SkipPurchase(SkipPurchase.Outcome.PRICE_CHANGED, null, 0, 0, 5, null), buy(server.url("/")));
		assertEquals(new SkipPurchase(SkipPurchase.Outcome.NOT_ENOUGH_POINTS, null, 0, 6, null, 2), buy(server.url("/")));
		assertEquals(SkipPurchase.of(SkipPurchase.Outcome.NO_POINTS_RECORD), buy(server.url("/")));
		assertEquals(SkipPurchase.Outcome.REFUSED, buy(server.url("/")).getOutcome());
		assertEquals(SkipPurchase.Outcome.UNAUTHORIZED, buy(server.url("/")).getOutcome());
		assertEquals(SkipPurchase.Outcome.NOT_ALLOWED, buy(server.url("/")).getOutcome());
		assertEquals(SkipPurchase.Outcome.NO_EVENT, buy(server.url("/")).getOutcome());
	}

	@Test
	public void aPurchaseAnswerThatCannotBeReadLeavesItUnknownWhetherSkipsWereBought() throws Exception
	{
		for (var answer : Arrays.asList(
			new MockResponse().setResponseCode(500),
			json("<html>gateway page</html>").setResponseCode(201),
			json("{}").setResponseCode(201),
			json(BOUGHT.replace("\"bought\":{\"quantity\":2,\"cost\":6},", "")).setResponseCode(201),
			json("[]").setResponseCode(409)))
		{
			server.enqueue(answer);

			assertEquals(answer.getStatus(), SkipPurchase.Outcome.UNKNOWN, buy(server.url("/")).getOutcome());
		}
	}

	@Test
	public void aPurchaseThatGotNoAnswerIsNotSentASecondTime() throws Exception
	{
		server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
		server.enqueue(json(BOUGHT).setResponseCode(201));

		assertEquals(SkipPurchase.Outcome.UNKNOWN, buy(server.url("/")).getOutcome());
		assertEquals(1, server.getRequestCount());
	}

	@Test
	public void aRequestForATaskThatGotNoAnswerIsNotSentASecondTime() throws Exception
	{
		// the server takes the request and hangs up: it may well have handed out the task
		server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
		server.enqueue(json(SLAYER).setResponseCode(201));

		assertEquals(TaskRoll.Outcome.UNKNOWN, roll(server.url("/"), true).getOutcome());
		assertEquals(1, server.getRequestCount());
	}

	@Test
	public void anUnreachableServerLeavesATaskUnknownToo() throws Exception
	{
		var address = server.url("/");
		server.shutdown();

		assertEquals(TaskRoll.Outcome.UNKNOWN, roll(address, false).getOutcome());
	}

	@Test
	public void theRosterIsUploadedAsOneAuthenticatedJsonPost() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"received\":2,\"stored\":true}"));

		assertNull(upload());

		assertEquals(1, server.getRequestCount());
		var request = server.takeRequest();
		assertEquals("POST", request.getMethod());
		assertEquals("/roster-snapshots", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertTrue(request.getHeader("Content-Type").startsWith("application/json"));
		// a missing join date is left out, which is what the API expects
		assertEquals("{\"clanName\":\"Sanguine\",\"members\":["
			+ "{\"rsn\":\"Main One\",\"rank\":\"Sage\",\"joinedDate\":\"2021-06-19\"},"
			+ "{\"rsn\":\"New Guy\",\"rank\":\"Natural\"}]}", request.getBody().readUtf8());
	}

	@Test
	public void aFailedUploadSaysWhy() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(401));
		assertEquals(SyncFailure.UNAUTHORIZED, upload());

		server.enqueue(new MockResponse().setResponseCode(403));
		assertEquals(SyncFailure.FORBIDDEN, upload());

		server.enqueue(new MockResponse().setResponseCode(400).setBody("{\"error\":\"Invalid request\"}"));
		assertEquals(SyncFailure.SERVER_ERROR, upload());
	}

	private RaidSubmission report() throws Exception
	{
		var result = new CompletableFuture<RaidSubmission>();
		client.reportRaid(server.url("/"), CREDENTIALS, new RaidReport("Theatre of Blood: Hard Mode", Arrays.asList("Main One", "Team Mate"), "17:00.20", "24:40.20", null), result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	@Test
	public void aRaidIsReportedAsOneAuthenticatedJsonPost() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"raid\":\"Theatre Of Blood (HM)\"}"));

		assertEquals(new RaidSubmission(RaidSubmission.Outcome.RECORDED, "Theatre Of Blood (HM)", null), report());

		var request = server.takeRequest();
		assertEquals("POST", request.getMethod());
		assertEquals("/raids", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertEquals("Main One", request.getHeader("X-Account-Name"));
		// a raid with no level sends none
		assertEquals("{\"raid\":\"Theatre of Blood: Hard Mode\",\"participants\":[\"Main One\",\"Team Mate\"],"
			+ "\"challengeTime\":\"17:00.20\",\"overallTime\":\"24:40.20\"}", request.getBody().readUtf8());
	}

	@Test
	public void aRaidReportSaysWhichPersonalBestItFiled() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"raid\":\"Theatre Of Blood (HM)\",\"personalBest\":{\"id\":\"pb-1\"}}"));
		server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"raid\":\"Theatre Of Blood (HM)\",\"personalBest\":null}"));

		assertEquals("pb-1", report().getPersonalBestId());
		assertNull(report().getPersonalBestId());
	}

	@Test
	public void aScreenshotIsSentAsOneAuthenticatedJpegPut() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(204));
		var jpeg = new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 1, 2};

		client.sendPbScreenshot(server.url("/"), CREDENTIALS, "pb-1", jpeg);

		var request = server.takeRequest(10, TimeUnit.SECONDS);
		assertEquals("PUT", request.getMethod());
		assertEquals("/personal-bests/pb-1/screenshot", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertEquals("Main One", request.getHeader("X-Account-Name"));
		assertEquals("image/jpeg", request.getHeader("Content-Type"));
		assertArrayEquals(jpeg, request.getBody().readByteArray());
	}

	@Test
	public void aRaidATeammatesClientReportedFirstCountsAsSubmitted() throws Exception
	{
		server.enqueue(json("{\"raid\":\"Theatre Of Blood (HM)\"}"));

		assertEquals(RaidSubmission.Outcome.RECORDED, report().getOutcome());
	}

	@Test
	public void aRaidReportThatIsRefusedOrGetsNoReadableAnswerSaysSo() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(422).setBody("{\"error\":\"You were not in that party\",\"reason\":\"NOT_IN_PARTY\"}"));
		assertEquals(new RaidSubmission(RaidSubmission.Outcome.REFUSED, "You were not in that party", null), report());

		server.enqueue(new MockResponse().setResponseCode(401));
		assertEquals(RaidSubmission.Outcome.UNAUTHORIZED, report().getOutcome());

		server.enqueue(new MockResponse().setResponseCode(500));
		assertEquals(RaidSubmission.Outcome.UNKNOWN, report().getOutcome());

		server.enqueue(json("not json"));
		assertEquals(RaidSubmission.Outcome.UNKNOWN, report().getOutcome());

		server.enqueue(json("{}"));
		assertEquals(RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN), report());
	}

	@Test
	public void aRaidReportWhileReportsAreOffShowsTheApisMessage() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(503).setBody("{\"error\":\"Raid reporting is off. Use /submitraid in Discord\"}"));
		assertEquals(new RaidSubmission(RaidSubmission.Outcome.REFUSED, "Raid reporting is off. Use /submitraid in Discord", null), report());

		// a 503 that is not the API's own, with no message to pass on
		server.enqueue(new MockResponse().setResponseCode(503));
		assertEquals(RaidSubmission.Outcome.UNKNOWN, report().getOutcome());
		server.enqueue(new MockResponse().setResponseCode(503).setBody("<html>Service Unavailable</html>"));
		assertEquals(RaidSubmission.Outcome.UNKNOWN, report().getOutcome());
	}

	/** The groups, null while the raid finder is off, or the failure. */
	private Object raidGroups() throws Exception
	{
		var result = new CompletableFuture<Object>();
		client.fetchRaidGroups(server.url("/"), CREDENTIALS, result::complete, result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	private RaidGroupChange change(RaidGroupRequest change) throws Exception
	{
		var result = new CompletableFuture<RaidGroupChange>();
		client.changeRaidGroup(server.url("/"), CREDENTIALS, "1", change, result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	@Test
	public void theRaidGroupsAreOneAuthenticatedRequest() throws Exception
	{
		server.enqueue(json(RAID_GROUPS));

		var groups = (ApiRaidGroups) raidGroups();

		var request = server.takeRequest();
		assertEquals("GET", request.getMethod());
		assertEquals("/raid-groups", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertEquals("Main One", request.getHeader("X-Account-Name"));
		var group = groups.getGroups().get(0);
		assertEquals("g1", group.getId());
		assertEquals("Theatre Of Blood", group.getRaid());
		assertEquals(Integer.valueOf(4), group.getSize());
		assertEquals(2, group.getSpotsLeft());
		assertTrue(group.isSplit() && group.hasRoom() && group.isMine());
		assertEquals(new ApiRaidGroups.Member("2", "Team Mate", new ApiRaidGroups.Role("nfrz", "North freeze"), true, false), group.getMembers().get(0));
		assertEquals(Arrays.asList(new ApiRaidGroups.Role("range", "Range"), new ApiRaidGroups.Role("any", "Any role")), group.getOpenRoles());
		// the roles of a team are listed by how many it is for
		assertEquals(Map.of(3, Arrays.asList(new ApiRaidGroups.Role("freeze", "Freeze"), new ApiRaidGroups.Role("any", "Any role"))),
			groups.getRaids().get(0).getRolesBySize());
		assertEquals(new ApiRaidGroups.Raid("chambers_of_xeric", "Chambers Of Xeric", 10, true, Map.of(), Arrays.asList(), null), groups.getRaids().get(1));
		assertNull(group.getRoute());
		assertEquals(new ApiRaidGroups.Intensity("learner", "Learner"), group.getIntensity());
		assertEquals(Arrays.asList("Learner", "Chill", "Efficient"), Arrays.asList(groups.getIntensities().stream().map(ApiRaidGroups.Intensity::getLabel).toArray(String[]::new)));
		// a raid level only where the raid has them
		assertNull(group.getLevel());
		assertEquals(new ApiRaidGroups.Levels(300, 600, 5), groups.getRaids().get(3).getLevels());
		assertEquals(Arrays.asList(new ApiRaidGroups.Route("right", "Full right", "Bork, Dreadnoth, Xarth",
			Arrays.asList(new ApiRaidGroups.Role("freeze", "Freeze"), new ApiRaidGroups.Role("none", "No role")))), groups.getRaids().get(2).getRoutes());
	}

	@Test
	public void aRaidFinderThatIsOffIsNotAFailureAndABrokenAnswerIs() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"error\":\"The raid finder is off\"}"));
		assertNull(raidGroups());

		// a group without its members, in an answer that is otherwise whole
		server.enqueue(json(RAID_GROUPS.replace("\"members\":[", "\"crew\":[")));
		assertEquals(SyncFailure.SERVER_ERROR, raidGroups());
		// no intensities to start a group with
		server.enqueue(json(RAID_GROUPS.replace("\"intensities\":[", "\"moods\":[")));
		assertEquals(SyncFailure.SERVER_ERROR, raidGroups());

		server.enqueue(new MockResponse().setResponseCode(401));
		assertEquals(SyncFailure.UNAUTHORIZED, raidGroups());
	}

	@Test
	public void aGroupIsStartedWithOnePostAndAnsweredWithTheGroup() throws Exception
	{
		server.enqueue(json(RAID_GROUP).setResponseCode(201));
		server.enqueue(json(RAID_GROUP).setResponseCode(201));
		server.enqueue(json(RAID_GROUP).setResponseCode(201));
		server.enqueue(json(RAID_GROUP).setResponseCode(201));
		server.enqueue(json(RAID_GROUP).setResponseCode(201));

		var started = change(RaidGroupRequest.start("theatre_of_blood", 4, null, null, true, null, "nfrz"));
		change(RaidGroupRequest.start("chambers_of_xeric", 3, null, null, false, "chill", null));
		change(RaidGroupRequest.start("chambers_of_xeric", null, null, null, false, null, null));
		change(RaidGroupRequest.start("the_fractured_archive", 5, "right", null, true, null, "freeze"));
		change(RaidGroupRequest.start("tombs_of_amascut_expert", 4, null, 350, true, null, null));

		assertEquals(RaidGroupChange.Outcome.DONE, started.getOutcome());
		assertEquals("g1", started.getGroup().getId());
		var request = server.takeRequest();
		assertEquals("POST", request.getMethod());
		assertEquals("/raid-groups", request.getPath());
		assertEquals("Bearer secret-token", request.getHeader("Authorization"));
		assertEquals("{\"metric\":\"theatre_of_blood\",\"size\":4,\"split\":true,\"role\":\"nfrz\"}", request.getBody().readUtf8());
		// no role is sent for a raid without them, and an intensity only when the leader gave one
		assertEquals("{\"metric\":\"chambers_of_xeric\",\"size\":3,\"split\":false,\"intensity\":\"chill\"}", server.takeRequest().getBody().readUtf8());
		// and no size for a group of any size
		assertEquals("{\"metric\":\"chambers_of_xeric\",\"split\":false}", server.takeRequest().getBody().readUtf8());
		// a route is sent where the team picked one
		assertEquals("{\"metric\":\"the_fractured_archive\",\"size\":5,\"route\":\"right\",\"split\":true,\"role\":\"freeze\"}", server.takeRequest().getBody().readUtf8());
		// and a raid level where the raid has them
		assertEquals("{\"metric\":\"tombs_of_amascut_expert\",\"size\":4,\"level\":350,\"split\":true}", server.takeRequest().getBody().readUtf8());
	}

	@Test
	public void aGroupIsJoinedWithAPutAndLeftWithADeleteOfTheMembersOwnPlaceInIt() throws Exception
	{
		server.enqueue(json(RAID_GROUP));
		server.enqueue(json(RAID_GROUP));
		server.enqueue(new MockResponse().setResponseCode(204));

		assertEquals("g1", change(RaidGroupRequest.join("g1", "range")).getGroup().getId());
		change(RaidGroupRequest.join("g1", null));
		assertEquals(RaidGroupChange.of(RaidGroupChange.Outcome.DONE), change(RaidGroupRequest.leave("g1")));
		server.enqueue(new MockResponse().setResponseCode(204));
		change(RaidGroupRequest.remove("g1", "2"));

		var joined = server.takeRequest();
		assertEquals("PUT", joined.getMethod());
		assertEquals("/raid-groups/g1/members/1", joined.getPath());
		assertEquals("{\"role\":\"range\"}", joined.getBody().readUtf8());
		assertEquals("{}", server.takeRequest().getBody().readUtf8());
		var left = server.takeRequest();
		assertEquals("DELETE", left.getMethod());
		assertEquals("/raid-groups/g1/members/1", left.getPath());
		// by its leader, of someone else's place
		var removed = server.takeRequest();
		assertEquals("DELETE", removed.getMethod());
		assertEquals("/raid-groups/g1/members/2", removed.getPath());
	}

	@Test
	public void aGroupsRaidBeginningAndItsReopeningAreAPatchOfTheGroup() throws Exception
	{
		server.enqueue(json(RAID_GROUP.replace("\"split\":true", "\"split\":true,\"inRaid\":true")));
		server.enqueue(json(RAID_GROUP));

		assertTrue(change(RaidGroupRequest.raidBegan("g1")).getGroup().isInRaid());
		assertFalse(change(RaidGroupRequest.reopen("g1")).getGroup().isInRaid());

		var began = server.takeRequest();
		assertEquals("PATCH", began.getMethod());
		assertEquals("/raid-groups/g1", began.getPath());
		assertEquals("{\"inRaid\":true}", began.getBody().readUtf8());
		assertEquals("{\"inRaid\":false}", server.takeRequest().getBody().readUtf8());
	}

	@Test
	public void aRefusedGroupChangeCarriesTheApisReasonAndAnUnreadableAnswerNone() throws Exception
	{
		server.enqueue(new MockResponse().setResponseCode(409).setBody("{\"error\":\"That group is full\",\"reason\":\"FULL\"}"));
		assertEquals(new RaidGroupChange(RaidGroupChange.Outcome.REFUSED, null, "That group is full"), change(RaidGroupRequest.join("g1", null)));

		server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"error\":\"That group has closed\"}"));
		assertEquals("That group has closed", change(RaidGroupRequest.leave("g1")).getDetail());

		server.enqueue(new MockResponse().setResponseCode(403).setBody("{\"error\":\"Raid groups are for clan members with a rank\"}"));
		assertEquals(RaidGroupChange.Outcome.REFUSED, change(RaidGroupRequest.join("g1", null)).getOutcome());

		server.enqueue(new MockResponse().setResponseCode(401));
		assertEquals(RaidGroupChange.Outcome.UNAUTHORIZED, change(RaidGroupRequest.join("g1", null)).getOutcome());

		server.enqueue(new MockResponse().setResponseCode(500));
		assertEquals(RaidGroupChange.Outcome.UNKNOWN, change(RaidGroupRequest.join("g1", null)).getOutcome());

		// a 503 that is not the API's own, and a group missing what the API always sends
		server.enqueue(new MockResponse().setResponseCode(503).setBody("<html>Service Unavailable</html>"));
		assertEquals(RaidGroupChange.Outcome.UNKNOWN, change(RaidGroupRequest.join("g1", null)).getOutcome());
		server.enqueue(json("{\"id\":\"g1\"}"));
		assertEquals(RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN), change(RaidGroupRequest.join("g1", null)));
	}

	@Test
	public void aGroupChangeThatGetsNoAnswerIsNotSentAgain() throws Exception
	{
		server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));

		assertEquals(RaidGroupChange.Outcome.UNKNOWN, change(RaidGroupRequest.start("theatre_of_blood", 4, null, null, true, null, null)).getOutcome());
		assertEquals(1, server.getRequestCount());
	}

	@Test
	public void theTokenOnlyTravelsOverHttpsOrToThisMachine()
	{
		assertTrue(ClanApiClient.isSafeForToken(HttpUrl.parse("https://api.sanguine-osrs.com")));
		assertTrue(ClanApiClient.isSafeForToken(HttpUrl.parse("http://localhost:8081")));
		assertTrue(ClanApiClient.isSafeForToken(HttpUrl.parse("http://127.0.0.1:8081")));
		assertFalse(ClanApiClient.isSafeForToken(HttpUrl.parse("http://api.sanguine-osrs.com")));
		assertFalse(ClanApiClient.isSafeForToken(HttpUrl.parse("http://localhost.evil.example")));
	}
}
