package com.sanguine;

import com.sanguine.api.ApiMember;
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
	/** Whether the name is a clan member's main or registered alt. */
	boolean member;
	/** e.g. "Clan member", "Alt of Zezima", "Not a clan member". */
	String summary;
	List<String> details;

	/**
	 * @param directory null before the first download
	 * @param inGameRank the account's rank in the in-game clan; null when the game lists none
	 */
	static MemberLookup profile(String query, ClanDirectory directory, String inGameRank)
	{
		if (directory == null)
		{
			return new MemberLookup(query, query, false, "Clan data has not been downloaded yet", Collections.emptyList());
		}
		var account = directory.account(query);
		if (account == null)
		{
			return new MemberLookup(query, query, false, "Not a clan member", Collections.emptyList());
		}
		var owner = account.getOwner();
		var details = new ArrayList<String>();
		if (inGameRank != null)
		{
			details.add("Rank: " + inGameRank);
		}
		if (owner.getPoints() != null)
		{
			details.add("Points: " + owner.getPoints() + (owner.getClanPoints() == null ? "" : ", clan points: " + owner.getClanPoints()));
		}
		if (owner.getSlayerTasksCompleted() != null)
		{
			details.add("Slayer tasks: " + owner.getSlayerTasksCompleted());
		}
		addOtherAlts(details, owner, account);
		return new MemberLookup(query, account.getRsn(), true, account.isAlt() ? "Alt of " + owner.getRsn() : "Clan member", details);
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
