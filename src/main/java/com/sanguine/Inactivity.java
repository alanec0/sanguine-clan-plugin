package com.sanguine;

import com.sanguine.api.ApiMember;
import com.sanguine.api.RosterMember;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.Value;

/**
 * Members in the in-game clan for whom the clan has recorded nothing for a while. It says
 * nothing about time spent in game: someone who plays daily and never submits anything is listed.
 */
final class Inactivity
{
	@Value
	static class Entry
	{
		/** The member's main name. */
		String name;
		/** The day of the last recorded activity, or of joining the Discord when there is none. */
		LocalDate since;
		boolean everActive;
		long days;

		String describe()
		{
			return (everActive ? "Last activity " : "Nothing recorded since joining ") + since + " (" + days + " days ago)";
		}
	}

	private Inactivity()
	{
	}

	/** Members with an account in the roster and nothing recorded for {@code thresholdDays}, quietest first. */
	static List<Entry> find(List<RosterMember> roster, ClanDirectory directory, int thresholdDays, LocalDate today)
	{
		return roster.stream()
			.map(member -> directory.account(member.getRsn()))
			.filter(Objects::nonNull)
			.map(ClanDirectory.Account::getOwner)
			.distinct()
			.map(member -> entry(member, today))
			.filter(entry -> entry != null && entry.getDays() >= thresholdDays)
			.sorted(Comparator.comparingLong(Entry::getDays).reversed().thenComparing(Entry::getName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());
	}

	/** Null for a member with no date at all: nothing can be said either way. */
	private static Entry entry(ApiMember member, LocalDate today)
	{
		var lastActivity = toDate(member.getLastActivityAt());
		var since = lastActivity != null ? lastActivity : toDate(member.getJoinedAt());
		return since == null ? null : new Entry(member.getRsn(), since, lastActivity != null, ChronoUnit.DAYS.between(since, today));
	}

	/** The UTC day of an ISO time from the API, or null when there is none or it cannot be read. */
	static LocalDate toDate(String isoTime)
	{
		if (isoTime == null)
		{
			return null;
		}
		try
		{
			return Instant.parse(isoTime).atZone(ZoneOffset.UTC).toLocalDate();
		}
		catch (DateTimeParseException e)
		{
			return null;
		}
	}
}
