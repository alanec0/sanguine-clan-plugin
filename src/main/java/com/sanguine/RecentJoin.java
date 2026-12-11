package com.sanguine;

import com.sanguine.api.RosterMember;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Value;

/** An account that joined the in-game clan in the last few days, with what the clan's records say it is. */
@Value
class RecentJoin
{
	static final int DAYS = 7;

	String name;
	LocalDate joined;
	long daysAgo;
	Standing standing;

	String describe()
	{
		return "Joined " + joined + " (" + (daysAgo == 0 ? "today" : daysAgo == 1 ? "yesterday" : daysAgo + " days ago") + ")";
	}

	/** The accounts of the roster that joined within {@link #DAYS} days, the newest first. */
	static List<RecentJoin> find(List<RosterMember> roster, ClanDirectory directory, LocalDate today)
	{
		return roster.stream()
			.filter(member -> member.getJoinedDate() != null)
			.map(member ->
			{
				var joined = LocalDate.parse(member.getJoinedDate());
				// the game's day can be ahead of this machine's
				var daysAgo = Math.max(0, ChronoUnit.DAYS.between(joined, today));
				return new RecentJoin(member.getRsn(), joined, daysAgo, Standing.of(directory.known(member.getRsn())));
			})
			.filter(join -> join.getDaysAgo() <= DAYS)
			.sorted(Comparator.comparing(RecentJoin::getJoined).reversed().thenComparing(RecentJoin::getName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());
	}
}
