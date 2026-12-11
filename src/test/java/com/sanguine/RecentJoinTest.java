package com.sanguine;

import static com.sanguine.Fixtures.TODAY;
import com.sanguine.api.RosterMember;
import java.util.Arrays;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class RecentJoinTest
{
	@Test
	public void listsTheAccountsThatJoinedInTheLastWeekNewestFirstWithWhatTheRecordsSay()
	{
		var joins = RecentJoin.find(Arrays.asList(
			Fixtures.inGame("Main One", "Sage"),
			new RosterMember("Alt_One", "Sage", "2026-11-30"),
			new RosterMember("New Person", "Recruit", "2026-12-06"),
			new RosterMember("Who Dis", "Recruit", "2026-12-07"),
			new RosterMember("A Week And A Day", "Recruit", "2026-11-29"),
			new RosterMember("No Date", "Recruit", null)), Fixtures.directory(), TODAY);

		assertEquals(Arrays.asList("Who Dis", "New Person", "Alt_One"), joins.stream().map(RecentJoin::getName).collect(Collectors.toList()));
		assertEquals(Arrays.asList(Standing.UNKNOWN, Standing.APPLICANT, Standing.ALT), joins.stream().map(RecentJoin::getStanding).collect(Collectors.toList()));
		assertEquals(Arrays.asList("Joined 2026-12-07 (today)", "Joined 2026-12-06 (yesterday)", "Joined 2026-11-30 (7 days ago)"),
			joins.stream().map(RecentJoin::describe).collect(Collectors.toList()));
	}

	@Test
	public void aJoinDatedTomorrowByTheGamesClockCountsAsToday()
	{
		var joins = RecentJoin.find(Arrays.asList(new RosterMember("Who Dis", "Recruit", "2026-12-08")), Fixtures.directory(), TODAY);

		assertEquals("Joined 2026-12-08 (today)", joins.get(0).describe());
	}
}
