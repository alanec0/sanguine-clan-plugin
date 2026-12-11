package com.sanguine;

import com.sanguine.api.ApiKnownName;
import com.sanguine.api.ApiMember;
import com.sanguine.api.RosterMember;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
		/** Whose account it is; null when the API did not say. */
		String discordId;

		/** The bot command that records the new name; null for a main, whose record is their Discord nickname. */
		String command()
		{
			return alt && discordId != null ? BotCommands.renameAlt(discordId, oldName, newName) : null;
		}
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
		var mismatches = roster.stream()
			.flatMap(member -> Stream.ofNullable(directory.account(member.getRsn()))
				.filter(account -> account.getExpectedRank() != null && !account.getExpectedRank().equalsIgnoreCase(member.getRank()))
				.map(account -> new RankMismatch(member.getRsn(), member.getRank(), account.getExpectedRank(),
					account.isAlt() ? account.getOwner().getRsn() : null)))
			.sorted(Comparator.comparing(RankMismatch::getName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());
		var blacklisted = roster.stream()
			.flatMap(member -> Stream.ofNullable(directory.known(member.getRsn()))
				.filter(ApiKnownName::isBlacklisted)
				.map(known -> new Blacklisted(member.getRsn(), known.getBlacklistReason() == null ? "" : known.getBlacklistReason().trim())))
			.sorted(Comparator.comparing(Blacklisted::getName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());

		var inClan = names(roster.stream().map(RosterMember::getRsn));
		// an applicant who has been invited but not verified yet is expected in the clan
		var unrecorded = roster.stream()
			.map(RosterMember::getRsn)
			.filter(name -> directory.account(name) == null && Standing.of(directory.known(name)) != Standing.APPLICANT)
			.collect(Collectors.toUnmodifiableList());
		var absent = directory.getMembers().stream()
			.map(ApiMember::getRsn)
			.filter(in(inClan).negate())
			.collect(Collectors.toUnmodifiableList());

		// The API checked the roster it was last sent, which may be older than this one, so
		// only what still shows here is taken from it.
		var unrecordedNames = names(unrecorded.stream());
		var nameChanges = directory.getNameChanges().stream()
			.filter(change -> !inClan.contains(Names.normalize(change.getOldRsn())) && unrecordedNames.contains(Names.normalize(change.getNewRsn())))
			.map(change -> new NameChange(change.getOldRsn(), change.getNewRsn(), change.isAlt(), change.getDiscordId()))
			.sorted(Comparator.comparing(NameChange::getNewName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());
		var renamedFrom = names(nameChanges.stream().map(NameChange::getOldName));
		var renamedTo = names(nameChanges.stream().map(NameChange::getNewName));
		var left = directory.getLeftClan().stream()
			.filter(in(names(absent.stream())))
			.filter(in(renamedFrom).negate())
			.sorted(String.CASE_INSENSITIVE_ORDER)
			.collect(Collectors.toUnmodifiableList());
		var unknown = unrecorded.stream()
			.filter(in(renamedTo).negate())
			.sorted(String.CASE_INSENSITIVE_ORDER)
			.collect(Collectors.toUnmodifiableList());
		var missing = absent.stream()
			.filter(in(renamedFrom).negate())
			.filter(in(names(left.stream())).negate())
			.sorted(String.CASE_INSENSITIVE_ORDER)
			.collect(Collectors.toUnmodifiableList());
		return new RosterReport(mismatches, blacklisted, nameChanges, left, unknown, missing, directory.isRosterCheckFailed());
	}

	/** The names in the form they are compared in. */
	private static Set<String> names(Stream<String> names)
	{
		return names.map(Names::normalize).collect(Collectors.toUnmodifiableSet());
	}

	/** Whether a name is one of {@code names}, however it is spelled. */
	private static Predicate<String> in(Set<String> names)
	{
		return name -> names.contains(Names.normalize(name));
	}

	/** One line per rank change, e.g. "Alt One (alt of Main One): Natural -> Sage". */
	String rankChangesAsText()
	{
		return rankMismatches.stream()
			.map(m -> m.getName() + (m.getAltOf() == null ? "" : " (alt of " + m.getAltOf() + ")") + ": " + m.change())
			.collect(Collectors.joining("\n"));
	}
}
