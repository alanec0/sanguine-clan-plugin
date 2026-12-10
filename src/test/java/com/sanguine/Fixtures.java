package com.sanguine;

import com.sanguine.api.ApiApprovalQueue;
import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiKnownName;
import com.sanguine.api.ApiMe;
import com.sanguine.api.ApiMember;
import com.sanguine.api.ApiRank;
import com.sanguine.api.ApiRosterCheck;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiTask;
import com.sanguine.api.ClanData;
import com.sanguine.api.MemberData;
import com.sanguine.api.RosterMember;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class Fixtures
{
	static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");
	static final LocalDate TODAY = LocalDate.parse("2026-12-07");

	private Fixtures()
	{
	}

	/** A member with 250 points, 40 clan points and 12 slayer tasks; each alt is due the same rank as the main. */
	static ApiMember member(String rsn, String expectedRank, String... alts)
	{
		var altRecords = new ArrayList<ApiMember.ApiAlt>();
		for (var altRsn : alts)
		{
			var alt = new ApiMember.ApiAlt();
			alt.setRsn(altRsn);
			alt.setExpectedRank(expectedRank);
			altRecords.add(alt);
		}
		var member = new ApiMember();
		member.setRsn(rsn);
		member.setPoints(250);
		member.setClanPoints(40);
		member.setSlayerTasksCompleted(12);
		member.setExpectedRank(expectedRank);
		member.setAlts(altRecords);
		return member;
	}

	static ApiMember dated(ApiMember member, String joinedAt, String lastActivityAt)
	{
		member.setJoinedAt(joinedAt);
		member.setLastActivityAt(lastActivityAt);
		return member;
	}

	static ApiKnownName known(String rsn, String kind)
	{
		return known(rsn, kind, null, null);
	}

	static ApiKnownName known(String rsn, String kind, String ownerRsn, String blacklistReason)
	{
		var name = new ApiKnownName();
		name.setRsn(rsn);
		name.setKind(kind);
		name.setOwnerRsn(ownerRsn);
		name.setBlacklistReason(blacklistReason);
		return name;
	}

	static ApiApprovalQueue queue(String label, int count, String url)
	{
		var queue = new ApiApprovalQueue();
		queue.setLabel(label);
		queue.setCount(count);
		queue.setUrl(url);
		return queue;
	}

	static ApiRosterCheck.NameChange renamed(String oldRsn, String newRsn, boolean alt)
	{
		var change = new ApiRosterCheck.NameChange();
		change.setOldRsn(oldRsn);
		change.setNewRsn(newRsn);
		change.setAlt(alt);
		return change;
	}

	static ApiRosterCheck rosterCheck(List<ApiRosterCheck.NameChange> nameChanges, String... leftClan)
	{
		var departed = new ArrayList<ApiRosterCheck.Departed>();
		for (var rsn : leftClan)
		{
			var member = new ApiRosterCheck.Departed();
			member.setRsn(rsn);
			departed.add(member);
		}
		var check = new ApiRosterCheck();
		check.setNameChanges(nameChanges);
		check.setLeftClan(departed);
		return check;
	}

	static RosterMember inGame(String rsn, String rank)
	{
		return new RosterMember(rsn, rank, "2021-06-19");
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

	/** What a member who is not staff downloads: of the records, the members only and no rank they are due. */
	static MemberData memberDownload(ApiSlayer slayer, ApiBounty... bounties)
	{
		var own = member("Main One", null, "Alt_One");
		own.setDiscordId("1");
		var profiles = new ClanData(Arrays.asList(own), new ArrayList<>(), null, null);
		return new MemberData(me("1"), Arrays.asList(bounties), slayer, null, profiles);
	}

	/** What staff download, with no bounty open and no slayer event running. */
	static MemberData staffDownload(ClanData records)
	{
		var me = me("1");
		me.setStaff(true);
		return new MemberData(me, new ArrayList<>(), null, null, records);
	}

	static ClanDirectory directory(List<ApiMember> members, List<ApiKnownName> names)
	{
		return new ClanDirectory(new ClanData(members, names, null, null));
	}

	static ClanDirectory directory()
	{
		return directory(null);
	}

	/** Three members (one with an alt, one staff, one not in game) and one name of every other kind. */
	static ClanDirectory directory(ApiRosterCheck rosterCheck)
	{
		return new ClanDirectory(new ClanData(
			Arrays.asList(
				member("Main One", "Sage", "Alt_One"),
				member("Staff Guy", null, "Staff Alt"),
				member("Not Joined", "Natural")),
			Arrays.asList(
				known("Main One", ApiKnownName.KIND_MEMBER),
				known("Alt_One", ApiKnownName.KIND_ALT, "Main One", null),
				known("Staff Guy", ApiKnownName.KIND_MEMBER),
				known("Staff Alt", ApiKnownName.KIND_ALT, "Staff Guy", null),
				known("Not Joined", ApiKnownName.KIND_MEMBER, null, "left the clan"),
				known("New Person", ApiKnownName.KIND_APPLICANT),
				known("Lurker", ApiKnownName.KIND_DISCORD),
				known("Bad Egg", ApiKnownName.KIND_BLACKLISTED, null, "scammed"),
				known("No Reason", ApiKnownName.KIND_BLACKLISTED)),
			null, rosterCheck));
	}

	/** Members with join and activity dates, for the lookup and the quiet-member list. */
	static ClanDirectory datedDirectory()
	{
		return directory(
			Arrays.asList(
				dated(member("Active Main", "Legend", "Active Alt", "Second Alt"), "2024-01-05T10:00:00.000Z", "2026-11-30T23:30:00.000Z"),
				dated(member("Quiet Main", "Sage"), "2023-03-01T00:00:00.000Z", "2026-08-01T08:00:00.000Z"),
				dated(member("Never Active", "Natural", "Never Alt"), "2026-01-10T00:00:00.000Z", null),
				dated(member("New Joiner", "Natural"), "2026-11-20T00:00:00.000Z", null),
				dated(member("Not In Game", "Natural"), "2022-01-01T00:00:00.000Z", null),
				member("No Dates", "Natural")),
			Arrays.asList(
				known("Active Main", ApiKnownName.KIND_MEMBER),
				known("Active Alt", ApiKnownName.KIND_ALT, "Active Main", null),
				known("Quiet Main", ApiKnownName.KIND_MEMBER, null, "owes a split"),
				known("New Person", ApiKnownName.KIND_APPLICANT),
				known("Bad Egg", ApiKnownName.KIND_BLACKLISTED, null, "scammed")));
	}

	/** The in-game clan that goes with {@link #datedDirectory()}. */
	static List<RosterMember> datedRoster()
	{
		return Arrays.asList(
			inGame("Active Main", "Sage"),
			inGame("Quiet Main", "Sage"),
			inGame("Never Alt", "Natural"),
			inGame("New Joiner", "Natural"),
			inGame("No Dates", "Natural"),
			inGame("Bad Egg", "Recruit"));
	}
}
