package com.sanguine;

import com.sanguine.api.ApiApprovalQueue;
import com.sanguine.api.ApiKnownName;
import com.sanguine.api.ApiMember;
import com.sanguine.api.ApiRosterCheck;
import com.sanguine.api.ClanData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;
import lombok.Value;

/** The downloaded records, indexed by in-game name. */
final class ClanDirectory
{
	/** A member's main or registered alt. */
	@Value
	static class Account
	{
		String rsn;
		boolean alt;
		ApiMember owner;
		/** Null when points do not decide the rank. */
		String expectedRank;
		/** Previous names, newest first; empty when none are known. */
		List<String> previousNames;
	}

	/** A previous name and the account that had it. */
	@Value
	static class FormerName
	{
		Account account;
		String name;
	}

	private final Map<String, Account> accounts;
	private final Map<String, List<FormerName>> formerNames;
	private final Map<String, ApiKnownName> knownNames;
	@Getter
	private final List<ApiMember> members;
	@Getter
	private final List<ApiApprovalQueue> approvals;
	/** Probable renames from the API's roster check; empty when there is no check. */
	@Getter
	private final List<ApiRosterCheck.NameChange> nameChanges;
	/** Mains the API's roster check saw leave the clan; empty when there is no check. */
	@Getter
	private final List<String> leftClan;
	/** ISO time of the roster the API checked; null when there is no check. */
	@Getter
	private final String rosterReceivedAt;
	/** Whether the roster check request failed, which is why the two lists above are empty. */
	@Getter
	private final boolean rosterCheckFailed;

	ClanDirectory(ClanData data)
	{
		members = data.getMembers();
		approvals = data.getApprovals();
		rosterCheckFailed = data.isRosterCheckFailed();

		var check = data.getRosterCheck();
		rosterReceivedAt = check == null ? null : check.getRosterReceivedAt();
		nameChanges = check == null ? List.of() : check.getNameChanges();
		leftClan = check == null ? List.of()
			: check.getLeftClan().stream().map(ApiRosterCheck.Departed::getRsn).collect(Collectors.toUnmodifiableList());

		var mains = members.stream()
			.map(member -> new Account(member.getRsn(), false, member, member.getExpectedRank(), namesOf(member.getPreviousNames())));
		var alts = members.stream().flatMap(member -> member.getAlts().stream()
			.map(alt -> new Account(alt.getRsn(), true, member, alt.getExpectedRank(), namesOf(alt.getPreviousNames()))));
		// mains first, so a main wins over an alt registered under the same name
		accounts = Stream.concat(mains, alts)
			.collect(Collectors.toMap(account -> Names.normalize(account.getRsn()), account -> account, (first, second) -> first, LinkedHashMap::new));
		formerNames = accounts.values().stream()
			.flatMap(account -> account.getPreviousNames().stream().map(previous -> new FormerName(account, previous)))
			.collect(Collectors.groupingBy(former -> Names.normalize(former.getName()), Collectors.toUnmodifiableList()));
		knownNames = data.getNames().stream()
			.collect(Collectors.toMap(name -> Names.normalize(name.getRsn()), name -> name, (first, second) -> first));
	}

	/** An API older than the name history sends none. */
	private static List<String> namesOf(List<ApiMember.PreviousName> previous)
	{
		return previous == null ? List.of()
			: previous.stream().map(ApiMember.PreviousName::getName).collect(Collectors.toUnmodifiableList());
	}

	/** Null when the name belongs to no member. */
	Account account(String inGameName)
	{
		return accounts.get(Names.normalize(inGameName));
	}

	/** The accounts that used to have this name. Someone else may have it now. */
	List<FormerName> formerly(String inGameName)
	{
		return formerNames.getOrDefault(Names.normalize(inGameName), List.of());
	}

	/** What the clan knows about this in-game name, member or not; null for a stranger. */
	ApiKnownName known(String inGameName)
	{
		return knownNames.get(Names.normalize(inGameName));
	}

	/** Everyone who applied and has not been confirmed. */
	List<ApiKnownName> applicants()
	{
		return knownNames.values().stream()
			.filter(known -> ApiKnownName.KIND_APPLICANT.equals(known.getKind()))
			.collect(Collectors.toUnmodifiableList());
	}
}
