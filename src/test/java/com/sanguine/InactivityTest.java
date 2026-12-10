package com.sanguine;

import static com.sanguine.Fixtures.TODAY;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class InactivityTest
{
	private static List<String> names(List<Inactivity.Entry> entries)
	{
		return entries.stream().map(Inactivity.Entry::getName).collect(Collectors.toList());
	}

	@Test
	public void listsMembersInTheClanWithNothingRecordedForLongEnoughQuietestFirst()
	{
		var quiet = Inactivity.find(Fixtures.datedRoster(), Fixtures.datedDirectory(), 60, TODAY);

		// Never Active is in the clan through an alt, and is counted from the day they joined
		assertEquals(Arrays.asList("Never Active", "Quiet Main"), names(quiet));
		assertEquals("Nothing recorded since joining 2026-01-10 (331 days ago)", quiet.get(0).describe());
		assertEquals("Last activity 2026-08-01 (128 days ago)", quiet.get(1).describe());
	}

	@Test
	public void leavesOutMembersNotInGameAndMembersWithNoDates()
	{
		var quiet = Inactivity.find(Fixtures.datedRoster(), Fixtures.datedDirectory(), 7, TODAY);

		assertEquals(Arrays.asList("Never Active", "Quiet Main", "New Joiner", "Active Main"), names(quiet));
	}

	@Test
	public void datesFromTheApiAreReadAsUtcDaysAndRubbishIsIgnored()
	{
		assertEquals(LocalDate.parse("2026-11-30"), Inactivity.toDate("2026-11-30T23:30:00.000Z"));
		assertNull(Inactivity.toDate("last tuesday"));
		assertNull(Inactivity.toDate(null));
	}
}
