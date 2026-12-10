package com.sanguine;

import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiMe;
import com.sanguine.api.ApiMember;
import com.sanguine.api.ApiRank;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiTask;
import com.sanguine.api.MemberData;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

final class Fixtures
{
	static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");

	private Fixtures()
	{
	}

	/** A member with 250 points, 40 clan points and 12 slayer tasks. */
	static ApiMember member(String rsn, String... alts)
	{
		var altRecords = new ArrayList<ApiMember.ApiAlt>();
		for (var altRsn : alts)
		{
			var alt = new ApiMember.ApiAlt();
			alt.setRsn(altRsn);
			altRecords.add(alt);
		}
		var member = new ApiMember();
		member.setRsn(rsn);
		member.setPoints(250);
		member.setClanPoints(40);
		member.setSlayerTasksCompleted(12);
		member.setAlts(altRecords);
		return member;
	}

	static ApiTask task(String boss)
	{
		var task = new ApiTask();
		task.setBoss(boss);
		task.setAlsoCounts(Collections.emptyList());
		task.setOnlyItems(Collections.emptyList());
		task.setAssignedAt("2026-12-07T08:00:00.000Z");
		return task;
	}

	/** A bounty of 10 clan points for one winner. */
	static ApiBounty bounty(String id, ApiTask task, String expiresAt)
	{
		var bounty = new ApiBounty();
		bounty.setId(id);
		bounty.setTask(task);
		bounty.setRewardClanPoints(10);
		bounty.setMaxWinners(1);
		bounty.setSlotsRemaining(1);
		bounty.setExpiresAt(expiresAt);
		return bounty;
	}

	/** The standing event, four tasks done and two skips in hand. */
	static ApiSlayer slayer(ApiTask task)
	{
		var event = new ApiSlayer.Event();
		event.setName("Sanguine Slayer");
		var slayer = new ApiSlayer();
		slayer.setEvent(event);
		slayer.setTask(task);
		slayer.setTasksCompleted(4);
		slayer.setSkips(2);
		return slayer;
	}

	/** @param discordId null for a token that belongs to no member */
	static ApiMe me(String discordId)
	{
		var me = new ApiMe();
		me.setDiscordId(discordId);
		return me;
	}

	/** Halfway to the next rank. @param nextRank null at the top rank */
	static ApiRank rank(String pointsRank, String nextRank, int pointsNeeded)
	{
		var rank = new ApiRank();
		rank.setPointsRank(pointsRank);
		if (nextRank != null)
		{
			var next = new ApiRank.Above();
			next.setName(nextRank);
			next.setPointsNeeded(pointsNeeded);
			next.setProgress(0.5);
			rank.setRankAbove(next);
		}
		return rank;
	}

	/** A member's download with one member in it, their own Main One, who has the alt Alt_One; no rank was served. */
	static MemberData download(ApiSlayer slayer, ApiBounty... bounties)
	{
		var own = member("Main One", "Alt_One");
		own.setDiscordId("1");
		return new MemberData(me("1"), Arrays.asList(bounties), slayer, false, null, Arrays.asList(own));
	}

	/** Two members: one with two alts, one with none. */
	static ClanDirectory directory()
	{
		return new ClanDirectory(Arrays.asList(member("Active Main", "Active Alt", "Second Alt"), member("Quiet Main")));
	}
}
