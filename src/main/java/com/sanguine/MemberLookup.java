package com.sanguine;

import com.sanguine.api.ApiMember;
import com.sanguine.api.RosterMember;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Value;

/** The result of looking up an in-game name, as display text. */
@Value
class MemberLookup
{
	/** The name as searched. */
	String query;
	/** The name as the clan records spell it. */
	String name;
	Standing standing;
	boolean blacklisted;
	/** e.g. "Clan member", "Alt of Zezima", "Not in the clan records". */
	String summary;
	List<String> details;

	/**
	 * What every member may see of a name.
	 *
	 * @param directory null before the first download
	 * @param inGameRank the account's rank in the in-game clan; null when the game lists none
	 */
	static MemberLookup profile(String query, ClanDirectory directory, String inGameRank)
	{
		if (directory == null)
		{
			return new MemberLookup(query, query, Standing.UNCHECKED, false, "Clan data has not been downloaded yet", Collections.emptyList());
		}
		var account = directory.account(query);
		if (account == null)
		{
			return new MemberLookup(query, query, Standing.UNCHECKED, false, "Not a clan member", Collections.emptyList());
		}
		var details = new ArrayList<String>();
		if (inGameRank != null)
		{
			details.add("Rank: " + inGameRank);
		}
		addEarnings(details, account.getOwner());
		addOtherAlts(details, account.getOwner(), account);
		return new MemberLookup(query, account.getRsn(), account.isAlt() ? Standing.ALT : Standing.MEMBER, false, summaryOf(account), details);
	}

	/**
	 * What staff may see: the profile, the ranks, the dates and any blacklist entry.
	 *
	 * @param roster the in-game clan member list, or null when it cannot be read
	 */
	static MemberLookup find(String query, ClanDirectory directory, List<RosterMember> roster, LocalDate today)
	{
		var known = directory.known(query);
		var account = directory.account(query);
		var blacklisted = known != null && known.isBlacklisted();
		var details = new ArrayList<String>();
		String name;
		Standing standing;
		String summary;

		if (account == null)
		{
			name = known == null ? query : known.getRsn();
			standing = Standing.of(known);
			summary = known == null ? "Not in the clan records" : standing.getLabel();
			addInGameRank(details, name, roster);
		}
		else
		{
			var owner = account.getOwner();
			name = account.getRsn();
			standing = account.isAlt() ? Standing.ALT : Standing.MEMBER;
			summary = summaryOf(account);
			details.add(account.getExpectedRank() == null ? "Rank is not set by points" : "Should be " + account.getExpectedRank());
			addInGameRank(details, name, roster);
			addEarnings(details, owner);
			addOtherAlts(details, owner, account);
			var joined = Inactivity.toDate(owner.getJoinedAt());
			if (joined != null)
			{
				details.add("Joined Discord " + joined);
			}
			var lastActivity = Inactivity.toDate(owner.getLastActivityAt());
			details.add(lastActivity == null
				? "No recorded activity"
				: "Last activity " + lastActivity + " (" + ChronoUnit.DAYS.between(lastActivity, today) + " days ago)");
		}

		if (blacklisted)
		{
			var reason = known.getBlacklistReason() == null ? "" : known.getBlacklistReason().trim();
			details.add(reason.isEmpty() ? "Blacklisted" : "Blacklisted: " + reason);
		}
		return new MemberLookup(query, name, standing, blacklisted, summary, details);
	}


	private static String summaryOf(ClanDirectory.Account account)
	{
		return account.isAlt() ? "Alt of " + account.getOwner().getRsn() : "Clan member";
	}

	private static void addEarnings(List<String> details, ApiMember owner)
	{
		if (owner.getPoints() != null)
		{
			details.add("Points: " + owner.getPoints() + (owner.getClanPoints() == null ? "" : ", clan points: " + owner.getClanPoints()));
		}
		if (owner.getSlayerTasksCompleted() != null)
		{
			details.add("Slayer tasks: " + owner.getSlayerTasksCompleted());
		}
	}

	private static void addInGameRank(List<String> details, String name, List<RosterMember> roster)
	{
		if (roster == null)
		{
			return;
		}
		var wanted = Names.normalize(name);
		details.add(roster.stream()
			.filter(member -> Names.normalize(member.getRsn()).equals(wanted))
			.findFirst()
			.map(member -> "In game: " + member.getRank())
			.orElse("Not in the in-game clan"));
	}

	private static void addOtherAlts(List<String> details, ApiMember owner, ClanDirectory.Account account)
	{
		var alts = owner.getAlts().stream()
			.map(ApiMember.ApiAlt::getRsn)
			.filter(rsn -> !Names.normalize(rsn).equals(Names.normalize(account.getRsn())))
			.collect(Collectors.toList());
		if (!alts.isEmpty())
		{
			details.add((account.isAlt() ? "Other alts: " : "Alts: ") + String.join(", ", alts));
		}
	}
}
