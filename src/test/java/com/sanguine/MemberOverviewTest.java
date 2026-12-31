package com.sanguine;

import static com.sanguine.Fixtures.NOW;
import static com.sanguine.Fixtures.with;
import com.sanguine.MemberOverview.Line;
import com.sanguine.MemberOverview.Tone;
import com.sanguine.api.ApiAnnouncement;
import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiEvent;
import com.sanguine.api.ApiPointChange;
import com.sanguine.api.ApiMonthlyLeaderboard;
import com.sanguine.api.ApiRaids;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiRank;
import com.sanguine.api.ClanData;
import com.sanguine.api.MemberData;
import com.sanguine.api.SkipPurchase;
import com.sanguine.api.TaskRoll;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import net.runelite.client.hiscore.HiscoreSkill;
import org.junit.Test;

public class MemberOverviewTest
{
	private static MemberOverview overview(ApiSlayer slayer, ApiBounty... bounties)
	{
		return MemberOverview.of(Fixtures.memberDownload(slayer, bounties), NOW, ZoneOffset.UTC);
	}

	private static MemberOverview ranked(String pointsRank, String nextRank, int pointsNeeded)
	{
		return ranked(Fixtures.rank(pointsRank, nextRank, pointsNeeded));
	}

	private static MemberOverview ranked(ApiRank rank)
	{
		var data = Fixtures.memberDownload(null);
		return MemberOverview.of(new MemberData(data.getMe(), data.getBounties(), null, false, rank, data.getRecords(), null, null, null, null, null), NOW, ZoneOffset.UTC);
	}

	@Test
	public void theMembersOwnStandingIsTheirPointsAndHowFarTheNextRankIs()
	{
		var overview = ranked("Legend", "Myth", 50);
		assertEquals(Arrays.asList("Drop points 250", "Clan points 40"),
			overview.getStats().stream().map(stat -> stat.getLabel() + " " + stat.getValue()).collect(Collectors.toList()));
		assertTrue(overview.getStats().stream().allMatch(stat -> stat.getDescription() != null));
		assertEquals(new MemberOverview.Progress("Legend", "Myth", "50 to Myth", 50), overview.getProgress());
		assertNull(overview.getRank());
		// the top of the table has nothing to progress to
		assertEquals("Rank: Hellcat", ranked("Hellcat", null, 0).getRank());
		assertNull(ranked("Hellcat", null, 0).getProgress());
		// a point short of the next rank, which the API rounds to the whole way
		var nearly = new ApiRank(null, "Beast", new ApiRank.Above("Hellcat", 1, 1));
		assertEquals(99, ranked(nearly).getProgress().getPercent());
		// points below the lowest rank
		assertEquals(new MemberOverview.Progress("", "Natural", "1 to Natural", 50), ranked(null, "Natural", 1).getProgress());
		// a Grandmaster, whose rank is not a points rank
		var grandmaster = new ApiRank("Wrath", null, null);
		assertEquals("Rank: Wrath", ranked(grandmaster).getRank());
		assertNull(ranked(grandmaster).getProgress());
		// a download whose rank request failed
		assertNull(overview(null).getRank());
		assertNull(overview(null).getProgress());
		assertEquals(2, overview(null).getStats().size());
	}

	@Test
	public void aBossCarriesTheIconRuneLiteListsItUnderAndNoneWhenItListsNone()
	{
		var known = with(Fixtures.task("K'ril Tsutsaroth"), "metric", "kril_tsutsaroth");
		var tooNew = with(Fixtures.task("Some New Boss"), "metric", "some_new_boss");
		var notABoss = with(Fixtures.task("Slayer"), "metric", "slayer");

		var overview = overview(Fixtures.slayer(known), Fixtures.bounty("b1", tooNew, null),
			Fixtures.bounty("b2", notABoss, null), Fixtures.bounty("b3", Fixtures.task("Zulrah"), null));

		assertEquals(Integer.valueOf(HiscoreSkill.KRIL_TSUTSAROTH.getSpriteId()), overview.getSlayerTask().getSprite());
		assertTrue(overview.getSlayerTask().getSprite() > 0);
		for (var bounty : overview.getBounties())
		{
			assertNull(bounty.getTitle(), bounty.getSprite());
		}
	}

	@Test
	public void aBountySaysWhatItPaysWhenItEndsAndWhatCounts()
	{
		var task = with(Fixtures.task("Artio"),
			"alsoCounts", List.of("Callisto"), "onlyItems", List.of("Voidwaker Hilt"), "note", "Bring a friend.");
		var shared = with(Fixtures.bounty("b1", task, "2026-12-07T18:30:00.000Z"), "maxWinners", 3, "slotsRemaining", 2);

		var card = overview(null, shared).getBounties().get(0);

		assertEquals("b1", card.getId());
		assertEquals("Artio", card.getTitle());
		assertEquals(Arrays.asList("10 clan points each, 2 of 3 left", "Ends in 7h", "Also counts: Callisto",
			"Only counts: Voidwaker Hilt", "Bring a friend."), card.texts());
	}

	@Test
	public void aBountyListsWhoHasClaimedItInPlaceOrderWithTheMembersOwnMarked()
	{
		var claimed = with(Fixtures.bounty("b1", Fixtures.task("Vardorvis"), null), "maxWinners", 3, "slotsRemaining", 0, "claims", Arrays.asList(
			new ApiBounty.Claim("Zezima", "Ultor vestige", false),
			new ApiBounty.Claim("My Alt", "Executioner's axe head", true),
			new ApiBounty.Claim(null, "Virtus robe top", false)));

		var card = overview(null, claimed).getBounties().get(0);

		assertEquals(Arrays.asList("10 clan points each, 0 of 3 left", "Open until claimed", "1st Zezima: Ultor vestige",
			"2nd You: Executioner's axe head", "3rd Virtus robe top"), card.texts());
		assertEquals(Arrays.asList(Tone.PLAIN, Tone.PLAIN, Tone.PLAIN, Tone.YOU, Tone.PLAIN),
			card.getDetails().stream().map(Line::getTone).collect(Collectors.toList()));
		// the infobox keeps to the reward and the deadline
		assertEquals(". 10 clan points each, 0 of 3 left. Open until claimed.", card.terms());
	}

	@Test
	public void aDeadlineOnAnotherDayCarriesTheDateAndNoDeadlineSaysSo()
	{
		var overview = overview(null,
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), "2026-12-09T08:00:00.000Z"),
			Fixtures.bounty("b2", Fixtures.task("Vorkath"), null));

		assertEquals(Arrays.asList("10 clan points", "Ends in 1d 20h"), overview.getBounties().get(0).texts());
		assertEquals(Arrays.asList("10 clan points", "Open until claimed"), overview.getBounties().get(1).texts());
	}

	private static MemberOverview withNews(List<ApiEvent> events, List<ApiAnnouncement> announcements)
	{
		var data = Fixtures.memberDownload(null);
		return MemberOverview.of(new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), events, announcements, null, null, null), NOW, ZoneOffset.UTC);
	}

	private static MemberOverview withRaids(ApiRaids raids)
	{
		var data = Fixtures.memberDownload(null);
		return MemberOverview.of(
			new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), null, null, null, raids, null), NOW, ZoneOffset.UTC);
	}

	@Test
	public void eachRaidPartnerIsACardWithTheirRaidsAndTheLastOne()
	{
		var raids = withRaids(Fixtures.raids(3,
			Fixtures.raidPartner("7", "Raid Buddy", 2),
			// left the clan: no name to show
			Fixtures.raidPartner("8", null, 1),
			Fixtures.with(Fixtures.raidPartner("9", "Once", 1), "lastRaidAt", "2025-11-02T21:00:00.000Z"))).getRaids();

		assertEquals("3 raids with 2 clanmates.", raids.getSummary());
		assertEquals(Arrays.asList("Raid Buddy", "Once"), raids.getPartners().stream().map(MemberOverview.Post::getTitle).collect(Collectors.toList()));
		var buddy = raids.getPartners().get(0);
		assertEquals(Integer.valueOf(HiscoreSkill.THEATRE_OF_BLOOD.getSpriteId()), buddy.getSprite());
		assertEquals(Arrays.asList("2 raids", "Last: Theatre of Blood, 5 Dec"), buddy.texts());
		assertEquals(Arrays.asList("1 raid", "Last: Theatre of Blood, 2 Nov 2025"), raids.getPartners().get(1).texts());
	}

	@Test
	public void withNoRaidsTheTabSaysWhereToSubmitThem()
	{
		var raids = withRaids(Fixtures.raids(0)).getRaids();

		assertTrue(raids.getPartners().isEmpty());
		assertEquals("No raids yet.", raids.getSummary());
		assertEquals(MemberOverview.Post.plain("/submitraid in #team-raid-submissions", null,
			Arrays.asList("Clan points for raids with clanmates."), "https://discord.com/channels/9/40"), raids.getSubmit());
		// no answer from the API: nothing to show
		assertNull(withRaids(null).getRaids());
	}

	private static MemberOverview withPoints(ApiPointChange... changes)
	{
		var data = Fixtures.memberDownload(null);
		return MemberOverview.of(
			new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), null, null, Arrays.asList(changes), null, null), NOW, ZoneOffset.UTC);
	}

	@Test
	public void aPointChangeSaysHowManyOfWhichPointsWhenAndWhatFor()
	{
		var recent = withPoints(
			Fixtures.pointChange("2026-12-07T09:00:00.000Z", 10, ApiPointChange.CLAN_POINTS, "Bounty: Zulrah", "zulrah"),
			Fixtures.pointChange("2026-12-05T20:30:00.000Z", 1, "points", "Drop: Onyx", null),
			Fixtures.pointChange("2026-12-04T20:30:00.000Z", -3, ApiPointChange.CLAN_POINTS, "Task skips bought", null)).getRecentPoints();

		// a gain is green, a loss red
		assertEquals(Arrays.asList(
			new MemberOverview.Post("+10 clan points, 3h ago", Tone.GOOD, HiscoreSkill.ZULRAH.getSpriteId(), Collections.singletonList(Line.plain("Bounty: Zulrah")), null),
			new MemberOverview.Post("+1 point, 1d ago", Tone.GOOD, null, Collections.singletonList(Line.plain("Drop: Onyx")), null),
			new MemberOverview.Post("-3 clan points, 2d ago", Tone.BAD, null, Collections.singletonList(Line.plain("Task skips bought")), null)), recent);
	}

	@Test
	public void onlyTheFiveNewestPointChangesShow()
	{
		var changes = Stream.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
			.map(n -> Fixtures.pointChange("2026-12-07T09:00:00.000Z", 1, "points", "Drop " + n, null))
			.toArray(ApiPointChange[]::new);

		assertEquals(Arrays.asList("Drop 1", "Drop 2", "Drop 3", "Drop 4", "Drop 5"),
			withPoints(changes).getRecentPoints().stream().map(post -> post.texts().get(0)).collect(Collectors.toList()));
	}

	@Test
	public void thereAreNoPointChangesWhenTheApiCouldNotSay()
	{
		assertTrue(withNews(null, null).getRecentPoints().isEmpty());
	}

	@Test
	public void theMonthlyLeaderboardListsTheTopTenThenTheMembersOwnRowUnderTheirPlaceAndMembersLevelOnPointsShareOne()
	{
		var standings = Stream.concat(
				Stream.of(5120, 900, 900, 300, 260, 259, 258, 257, 256, 255).map(points -> Fixtures.standing("id" + points, "Has " + points, points)),
				Stream.of(Fixtures.standing("1", "Main One", 10)))
			.toArray(ApiMonthlyLeaderboard.Standing[]::new);

		var board = withMonthly("1", Fixtures.monthly(standings));

		assertEquals("You are 11th of 11 in December", board.getTitle());
		assertEquals(Arrays.asList("1st Has 5120: 5,120", "2nd Has 900: 900", "2nd Has 900: 900", "4th Has 300: 300", "5th Has 260: 260",
			"6th Has 259: 259", "7th Has 258: 258", "8th Has 257: 257", "9th Has 256: 256", "10th Has 255: 255", "11th Main One: 10"), board.texts());
		assertEquals(Tone.YOU, board.getDetails().get(10).getTone());
		// only the member's own row, below the top ten, is set apart
		assertEquals(List.of("11th Main One: 10"), board.getDetails().stream().filter(Line::isApart).map(Line::getText).collect(Collectors.toList()));
		// medals by place, so a tie for second leaves no bronze
		assertEquals(Arrays.asList(Tone.FIRST, Tone.SECOND, Tone.SECOND, Tone.PLAIN),
			board.getDetails().stream().limit(4).map(Line::getTone).collect(Collectors.toList()));
	}

	@Test
	public void theMembersOwnRowStandsOutBelowTheMedals()
	{
		var board = withMonthly("1", Fixtures.monthly(Fixtures.standing("2", "First", 50), Fixtures.standing("3", "Second", 40),
			Fixtures.standing("4", "Third", 30), Fixtures.standing("1", "Main One", 20)));

		assertEquals(Arrays.asList(Tone.FIRST, Tone.SECOND, Tone.THIRD, Tone.YOU), board.getDetails().stream().map(Line::getTone).collect(Collectors.toList()));
		assertTrue(board.getDetails().stream().noneMatch(Line::isApart));
	}

	@Test
	public void aMemberWithNoPointsThisMonthStillSeesTheTop()
	{
		var board = withMonthly("1", Fixtures.monthly(Fixtures.standing("2", "Has 40", 40)));

		assertEquals("No points yet in December", board.getTitle());
		assertEquals(Arrays.asList("1st Has 40: 40"), board.texts());
	}

	@Test
	public void thereIsNoMonthlyLeaderboardForATokenThatBelongsToNoMemberOrWhenTheApiCouldNotSay()
	{
		assertNull(withMonthly(null, Fixtures.monthly(Fixtures.standing("2", "Has 40", 40))));
		assertNull(withMonthly("1", null));
	}

	private static MemberOverview.Post withMonthly(String discordId, ApiMonthlyLeaderboard monthly)
	{
		var data = Fixtures.memberDownload(null);
		return MemberOverview.of(new MemberData(Fixtures.me(discordId), data.getBounties(), null, false, null, data.getRecords(), null, null, null, null, monthly),
			NOW, ZoneOffset.UTC).getLeaderboard();
	}

	@Test
	public void aRunningEventSaysWhenItEndsAndWhereToFollowIt()
	{
		var events = withNews(Arrays.asList(
			Fixtures.event("Boss of the Week: Vorkath", "vorkath", "2026-12-14T00:00:00.000Z", "https://wiseoldman.net/competitions/501"),
			Fixtures.event("December Bingo", null, null, null)), null).getEvents();

		assertEquals(MemberOverview.Post.plain("Boss of the Week: Vorkath", HiscoreSkill.VORKATH.getSpriteId(), Collections.singletonList("Ends in 6d 12h"),
			"https://wiseoldman.net/competitions/501"), events.get(0));
		assertEquals(MemberOverview.Post.plain("December Bingo", null, Collections.emptyList(), null), events.get(1));
	}

	@Test
	public void aWeeklyEventShowsTheTopThreeAndWhereTheMemberStands()
	{
		var top = Arrays.asList(new ApiEvent.Competitor("Lynx Titan", 1_250_000, 1), new ApiEvent.Competitor("Zezima", 182_400, 2),
			new ApiEvent.Competitor("Other", 182_400, 2));
		var skill = Fixtures.with(Fixtures.event("Skill of the Week: Runecrafting", "runecrafting", null, null),
			"standings", new ApiEvent.Standings("xp", 37, top, new ApiEvent.Competitor("Zezima", 182_400, 2)));
		var boss = Fixtures.with(Fixtures.event("Boss of the Week: Vorkath", "vorkath", null, null),
			"standings", new ApiEvent.Standings("kc", 2, top.subList(0, 1), null));
		var quiet = Fixtures.with(Fixtures.event("Raid of the Week: Chambers of Xeric", "chambers_of_xeric", null, null),
			"standings", new ApiEvent.Standings("kc", 0, Collections.emptyList(), null));

		var events = withNews(Arrays.asList(skill, boss, quiet), null).getEvents();

		assertEquals(Arrays.asList("1st Lynx Titan: 1.25M XP", "2nd Zezima: 182K XP", "2nd Other: 182K XP", "You: 2nd of 37, 182K XP"), events.get(0).texts());
		assertEquals(Arrays.asList("1st Lynx Titan: 1.25M kc", "You: no gain yet"), events.get(1).texts());
		assertEquals(Collections.singletonList("No gains yet"), events.get(2).texts());
		assertEquals(Arrays.asList(Tone.FIRST, Tone.SECOND, Tone.SECOND, Tone.YOU), events.get(0).getDetails().stream().map(Line::getTone).collect(Collectors.toList()));
	}

	@Test
	public void aLearnerEventShowsHowManyHaveSignedUp()
	{
		var signUps = Fixtures.with(Fixtures.event("Raid learner event sign-ups", null, null, null), "signedUp", 12);
		var nobodyYet = Fixtures.with(Fixtures.event("Raid learner event sign-ups", null, null, null), "signedUp", 0);
		// no count: an event that takes no sign-ups, or an older API
		var weekly = Fixtures.event("Boss of the Week: Vorkath", "vorkath", null, null);

		var events = withNews(Arrays.asList(signUps, nobodyYet, weekly), null).getEvents();

		assertEquals(Collections.singletonList("12 signed up"), events.get(0).texts());
		assertEquals(Collections.singletonList("No sign-ups yet"), events.get(1).texts());
		assertEquals(Collections.emptyList(), events.get(2).texts());
	}

	@Test
	public void anEhbCompetitionShowsItsDecimalsAndAnUnknownUnitIsLeftOff()
	{
		var ehb = Fixtures.with(Fixtures.event("Efficient Hours", "ehb", null, null),
			"standings", new ApiEvent.Standings("ehb", 1, Collections.singletonList(new ApiEvent.Competitor("Zezima", 12.44, 1)), null));
		var clues = Fixtures.with(Fixtures.event("Clue week", "clue_scrolls_all", null, null),
			"standings", new ApiEvent.Standings("score", 1, Collections.singletonList(new ApiEvent.Competitor("Zezima", 31, 1)), null));

		var events = withNews(Arrays.asList(ehb, clues), null).getEvents();

		assertEquals("1st Zezima: 12.4 EHB", events.get(0).texts().get(0));
		assertEquals("1st Zezima: 31", events.get(1).texts().get(0));
	}

	@Test
	public void anEventEndingWithinADayIsMarked()
	{
		var events = withNews(Arrays.asList(
			Fixtures.event("Soon", null, NOW.plus(Duration.ofHours(5)).toString(), null),
			Fixtures.event("Later", null, NOW.plus(Duration.ofDays(3)).toString(), null)), null).getEvents();

		assertEquals(Tone.SOON, events.get(0).getDetails().get(0).getTone());
		assertEquals(Tone.PLAIN, events.get(1).getDetails().get(0).getTone());
	}

	@Test
	public void aWeeklyEventShowsTheIconOfItsBossRaidOrSkill()
	{
		var events = withNews(Arrays.asList(
			Fixtures.event("Raid of the Week: Chambers of Xeric", "chambers_of_xeric", null, null),
			Fixtures.event("Skill of the Week: Mining", "mining", null, null),
			Fixtures.event("Skill of the Week: Runecrafting", "runecrafting", null, null),
			Fixtures.event("Boss of the Week: Someone New", "not_in_runelite_yet", null, null)), null).getEvents();

		assertEquals(Integer.valueOf(HiscoreSkill.CHAMBERS_OF_XERIC.getSpriteId()), events.get(0).getSprite());
		assertEquals(Integer.valueOf(HiscoreSkill.MINING.getSpriteId()), events.get(1).getSprite());
		assertEquals(Integer.valueOf(HiscoreSkill.RUNECRAFT.getSpriteId()), events.get(2).getSprite());
		assertNull(events.get(3).getSprite());
	}

	@Test
	public void anAnnouncementIsItsHeadlineOverItsKeyLinesWithWhoPostedItUnderneath()
	{
		var results = Fixtures.with(Fixtures.announcement("A Mod", "2026-12-07T09:30:00.000Z", "Our November EHB Competition has come to a close!"),
			"headline", "Our November EHB Competition has come to a close!",
			"facts", Arrays.asList(new ApiAnnouncement.Fact("Zezima with 179 EHB earning 20 clan points", 1),
				new ApiAnnouncement.Fact("Lynx Titan with 136 EHB", 2), new ApiAnnouncement.Fact("Start: " + "x".repeat(100), null)),
			"moreFacts", 4);

		var post = withNews(null, Collections.singletonList(results)).getAnnouncements().get(0);

		assertEquals("Our November EHB Competition has come to a close!", post.getTitle());
		assertEquals(Arrays.asList("1st Zezima with 179 EHB earning 20 clan points", "2nd Lynx Titan with 136 EHB",
			"Start: " + "x".repeat(53) + "...", "+4 more", "A Mod, 2h ago"), post.texts());
		assertEquals(Arrays.asList(Tone.PLAIN, Tone.PLAIN, Tone.PLAIN, Tone.QUIET, Tone.QUIET),
			post.getDetails().stream().map(Line::getTone).collect(Collectors.toList()));
		assertEquals("https://discord.com/channels/9/30/100", post.getUrl());
	}

	@Test
	public void anAnnouncementWithNoHeadlineFromTheApiShowsTheStartOfItsText()
	{
		var post = withNews(null, Collections.singletonList(
			Fixtures.announcement("A Mod", "2026-11-05T20:00:00.000Z", String.join("", Collections.nCopies(400, "x"))))).getAnnouncements().get(0);

		assertEquals(63, post.getTitle().length());
		assertEquals(Collections.singletonList("A Mod, 5 Nov"), post.texts());
	}

	@Test
	public void anAnnouncementPostedSinceTheMemberLastLookedIsMarkedNew()
	{
		var data = Fixtures.memberDownload(null);
		var news = new MemberData(data.getMe(), data.getBounties(), null, false, null, data.getRecords(), null, Arrays.asList(
			Fixtures.announcement("A Mod", "2026-12-07T09:30:00.000Z", "Newer"),
			Fixtures.announcement("A Mod", "2026-12-06T09:30:00.000Z", "Seen")), null, null, null);

		var posts = MemberOverview.of(news, NOW, ZoneOffset.UTC, java.time.Instant.parse("2026-12-06T09:30:00Z")).getAnnouncements();

		assertEquals(new Line("New - A Mod, 2h ago", Tone.NEW), posts.get(0).getDetails().get(0));
		assertEquals(new Line("A Mod, 1d ago", Tone.QUIET), posts.get(1).getDetails().get(0));
		// never looked: nothing is new
		assertEquals(Tone.QUIET, MemberOverview.of(news, NOW, ZoneOffset.UTC).getAnnouncements().get(0).getDetails().get(0).getTone());
	}

	@Test
	public void placesAreOrdinalsAndTimeLeftRoundsUp()
	{
		assertEquals(Arrays.asList("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "101st", "111th"),
			Stream.of(1, 2, 3, 4, 11, 12, 13, 21, 22, 101, 111).map(MemberOverview::ordinal).collect(Collectors.toList()));
		assertEquals("in 4h", MemberOverview.until(NOW.plus(Duration.ofMinutes(181)), NOW, ZoneOffset.UTC));
		assertEquals("in 1d", MemberOverview.until(NOW.plus(Duration.ofHours(24)), NOW, ZoneOffset.UTC));
		assertEquals("in 45m", MemberOverview.until(NOW.plus(Duration.ofMinutes(45)), NOW, ZoneOffset.UTC));
		assertEquals("14 Dec 12:00 PM", MemberOverview.until(NOW.plus(Duration.ofDays(7)), NOW, ZoneOffset.UTC));
		// a post a little ahead of this clock was still just made
		assertEquals("1m ago", MemberOverview.ago(NOW.plusSeconds(20), NOW, ZoneOffset.UTC));
	}

	@Test
	public void eventsTheApiCouldNotListAreNotCalledNone()
	{
		var overview = withNews(null, null);

		assertNull(overview.getEvents());
		assertTrue(overview.getAnnouncements().isEmpty());
		assertTrue(withNews(Collections.emptyList(), null).getEvents().isEmpty());
	}

	@Test
	public void aSlayerStandingThatCouldNotBeLoadedIsNotCalledNoEvent()
	{
		var missed = new MemberData(Fixtures.me("1"), Collections.emptyList(), null, true, null, new ClanData(Collections.emptyList(), Collections.emptyList(), null, null), null, null, null, null, null);

		assertEquals(Collections.singletonList("No slayer event is running."), overview(null).getSlayerNotes());
		assertTrue(MemberOverview.of(missed, NOW, ZoneOffset.UTC).getSlayerNotes().get(0).contains("Couldn't load"));
	}

	@Test
	public void aTokenThatBelongsToNoMemberIsToldWhyItHasNoTask()
	{
		var shared = Fixtures.download(Fixtures.me(null), Collections.emptyList(), null, new ClanData(Collections.emptyList(), Collections.emptyList(), null, null));

		assertTrue(MemberOverview.of(shared, NOW, ZoneOffset.UTC).getSlayerNotes().get(0).contains("/apitoken create"));
	}

	@Test
	public void theSlayerTaskSaysWhenANewOneIsFree()
	{
		var task = with(Fixtures.task("Cerberus"),
			"note", "This one can only be fought with a Hellhound slayer task.", "freeNewTaskAt", "2026-12-07T16:00:00.000Z");

		var waiting = overview(Fixtures.slayer(task));
		var free = overview(Fixtures.slayer(with(task, "freeNewTaskAt", "2026-12-07T11:00:00.000Z")));

		assertEquals("Cerberus", waiting.getSlayerTask().getTitle());
		assertEquals(Arrays.asList("This one can only be fought with a Hellhound slayer task.", "Free new task in 4h"),
			waiting.getSlayerTask().texts());
		assertEquals("A free new task is available", free.getSlayerTask().texts().get(1));
		assertEquals(Arrays.asList("4 tasks completed, 2 skips", "40 clan points to spend"), waiting.getSlayerNotes());
	}

	@Test
	public void theSlayerTaskListsTheDropsThatCountUnlessItsRulesAlreadyNameThem()
	{
		var listed = with(Fixtures.task("Vorkath"), "drops", List.of("Dragonbone necklace", "Vorki"), "freeNewTaskAt", "2026-12-07T16:00:00.000Z");
		var limited = with(listed, "onlyItems", List.of("Vorki"), "drops", List.of("Vorki"));

		assertEquals(Arrays.asList("Drops that count: Dragonbone necklace, Vorki", "Free new task in 4h"),
			overview(Fixtures.slayer(listed)).getSlayerTask().texts());
		// the panel shows how many there are until the line is clicked
		assertEquals("Show the 2 drops that count", overview(Fixtures.slayer(listed)).getSlayerTask().getDetails().get(0).getSummary());
		// one drop is short enough to show
		assertNull(overview(Fixtures.slayer(with(listed, "drops", List.of("Vorki")))).getSlayerTask().getDetails().get(0).getSummary());
		assertEquals(Arrays.asList("Only counts: Vorki", "Free new task in 4h"),
			overview(Fixtures.slayer(limited)).getSlayerTask().texts());
		// a bounty lists no drops
		assertEquals(Arrays.asList("10 clan points", "Open until claimed"),
			overview(null, Fixtures.bounty("b1", listed, null)).getBounties().get(0).texts());
	}

	@Test
	public void withoutATaskTheOverviewOffersOneAndSaysWhenACompetitionEnds()
	{
		var overview = overview(new ApiSlayer(new ApiSlayer.Event("Winter Slayer", true, "2026-12-14T12:00:00.000Z"), null, 1, 1, null));

		assertNull(overview.getSlayerTask());
		assertEquals(Arrays.asList("No task in hand.", "1 task completed, 1 skip", "Winter Slayer ends 14 Dec 12:00 PM"), overview.getSlayerNotes());
		// there is no task to lose, so nothing to ask before it is sent
		assertEquals(new MemberOverview.TaskAction(false, "Get a task", null, null, null), overview.getTaskAction());
		// a competition sells no skips, and the button says so
		assertFalse(overview.getSkipOffer().isAvailable());
		assertEquals("Buy skips (not sold in competitions)", overview.getSkipOffer().shownLabel());
	}

	@Test
	public void skipsAreOfferedUpToWhatTheSpendableClanPointsCoverAndTheQuestionSaysWhatTheyLeave()
	{
		var offer = overview(Fixtures.slayer(null)).getSkipOffer();

		assertEquals(new MemberOverview.SkipOffer(3, 40, 2, 13, null), offer);
		assertEquals("Buy skips (3 clan points each)", offer.shownLabel());
		assertEquals("Buy 2 skips for 6 clan points?\n"
			+ "After: 34 clan points to spend, 4 skips.\n"
			+ "Your total earned clan points won't go down.", offer.confirmation(2));
	}

	@Test
	public void withTooFewClanPointsToSpendTheButtonSaysWhatASkipCostsAndNoMoreAreSoldAtOnceThanTheCommandSells()
	{
		var poor = with(Fixtures.slayer(null), "skipShop", new ApiSlayer.SkipShop(3, 2));
		var rich = with(Fixtures.slayer(null), "skipShop", new ApiSlayer.SkipShop(3, 4000));

		assertFalse(overview(poor).getSkipOffer().isAvailable());
		assertEquals("Buy skips (need 3 clan points)", overview(poor).getSkipOffer().shownLabel());
		assertEquals(Arrays.asList("No task in hand.", "4 tasks completed, 2 skips", "2 clan points to spend"), overview(poor).getSlayerNotes());
		assertEquals(25, overview(rich).getSkipOffer().getMost());
	}

	@Test
	public void aPurchaseTheClanPointsNoLongerCoverSaysWhatItCostsAndWhatIsLeftToSpend()
	{
		assertEquals("Not enough clan points: costs 6, you have 2. Nothing bought.",
			MemberOverview.purchaseNotice(new SkipPurchase(SkipPurchase.Outcome.NOT_ENOUGH_POINTS, null, 0, 6, null, 2)));
		assertEquals("Not enough clan points. Nothing bought.",
			MemberOverview.purchaseNotice(SkipPurchase.of(SkipPurchase.Outcome.NOT_ENOUGH_POINTS)));
	}

	/**
	 * A task on Zulrah whose free replacement is due at 16:00, four hours from now.
	 *
	 * @param otherwise fields of the task that differ, as {@link Fixtures#with} takes them
	 */
	private static ApiSlayer onZulrah(int skips, Object... otherwise)
	{
		var task = with(with(Fixtures.task("Zulrah"), "freeNewTaskAt", "2026-12-07T16:00:00.000Z"), otherwise);
		return with(Fixtures.slayer(task), "skips", skips);
	}

	@Test
	public void aTaskInHandCanBeSkippedForASkipAndTheQuestionSaysWhatItCosts()
	{
		var two = overview(onZulrah(2)).getTaskAction();
		var last = overview(onZulrah(1)).getTaskAction();

		assertTrue(two.isSkip());
		assertEquals("Skip task", two.getLabel());
		assertEquals("Skip Zulrah? Uses 1 of your 2 skips.", two.getConfirmation());
		assertEquals("Skip Zulrah? Uses your last skip.", last.getConfirmation());
		// which task the question was about, for the API to hold the answer to
		assertEquals("2026-12-07T08:00:00.000Z", two.getReplacing());
	}

	@Test
	public void withoutASkipTheButtonSaysSoUnlessSkippingTheTaskIsFree()
	{
		var gated = onZulrah(0, "skipIsFree", true);

		// shown, disabled, with the reason
		assertEquals("Skip task (no skips left)", overview(onZulrah(0)).getTaskAction().shownLabel());
		assertFalse(overview(onZulrah(0)).getTaskAction().isAvailable());
		assertEquals(new MemberOverview.TaskAction(true, "Skip task (free)", "Skip Zulrah? This one is free to skip.",
			"2026-12-07T08:00:00.000Z", null),
			overview(gated).getTaskAction());
	}

	@Test
	public void onceANewTaskIsFreeItIsAskedForWithoutASkipWhateverElseCouldBe()
	{
		var action = overview(onZulrah(2, "skipIsFree", true, "freeNewTaskAt", "2026-12-07T12:00:00.000Z")).getTaskAction();

		assertFalse(action.isSkip());
		assertEquals("Get a new task", action.getLabel());
		assertEquals("Swap Zulrah for a free new task?", action.getConfirmation());
		assertEquals("2026-12-07T08:00:00.000Z", action.getReplacing());
	}

	@Test
	public void aRefusalSaysWhyAndWhenANewTaskIsFree()
	{
		assertEquals("You still have a task. Free new task in 4h.",
			notice(new TaskRoll(TaskRoll.Outcome.TASK_IN_HAND, null, "2026-12-07T16:00:00.000Z")));
		assertEquals("No skips left. Free new task in 1d 20h.",
			notice(new TaskRoll(TaskRoll.Outcome.NO_SKIPS, null, "2026-12-09T08:00:00.000Z")));
		assertEquals("You still have a task.", notice(TaskRoll.of(TaskRoll.Outcome.TASK_IN_HAND)));
		assertEquals("You just got a task.", notice(TaskRoll.of(TaskRoll.Outcome.ALREADY_ROLLED)));
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.TASK_CHANGED)).contains("Nothing done"));
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.REFUSED)).contains("Task unchanged"));
		assertEquals("No slayer event is running.", notice(TaskRoll.of(TaskRoll.Outcome.NO_EVENT)));
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.NOT_ALLOWED)).contains("ranked members only"));
		// no answer is not a no: the task may have changed
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.UNKNOWN)).contains("may or may not have changed"));
	}

	private static String notice(TaskRoll roll)
	{
		return MemberOverview.taskNotice(roll, NOW, ZoneOffset.UTC);
	}

	@Test
	public void withNoEventRunningTheOverviewSaysSo()
	{
		var overview = overview(null);

		assertNull(overview.getSlayerTask());
		assertEquals(Collections.singletonList("No slayer event is running."), overview.getSlayerNotes());
		assertNull(overview.getTaskAction());
	}
}
