package com.sanguine;

import com.sanguine.api.ApiKnownName;
import com.sanguine.api.ApiMember;
import com.sanguine.api.ApiRaids;
import com.sanguine.api.RosterMember;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Value;

/** The result of looking up an in-game name, as display text. */
@Value
class MemberLookup
{
	/** The name as searched. */
	String query;
	/** The name as the clan spells it. */
	String name;
	Standing standing;
	boolean blacklisted;
	/** e.g. "Clan member", "Alt of Zezima", "Unknown to the clan". */
	String summary;
	List<String> details;

	/**
	 * What every member may see of a name.
	 *
	 * @param directory null before the first download
	 * @param inGameRank the account's rank in the in-game clan; null when the game lists none
	 * @param raids who the member looking raided with; null when unknown
	 */
	static MemberLookup profile(String query, ClanDirectory directory, String inGameRank, ApiRaids raids)
	{
		var account = directory == null ? null : directory.account(query);
		if (account == null)
		{
			return directory == null
				? new MemberLookup(query, query, Standing.UNCHECKED, false, "Clan data has not been downloaded yet", List.of())
				: new MemberLookup(query, query, Standing.UNCHECKED, false, "Not a clan member",
					formerHolders(query, directory).collect(Collectors.toUnmodifiableList()));
		}
		var details = Stream.of(
				Stream.ofNullable(inGameRank).map(rank -> "Rank: " + rank),
				previousNames(account),
				formerHolders(query, directory),
				earnings(account.getOwner()),
				otherAlts(account),
				raidsTogether(account.getOwner(), raids))
			.flatMap(Function.identity())
			.collect(Collectors.toUnmodifiableList());
		return new MemberLookup(query, account.getRsn(), standingOf(account), false, summaryOf(account), details);
	}

	/**
	 * What staff may see: the profile, the ranks, the dates and any blacklist entry.
	 *
	 * @param roster the in-game clan member list, or null when it cannot be read
	 * @param raids who the member looking raided with; null when unknown
	 */
	static MemberLookup find(String query, ClanDirectory directory, List<RosterMember> roster, ApiRaids raids, LocalDate today)
	{
		var known = directory.known(query);
		var account = directory.account(query);
		var blacklisted = known != null && known.isBlacklisted();
		if (account == null)
		{
			var name = known == null ? query : known.getRsn();
			var standing = Standing.of(known);
			var details = Stream.of(inGameRank(name, roster), formerHolders(query, directory), blacklistEntry(known))
				.flatMap(Function.identity())
				.collect(Collectors.toUnmodifiableList());
			return new MemberLookup(query, name, standing, blacklisted, known == null ? "Unknown to the clan" : standing.getLabel(), details);
		}

		var owner = account.getOwner();
		var lastActivity = Inactivity.toDate(owner.getLastActivityAt());
		var details = Stream.of(
				Stream.of(account.getExpectedRank() == null ? "Rank is not set by points" : "Should be " + account.getExpectedRank()),
				inGameRank(account.getRsn(), roster),
				previousNames(account),
				formerHolders(query, directory),
				earnings(owner),
				otherAlts(account),
				raidsTogether(owner, raids),
				Stream.ofNullable(Inactivity.toDate(owner.getJoinedAt())).map(joined -> "Joined Discord " + joined),
				Stream.of(lastActivity == null
					? "No recorded activity"
					: "Last activity " + lastActivity + " (" + ChronoUnit.DAYS.between(lastActivity, today) + " days ago)"),
				blacklistEntry(known))
			.flatMap(Function.identity())
			.collect(Collectors.toUnmodifiableList());
		return new MemberLookup(query, account.getRsn(), standingOf(account), blacklisted, summaryOf(account), details);
	}

	private static Standing standingOf(ClanDirectory.Account account)
	{
		return account.isAlt() ? Standing.ALT : Standing.MEMBER;
	}

	private static String summaryOf(ClanDirectory.Account account)
	{
		return account.isAlt() ? "Alt of " + account.getOwner().getRsn() : "Clan member";
	}

	// Each of these returns zero or more detail lines.

	private static Stream<String> earnings(ApiMember owner)
	{
		return Stream.concat(
			Stream.ofNullable(owner.getPoints())
				.map(points -> "Drop points: " + points + (owner.getClanPoints() == null ? "" : ", clan points: " + owner.getClanPoints())),
			Stream.ofNullable(owner.getSlayerTasksCompleted()).map(tasks -> "Slayer tasks: " + tasks));
	}

	/** @param raids null when unknown, which adds no line */
	private static Stream<String> raidsTogether(ApiMember owner, ApiRaids raids)
	{
		return Stream.ofNullable(raids)
			.flatMap(known -> known.getPartners().stream())
			.filter(partner -> partner.getDiscordId().equals(owner.getDiscordId()))
			.map(partner -> "Raids with you: " + partner.getRaids() + ", last " + partner.getLastRaid());
	}

	/** @param roster null when the in-game member list cannot be read, which adds no line */
	private static Stream<String> inGameRank(String name, List<RosterMember> roster)
	{
		var wanted = Names.normalize(name);
		return Stream.ofNullable(roster).map(listed -> listed.stream()
			.filter(member -> Names.normalize(member.getRsn()).equals(wanted))
			.findFirst()
			.map(member -> "In game: " + member.getRank())
			.orElse("Not in the in-game clan"));
	}

	private static Stream<String> previousNames(ClanDirectory.Account account)
	{
		var names = account.getPreviousNames();
		return names.isEmpty() ? Stream.empty() : Stream.of("Previous names: " + String.join(", ", names));
	}

	/** The accounts that used to have this name. Someone else may have it now, so only the account's name is shown. */
	private static Stream<String> formerHolders(String name, ClanDirectory directory)
	{
		return directory.formerly(name).stream()
			.map(former -> former.getAccount().getRsn() + " used to be " + former.getName());
	}

	private static Stream<String> otherAlts(ClanDirectory.Account account)
	{
		var own = Names.normalize(account.getRsn());
		var alts = account.getOwner().getAlts().stream()
			.map(ApiMember.ApiAlt::getRsn)
			.filter(rsn -> !Names.normalize(rsn).equals(own))
			.collect(Collectors.joining(", "));
		return alts.isEmpty() ? Stream.empty() : Stream.of((account.isAlt() ? "Other alts: " : "Alts: ") + alts);
	}

	/** @param known null for a name the clan does not know */
	private static Stream<String> blacklistEntry(ApiKnownName known)
	{
		if (known == null || !known.isBlacklisted())
		{
			return Stream.empty();
		}
		var reason = known.getBlacklistReason() == null ? "" : known.getBlacklistReason().trim();
		return Stream.of(reason.isEmpty() ? "Blacklisted" : "Blacklisted: " + reason);
	}
}
