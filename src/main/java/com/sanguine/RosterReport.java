package com.sanguine;

import com.sanguine.api.RosterMember;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Value;

/** The in-game clan member list compared with the clan's records. */
@Value
class RosterReport
{
	@Value
	static class RankMismatch
	{
		String name;
		String currentRank;
		String expectedRank;
		/** The owner's main name when the account is a registered alt. */
		String altOf;

		String change()
		{
			return currentRank + " -> " + expectedRank;
		}
	}

	@Value
	static class Blacklisted
	{
		String name;
		/** May be empty. */
		String reason;
	}

	@Value
	static class NameChange
	{
		String oldName;
		String newName;
		boolean alt;
	}

	/** Accounts whose in-game rank is not the one their points earn. */
	List<RankMismatch> rankMismatches;
	List<Blacklisted> blacklistedInClan;
	/** Unrecorded accounts in the clan that are probably a recorded one under a new name. */
	List<NameChange> nameChanges;
	/** Verified members whose main was in the in-game clan before and is gone now. */
	List<String> leftClan;
	/** Accounts in the in-game clan that no record explains. */
	List<String> unknownInClan;
	/** Verified members whose main is not in the in-game clan and is in neither list above. */
	List<String> missingFromClan;
	/**
	 * Whether the API's roster check could not be loaded. Accounts that changed name or left
	 * are then not told apart: they are in the last two lists.
	 */
	boolean unchecked;

	static RosterReport compare(List<RosterMember> roster, ClanDirectory directory)
	{
		var mismatches = new ArrayList<RankMismatch>();
		var unknown = new ArrayList<String>();
		var blacklisted = new ArrayList<Blacklisted>();
		var inClan = new HashSet<String>();

		for (var member : roster)
		{
			var name = member.getRsn();
			inClan.add(Names.normalize(name));

			var known = directory.known(name);
			if (known != null && known.isBlacklisted())
			{
				blacklisted.add(new Blacklisted(name, known.getBlacklistReason() == null ? "" : known.getBlacklistReason().trim()));
			}

			var account = directory.account(name);
			if (account == null)
			{
				// an applicant who has been invited but not verified yet is expected here
				if (Standing.of(known) != Standing.APPLICANT)
				{
					unknown.add(name);
				}
			}
			else if (account.getExpectedRank() != null && !account.getExpectedRank().equalsIgnoreCase(member.getRank()))
			{
				mismatches.add(new RankMismatch(name, member.getRank(), account.getExpectedRank(),
					account.isAlt() ? account.getOwner().getRsn() : null));
			}
		}

		var missing = new ArrayList<String>();
		for (var member : directory.getMembers())
		{
			if (!inClan.contains(Names.normalize(member.getRsn())))
			{
				missing.add(member.getRsn());
			}
		}

		// The API checked the roster it was last sent, which may be older than this one, so
		// only what still shows here is taken from it.
		var nameChanges = new ArrayList<NameChange>();
		for (var change : directory.getNameChanges())
		{
			if (!inClan.contains(Names.normalize(change.getOldRsn())) && removeName(unknown, change.getNewRsn()))
			{
				removeName(missing, change.getOldRsn());
				nameChanges.add(new NameChange(change.getOldRsn(), change.getNewRsn(), change.isAlt()));
			}
		}
		var left = new ArrayList<String>();
		for (var departed : directory.getLeftClan())
		{
			if (removeName(missing, departed))
			{
				left.add(departed);
			}
		}

		mismatches.sort(Comparator.comparing(RankMismatch::getName, String.CASE_INSENSITIVE_ORDER));
		blacklisted.sort(Comparator.comparing(Blacklisted::getName, String.CASE_INSENSITIVE_ORDER));
		nameChanges.sort(Comparator.comparing(NameChange::getNewName, String.CASE_INSENSITIVE_ORDER));
		left.sort(String.CASE_INSENSITIVE_ORDER);
		unknown.sort(String.CASE_INSENSITIVE_ORDER);
		missing.sort(String.CASE_INSENSITIVE_ORDER);
		return new RosterReport(mismatches, blacklisted, nameChanges, left, unknown, missing, directory.isRosterCheckFailed());
	}

	private static boolean removeName(List<String> names, String name)
	{
		var wanted = Names.normalize(name);
		return names.removeIf(candidate -> Names.normalize(candidate).equals(wanted));
	}

	/** One line per rank change, e.g. "Alt One (alt of Main One): Natural -> Sage". */
	String rankChangesAsText()
	{
		return rankMismatches.stream()
			.map(m -> m.getName() + (m.getAltOf() == null ? "" : " (alt of " + m.getAltOf() + ")") + ": " + m.change())
			.collect(Collectors.joining("\n"));
	}
}
