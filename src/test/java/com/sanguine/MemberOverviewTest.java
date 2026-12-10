package com.sanguine;

import static com.sanguine.Fixtures.NOW;
import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiRank;
import com.sanguine.api.ClanData;
import com.sanguine.api.MemberData;
import com.sanguine.api.TaskRoll;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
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
		return MemberOverview.of(new MemberData(data.getMe(), data.getBounties(), null, false, rank, data.getRecords()), NOW, ZoneOffset.UTC);
	}

	@Test
	public void theMembersOwnStandingIsTheirPointsAndHowFarTheNextRankIs()
	{
		var overview = ranked("Legend", "Myth", 50);
		assertEquals(Arrays.asList(new MemberOverview.Stat("Points", "250"), new MemberOverview.Stat("Clan points", "40")), overview.getStats());
		assertEquals(new MemberOverview.Progress("Legend", "Myth", "50 to Myth", 50), overview.getProgress());
		assertNull(overview.getRank());
		// the top of the table has nothing to progress to
		assertEquals("Rank: Hellcat", ranked("Hellcat", null, 0).getRank());
		assertNull(ranked("Hellcat", null, 0).getProgress());
		// a point short of the next rank, which the API rounds to the whole way
		var nearly = Fixtures.rank("Beast", "Hellcat", 1);
		nearly.getRankAbove().setProgress(1);
		assertEquals(99, ranked(nearly).getProgress().getPercent());
		// points below the lowest rank
		assertEquals(new MemberOverview.Progress("", "Natural", "1 to Natural", 50), ranked(null, "Natural", 1).getProgress());
		// a Grandmaster, whose rank is not a points rank
		var grandmaster = new ApiRank();
		grandmaster.setExpectedRank("Wrath");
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
		var known = Fixtures.task("K'ril Tsutsaroth");
		known.setMetric("kril_tsutsaroth");
		var tooNew = Fixtures.task("Some New Boss");
		tooNew.setMetric("some_new_boss");
		var notABoss = Fixtures.task("Slayer");
		notABoss.setMetric("slayer");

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
		var task = Fixtures.task("Artio");
		task.setAlsoCounts(Collections.singletonList("Callisto"));
		task.setOnlyItems(Collections.singletonList("Voidwaker Hilt"));
		task.setNote("Bring a friend.");
		var shared = Fixtures.bounty("b1", task, "2026-12-07T18:30:00.000Z");
		shared.setMaxWinners(3);
		shared.setSlotsRemaining(2);

		var card = overview(null, shared).getBounties().get(0);

		assertEquals("b1", card.getId());
		assertEquals("Artio", card.getTitle());
		assertEquals(Arrays.asList("10 clan points each, 2 of 3 left", "Ends 18:30", "Also counts: Callisto",
			"Only counts: Voidwaker Hilt", "Bring a friend."), card.getDetails());
	}

	@Test
	public void aDeadlineOnAnotherDayCarriesTheDateAndNoDeadlineSaysSo()
	{
		var overview = overview(null,
			Fixtures.bounty("b1", Fixtures.task("Zulrah"), "2026-12-09T08:00:00.000Z"),
			Fixtures.bounty("b2", Fixtures.task("Vorkath"), null));

		assertEquals(Arrays.asList("10 clan points", "Ends 9 Dec 08:00"), overview.getBounties().get(0).getDetails());
		assertEquals(Arrays.asList("10 clan points", "Open until claimed"), overview.getBounties().get(1).getDetails());
	}

	@Test
	public void aSlayerStandingThatCouldNotBeLoadedIsNotCalledNoEvent()
	{
		var missed = new MemberData(Fixtures.me("1"), Collections.emptyList(), null, true, null, new ClanData(Collections.emptyList(), Collections.emptyList(), null, null));

		assertEquals(Collections.singletonList("No slayer event is running."), overview(null).getSlayerNotes());
		assertTrue(MemberOverview.of(missed, NOW, ZoneOffset.UTC).getSlayerNotes().get(0).contains("could not be loaded"));
	}

	@Test
	public void aTokenThatBelongsToNoMemberIsToldWhyItHasNoTask()
	{
		var shared = new MemberData(Fixtures.me(null), Collections.emptyList(), null, null, new ClanData(Collections.emptyList(), Collections.emptyList(), null, null));

		assertTrue(MemberOverview.of(shared, NOW, ZoneOffset.UTC).getSlayerNotes().get(0).contains("/apitoken create"));
	}

	@Test
	public void theSlayerTaskSaysWhenANewOneIsFree()
	{
		var task = Fixtures.task("Cerberus");
		task.setNote("This one can only be fought with a Hellhound slayer task.");
		task.setFreeNewTaskAt("2026-12-07T16:00:00.000Z");

		var waiting = overview(Fixtures.slayer(task));
		task.setFreeNewTaskAt("2026-12-07T11:00:00.000Z");
		var free = overview(Fixtures.slayer(task));

		assertEquals("Cerberus", waiting.getSlayerTask().getTitle());
		assertEquals(Arrays.asList("This one can only be fought with a Hellhound slayer task.", "Free new task from 16:00"),
			waiting.getSlayerTask().getDetails());
		assertEquals("A free new task is available", free.getSlayerTask().getDetails().get(1));
		assertEquals(Collections.singletonList("4 tasks completed, 2 skips"), waiting.getSlayerNotes());
	}

	@Test
	public void withoutATaskTheOverviewOffersOneAndSaysWhenACompetitionEnds()
	{
		var slayer = Fixtures.slayer(null);
		slayer.setTasksCompleted(1);
		slayer.setSkips(1);
		slayer.getEvent().setName("Winter Slayer");
		slayer.getEvent().setCompetition(true);
		slayer.getEvent().setEndsAt("2026-12-14T12:00:00.000Z");

		var overview = overview(slayer);

		assertNull(overview.getSlayerTask());
		assertEquals(Arrays.asList("No task in hand.", "1 task completed, 1 skip", "Winter Slayer ends 14 Dec 12:00"), overview.getSlayerNotes());
		// there is no task to lose, so nothing to ask before it is sent
		assertEquals(new MemberOverview.TaskAction(false, "Get a task", null, null), overview.getTaskAction());
	}

	/** A task on Zulrah whose free replacement is due at 16:00, four hours from now. */
	private static ApiSlayer onZulrah(int skips)
	{
		var task = Fixtures.task("Zulrah");
		task.setFreeNewTaskAt("2026-12-07T16:00:00.000Z");
		var slayer = Fixtures.slayer(task);
		slayer.setSkips(skips);
		return slayer;
	}

	@Test
	public void aTaskInHandCanBeSkippedForASkipAndTheQuestionSaysWhatItCosts()
	{
		var two = overview(onZulrah(2)).getTaskAction();
		var last = overview(onZulrah(1)).getTaskAction();

		assertTrue(two.isSkip());
		assertEquals("Skip task", two.getLabel());
		assertEquals("Skip Zulrah for a different task? This spends one of your 2 skips.", two.getConfirmation());
		assertEquals("Skip Zulrah for a different task? This spends your last skip.", last.getConfirmation());
		// which task the question was about, for the API to hold the answer to
		assertEquals("2026-12-07T08:00:00.000Z", two.getReplacing());
	}

	@Test
	public void withoutASkipThereIsNothingToAskForUnlessSkippingTheTaskIsFree()
	{
		var gated = onZulrah(0);
		gated.getTask().setSkipIsFree(true);

		assertNull(overview(onZulrah(0)).getTaskAction());
		assertEquals(new MemberOverview.TaskAction(true, "Skip task (free)", "Skip Zulrah for a different task? Skipping this one costs no skip.",
			"2026-12-07T08:00:00.000Z"),
			overview(gated).getTaskAction());
	}

	@Test
	public void onceANewTaskIsFreeItIsAskedForWithoutASkipWhateverElseCouldBe()
	{
		var slayer = onZulrah(2);
		slayer.getTask().setSkipIsFree(true);
		slayer.getTask().setFreeNewTaskAt("2026-12-07T12:00:00.000Z");

		var action = overview(slayer).getTaskAction();

		assertFalse(action.isSkip());
		assertEquals("Get a new task", action.getLabel());
		assertEquals("Give up Zulrah for a new task? Your free new task is available, so this costs no skip.", action.getConfirmation());
		assertEquals("2026-12-07T08:00:00.000Z", action.getReplacing());
	}

	@Test
	public void aRefusalSaysWhyAndWhenANewTaskIsFree()
	{
		assertEquals("You still have a task. A new task is free from 16:00.",
			notice(new TaskRoll(TaskRoll.Outcome.TASK_IN_HAND, null, "2026-12-07T16:00:00.000Z")));
		assertEquals("You have no skips left. A new task is free from 9 Dec 08:00.",
			notice(new TaskRoll(TaskRoll.Outcome.NO_SKIPS, null, "2026-12-09T08:00:00.000Z")));
		assertEquals("You still have a task.", notice(TaskRoll.of(TaskRoll.Outcome.TASK_IN_HAND)));
		assertEquals("You were given a task a moment ago.", notice(TaskRoll.of(TaskRoll.Outcome.ALREADY_ROLLED)));
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.TASK_CHANGED)).contains("nothing was changed"));
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.REFUSED)).contains("was not changed"));
		assertEquals("No slayer event is running.", notice(TaskRoll.of(TaskRoll.Outcome.NO_EVENT)));
		assertTrue(notice(TaskRoll.of(TaskRoll.Outcome.NOT_ALLOWED)).contains("hold a rank"));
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
