package com.sanguine.api;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

/** Runs the client against a web server on this machine. */
public class ClanApiClientTest
{
	private static final String ME = "{\"discordId\":\"2\",\"rsn\":\"Some Member\",\"isStaff\":false}";
	private static final String BOUNTIES = "{\"bounties\":[{\"id\":\"b1\",\"rewardClanPoints\":10,\"maxWinners\":3,\"slotsRemaining\":2,"
		+ "\"postedAt\":\"2026-12-07T10:00:00.000Z\",\"expiresAt\":\"2026-12-07T18:00:00.000Z\","
		+ "\"task\":{\"boss\":\"Artio\",\"metric\":\"artio\",\"alsoCounts\":[\"Callisto\"],\"onlyItems\":[\"Voidwaker Hilt\"],\"note\":null}}]}";
	private static final String SLAYER = "{\"event\":{\"name\":\"Sanguine Slayer\",\"isCompetition\":true,\"endsAt\":\"2026-12-14T12:00:00.000Z\"},"
		+ "\"task\":{\"boss\":\"Zulrah\",\"alsoCounts\":[],\"onlyItems\":[],\"note\":null,"
		+ "\"assignedAt\":\"2026-12-07T08:00:00.000Z\",\"freeNewTaskAt\":\"2026-12-07T16:00:00.000Z\"},"
		+ "\"tasksCompleted\":4,\"skips\":2}";
	private static final String RANK = "{\"generatedAt\":\"2026-12-07T12:00:00.000Z\",\"expectedRank\":null,\"pointsRank\":\"Sage\","
		+ "\"rankAbove\":{\"name\":\"Destroyer\",\"pointsNeeded\":25,\"progress\":0.5}}";
	private static final String MEMBERS = "{\"members\":[{\"discordId\":\"1\",\"rsn\":\"Main One\",\"points\":75,\"clanPoints\":40,"
		+ "\"slayerTasksCompleted\":12,\"alts\":[{\"rsn\":\"Alt One\"}]}]}";

	private static final Credentials CREDENTIALS = new Credentials("secret-token", "Main One");

	private MockWebServer server;
	private ClanApiClient client;

	@Before
	public void setUp() throws IOException
	{
		server = new MockWebServer();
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

	/** The downloaded data, or the failure. */
	private Object fetch(HttpUrl baseUrl) throws Exception
	{
		var result = new CompletableFuture<Object>();
		client.fetch(baseUrl, CREDENTIALS, result::complete, result::complete);
		return result.get(10, TimeUnit.SECONDS);
	}

	@Test
	public void aStoppedDownloadSendsNoneOfTheRequestsStillToCome() throws Exception
	{
		server.enqueue(json(ME).setBodyDelay(300, TimeUnit.MILLISECONDS));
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
	public void aDownloadIsTheBountiesTheSlayerStandingTheRankAndTheMembersInFiveRequests() throws Exception
	{
		server.enqueue(json(ME));
		server.enqueue(json(BOUNTIES));
		server.enqueue(json(SLAYER));
		server.enqueue(json(RANK));
		server.enqueue(json(MEMBERS));

		var data = (MemberData) fetch(server.url("/"));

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
		assertEquals("2026-12-07T16:00:00.000Z", data.getSlayer().getTask().getFreeNewTaskAt());
		assertEquals(4, data.getSlayer().getTasksCompleted());
		assertEquals(2, data.getSlayer().getSkips());
		assertEquals("Sage", data.getRank().getPointsRank());
		assertEquals("Destroyer", data.getRank().getRankAbove().getName());
		assertEquals(25, data.getRank().getRankAbove().getPointsNeeded());
		assertEquals(0.5, data.getRank().getRankAbove().getProgress(), 0);
		var member = data.getMembers().get(0);
		assertEquals("1", member.getDiscordId());
		assertEquals("Main One", member.getRsn());
		assertEquals(Integer.valueOf(75), member.getPoints());
		assertEquals(Integer.valueOf(40), member.getClanPoints());
		assertEquals(Integer.valueOf(12), member.getSlayerTasksCompleted());
		assertEquals("Alt One", member.getAlts().get(0).getRsn());

		assertEquals(5, server.getRequestCount());
		for (var path : Arrays.asList("/me", "/bounties", "/members/2/slayer", "/members/2/rank", "/members"))
		{
			var request = server.takeRequest();
			assertEquals("GET", request.getMethod());
			assertEquals(path, request.getPath());
			assertEquals("Bearer secret-token", request.getHeader("Authorization"));
			assertEquals("Main One", request.getHeader("X-Account-Name"));
		}
	}

	@Test
	public void aMemberWithoutASlayerEventStillGetsTheBounties() throws Exception
	{
		server.enqueue(json(ME));
		server.enqueue(json(BOUNTIES));
		server.enqueue(new MockResponse().setResponseCode(404).setBody("{\"error\":\"No slayer event is running\"}"));
		server.enqueue(json(RANK));
		server.enqueue(json(MEMBERS));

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
			server.enqueue(json(ME));
			server.enqueue(json(BOUNTIES));
			server.enqueue(answer);
			server.enqueue(json(RANK));
			server.enqueue(json(MEMBERS));

			var data = (MemberData) fetch(server.url("/"));

			assertNull(data.getSlayer());
			assertTrue(data.isSlayerFailed());
			assertEquals(1, data.getMembers().size());
		}
	}

	@Test
	public void aRankThatCouldNotBeAskedForIsLeftOutOfTheDownload() throws Exception
	{
		for (var answer : Arrays.asList(new MockResponse().setResponseCode(502), new MockResponse().setResponseCode(404),
			json(RANK.replace("\"name\":\"Destroyer\",", ""))))
		{
			server.enqueue(json(ME));
			server.enqueue(json(BOUNTIES));
			server.enqueue(json(SLAYER));
			server.enqueue(answer);
			server.enqueue(json(MEMBERS));

			var data = (MemberData) fetch(server.url("/"));

			assertNull(data.getRank());
			assertEquals("Zulrah", data.getSlayer().getTask().getBoss());
			assertEquals(1, data.getMembers().size());
		}
	}

	@Test
	public void aTokenThatBelongsToNoMemberAsksForNoSlayerStandingOrRank() throws Exception
	{
		server.enqueue(json("{\"discordId\":null,\"rsn\":null,\"isStaff\":false}"));
		server.enqueue(json(BOUNTIES));
		server.enqueue(json(MEMBERS));

		var data = (MemberData) fetch(server.url("/"));

		assertNull(data.getMe().getDiscordId());
		assertNull(data.getSlayer());
		assertFalse(data.isSlayerFailed());
		assertNull(data.getRank());
		assertEquals(3, server.getRequestCount());
	}

	@Test
	public void anAddressWithoutATrailingSlashWorksTheSame() throws Exception
	{
		server.enqueue(json(ME));
		server.enqueue(json(BOUNTIES));
		server.enqueue(json(SLAYER));
		server.enqueue(json(RANK));
		server.enqueue(json(MEMBERS));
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
	public void aFailureOnALaterListFailsTheDownloadAndNothingIsRetried() throws Exception
	{
		server.enqueue(json(ME));
		server.enqueue(json(BOUNTIES));
		server.enqueue(json(SLAYER));
		server.enqueue(json(RANK));
		server.enqueue(new MockResponse().setResponseCode(503));

		assertEquals(SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		assertEquals(5, server.getRequestCount());
	}

	@Test
	public void aBodyThatIsNotTheDocumentedJsonIsAServerError() throws Exception
	{
		for (var body : Arrays.asList("<html>gateway page</html>", "{}", "", "{\"bounties\":{}}", "[]"))
		{
			server.enqueue(json(ME));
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
			server.enqueue(json(ME));
			server.enqueue(json(bounties));
			assertEquals(bounties, SyncFailure.SERVER_ERROR, fetch(server.url("/")));
		}
		for (var members : Arrays.asList(
			MEMBERS.replace("\"rsn\":\"Main One\",", ""),
			MEMBERS.replace("{\"rsn\":\"Alt One\"}", "{}"),
			MEMBERS.replace(",\"alts\":[{\"rsn\":\"Alt One\"}]", "")))
		{
			server.enqueue(json(ME));
			server.enqueue(json(BOUNTIES));
			server.enqueue(json(SLAYER));
			server.enqueue(json(RANK));
			server.enqueue(json(members));
			assertEquals(members, SyncFailure.SERVER_ERROR, fetch(server.url("/")));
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
	public void theTokenOnlyTravelsOverHttpsOrToThisMachine()
	{
		assertTrue(ClanApiClient.isSafeForToken(HttpUrl.parse("https://api.sanguine-osrs.com")));
		assertTrue(ClanApiClient.isSafeForToken(HttpUrl.parse("http://localhost:8081")));
		assertTrue(ClanApiClient.isSafeForToken(HttpUrl.parse("http://127.0.0.1:8081")));
		assertFalse(ClanApiClient.isSafeForToken(HttpUrl.parse("http://api.sanguine-osrs.com")));
		assertFalse(ClanApiClient.isSafeForToken(HttpUrl.parse("http://localhost.evil.example")));
	}
}
