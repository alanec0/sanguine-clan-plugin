package com.sanguine;

import com.sanguine.api.ApiMember;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Value;

/** The downloaded members, indexed by in-game name. */
final class ClanDirectory
{
	/** A member's main or registered alt. */
	@Value
	static class Account
	{
		String rsn;
		boolean alt;
		ApiMember owner;
	}

	private final Map<String, Account> accounts;

	ClanDirectory(List<ApiMember> members)
	{
		var mains = members.stream().map(member -> new Account(member.getRsn(), false, member));
		var alts = members.stream()
			.flatMap(member -> member.getAlts().stream().map(alt -> new Account(alt.getRsn(), true, member)));
		// mains first, so a main wins over an alt registered under the same name
		accounts = Stream.concat(mains, alts)
			.collect(Collectors.toMap(account -> Names.normalize(account.getRsn()), account -> account, (first, second) -> first));
	}

	/** Null when the name belongs to no member. */
	Account account(String inGameName)
	{
		return accounts.get(Names.normalize(inGameName));
	}
}
