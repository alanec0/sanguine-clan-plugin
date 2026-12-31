package com.sanguine;

import com.google.gson.Gson;
import com.sanguine.api.ApiAnnouncement;
import com.sanguine.api.ApiApprovalQueue;
import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiEvent;
import com.sanguine.api.ApiKnownName;
import com.sanguine.api.ApiMe;
import com.sanguine.api.ApiMember;
import com.sanguine.api.ApiMonthlyLeaderboard;
import com.sanguine.api.ApiPointChange;
import com.sanguine.api.ApiRaidGroups;
import com.sanguine.api.ApiRaids;
import com.sanguine.api.ApiRank;
import com.sanguine.api.ApiRosterCheck;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiTask;
import com.sanguine.api.ClanData;
import com.sanguine.api.MemberData;
import com.sanguine.api.RosterMember;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

final class Fixtures
{
	static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");
	static final LocalDate TODAY = LocalDate.parse("2026-12-07");
	private static final Gson GSON = new Gson();

	private Fixtures()
	{
	}

	/**
	 * A copy of an API model with some of its JSON fields replaced.
	 *
	 * @param fields JSON field names, each followed by its new value; null removes the field
	 */
	static <T> T with(T served, Object... fields)
	{
		var json = GSON.toJsonTree(served).getAsJsonObject();
		for (var i = 0; i < fields.length; i += 2)
		{
			json.add((String) fields[i], GSON.toJsonTree(fields[i + 1]));
		}
		@SuppressWarnings("unchecked")
		var type = (Class<T>) served.getClass();
		return GSON.fromJson(json, type);
	}

	/** A member with 250 points, 40 clan points and 12 slayer tasks; each alt is due the same rank as the main. */
	static ApiMember member(String rsn, String expectedRank, String... alts)
	{
		var altRecords = Arrays.stream(alts).map(alt -> new ApiMember.ApiAlt(alt, expectedRank, null)).collect(Collectors.toList());
		return new ApiMember(null, rsn, 250, 40, 12, null, null, expectedRank, null, altRecords);
	}

	/** The member, whose main went by these names before. */
	static ApiMember formerly(ApiMember member, String... names)
	{
		return with(member, "previousNames", previousNames(names));
	}

	static List<ApiMember.PreviousName> previousNames(String... names)
	{
		return Arrays.stream(names).map(ApiMember.PreviousName::new).collect(Collectors.toList());
	}

	static ApiMember dated(ApiMember member, String joinedAt, String lastActivityAt)
	{
		return with(member, "joinedAt", joinedAt, "lastActivityAt", lastActivityAt);
	}

	static ApiKnownName known(String rsn, String kind)
	{
		return known(rsn, kind, null, null);
	}

	static ApiKnownName known(String rsn, String kind, String ownerRsn, String blacklistReason)
	{
		return new ApiKnownName(rsn, kind, null, ownerRsn, blacklistReason);
	}

	static ApiApprovalQueue queue(String label, int count, String url)
	{
		return new ApiApprovalQueue(label, count, url);
	}

	static ApiRosterCheck.NameChange renamed(String oldRsn, String newRsn, boolean alt)
	{
		return new ApiRosterCheck.NameChange(null, oldRsn, newRsn, alt);
	}

	static ApiRosterCheck rosterCheck(List<ApiRosterCheck.NameChange> nameChanges, String... leftClan)
	{
		return new ApiRosterCheck(null, nameChanges, Arrays.stream(leftClan).map(ApiRosterCheck.Departed::new).collect(Collectors.toList()));
	}

	static RosterMember inGame(String rsn, String rank)
	{
		return new RosterMember(rsn, rank, "2021-06-19");
	}

	/** A task assigned at 08:00, for which any drop counts. */
	static ApiTask task(String boss)
	{
		return new ApiTask(boss, null, List.of(), List.of(), null, null, "2026-12-07T08:00:00.000Z", null, false);
	}

	/** A bounty of 10 clan points for one winner. */
	static ApiBounty bounty(String id, ApiTask task, String expiresAt)
	{
		return new ApiBounty(id, task, 10, 1, 1, expiresAt, null);
	}

	/** @param metric null for an event that is about no one boss, skill or raid */
	static ApiEvent event(String title, String metric, String endsAt, String url)
	{
		return new ApiEvent(title, metric, null, endsAt, url, null, null);
	}

	static ApiEvent began(ApiEvent event, String startsAt)
	{
		return with(event, "startsAt", startsAt);
	}

	/** @param metric null for a change that came from no boss or raid */
	static ApiPointChange pointChange(String at, int points, String bucket, String description, String metric)
	{
		return new ApiPointChange(at, points, bucket, description, metric);
	}

	/** Raided with on the 5th of December 2026, the newest of them a Theatre of Blood. */
	static ApiRaids.Partner raidPartner(String discordId, String rsn, int raids)
	{
		return new ApiRaids.Partner(discordId, rsn, raids, "2026-12-05T21:00:00.000Z", "Theatre of Blood", "theatre_of_blood");
	}

	static ApiRaids raids(int raids, ApiRaids.Partner... partners)
	{
		return new ApiRaids(raids, Arrays.asList(partners), "https://discord.com/channels/9/40");
	}

	private static final Map<String, String> RAID_ROLE_LABELS = Map.of(
		"melee", "Melee", "range", "Range", "freeze", "Freeze", "nfrz", "North freeze", "sfrz", "South freeze", "spellbook", "Standard spellbook",
		"any", "Any role", "none", "No role");

	/** Raid group roles by the API's ids for them, labelled as the API labels them. */
	static List<ApiRaidGroups.Role> raidRoles(String... ids)
	{
		return Arrays.stream(ids).map(id -> new ApiRaidGroups.Role(id, RAID_ROLE_LABELS.get(id))).collect(Collectors.toList());
	}

	/** The Fractured Archive's route down its right side, which names a freezer. */
	static ApiRaidGroups.Route rightRoute()
	{
		return new ApiRaidGroups.Route("right", "Full right", "Bork, Dreadnoth, Xarth", raidRoles("freeze", "none"));
	}

	/** Someone in a raid group. @param role null in a team without roles */
	static ApiRaidGroups.Member raider(String discordId, String rsn, String role)
	{
		return new ApiRaidGroups.Member(discordId, rsn, role == null ? null : raidRoles(role).get(0), false, false);
	}

	/**
	 * A Theatre of Blood group with split loot that closes at 12:30. Its first member leads it, and
	 * the one with Discord id 1 is the token's owner. With room it has every role of a team of four open.
	 */
	static ApiRaidGroups.Group raidGroup(String id, int size, ApiRaidGroups.Member... members)
	{
		var marked = IntStream.range(0, members.length)
			.mapToObj(place -> new ApiRaidGroups.Member(members[place].getDiscordId(), members[place].getRsn(), members[place].getRole(),
				place == 0, "1".equals(members[place].getDiscordId())))
			.collect(Collectors.toList());
		return new ApiRaidGroups.Group(id, "Theatre Of Blood", "theatre_of_blood", size, size - members.length, null, null, null, true, "2026-12-07T12:30:00.000Z", false, marked,
			members.length < size ? raidRoles("melee", "range", "nfrz", "sfrz", "any") : List.of(), List.of());
	}

	/**
	 * The raid finder with these groups open, taking the Theatre of Blood, without roles and for any
	 * size the Chambers of Xeric, by route the Fractured Archive, and by raid level the Tombs of Amascut's Expert Mode.
	 */
	static ApiRaidGroups raidGroups(ApiRaidGroups.Group... groups)
	{
		return new ApiRaidGroups(Arrays.asList(groups), List.of(
			new ApiRaidGroups.Raid("theatre_of_blood", "Theatre Of Blood", 5, false, Map.of(
				3, raidRoles("melee", "range", "freeze", "any"),
				4, raidRoles("melee", "range", "nfrz", "sfrz", "any"),
				5, raidRoles("melee", "range", "nfrz", "sfrz", "any")), List.of(), null),
			new ApiRaidGroups.Raid("chambers_of_xeric", "Chambers Of Xeric", 10, true, Map.of(), List.of(), null),
			new ApiRaidGroups.Raid("the_fractured_archive", "The Fractured Archive", 8, false, Map.of(), List.of(
				new ApiRaidGroups.Route("left", "Full left", "Ezekiel, Moia, the Dagon'hai", raidRoles("spellbook", "none")), rightRoute(),
				new ApiRaidGroups.Route("bmx", "BMX", "Bork, Moia, Xarth", raidRoles("none"))), null),
			new ApiRaidGroups.Raid("tombs_of_amascut_expert", "Tombs of Amascut (Expert Mode)", 8, false, Map.of(), List.of(), new ApiRaidGroups.Levels(300, 600, 5))),
			List.of(new ApiRaidGroups.Intensity("learner", "Learner"), new ApiRaidGroups.Intensity("chill", "Chill"), new ApiRaidGroups.Intensity("efficient", "Efficient")));
	}

	static ApiMonthlyLeaderboard monthly(ApiMonthlyLeaderboard.Standing... standings)
	{
		return new ApiMonthlyLeaderboard("December", Arrays.asList(standings));
	}

	static ApiMonthlyLeaderboard.Standing standing(String discordId, String rsn, int points)
	{
		return new ApiMonthlyLeaderboard.Standing(discordId, rsn, points);
	}

	static ApiAnnouncement announcement(String author, String postedAt, String text)
	{
		return new ApiAnnouncement(author, postedAt, text, null, null, 0, "https://discord.com/channels/9/30/100");
	}

	/** The standing event, four tasks done and two skips in hand. */
	static ApiSlayer slayer(ApiTask task)
	{
		return new ApiSlayer(new ApiSlayer.Event("Sanguine Slayer", false, null), task, 4, 2, new ApiSlayer.SkipShop(3, 40));
	}

	/** @param discordId null for a token that belongs to no member */
	static ApiMe me(String discordId)
	{
		return new ApiMe(discordId, false);
	}

	/** Halfway to the next rank. @param nextRank null at the top rank */
	static ApiRank rank(String pointsRank, String nextRank, int pointsNeeded)
	{
		return new ApiRank(null, pointsRank, nextRank == null ? null : new ApiRank.Above(nextRank, pointsNeeded, 0.5));
	}

	/** What a member who is not staff downloads: of the clan's data, the members only and no rank they are due. */
	static MemberData memberDownload(ApiSlayer slayer, ApiBounty... bounties)
	{
		var own = with(member("Main One", null, "Alt_One"), "discordId", "1");
		var profiles = new ClanData(List.of(own), List.of(), null, null);
		return download(me("1"), Arrays.asList(bounties), slayer, profiles);
	}

	/** What staff download, with no bounty open and no slayer event running. */
	static MemberData staffDownload(ClanData records)
	{
		return download(new ApiMe("1", true), List.of(), null, records);
	}

	/** A download with no rank, in which no request failed and none of the optional parts arrived. */
	static MemberData download(ApiMe me, List<ApiBounty> bounties, ApiSlayer slayer, ClanData records)
	{
		return new MemberData(me, bounties, slayer, false, null, records, null, null, null, null, monthly());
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
