package com.sanguine;

import java.util.Arrays;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class MemberLookupTest
{
	@Test
	public void aMainShowsItsPointsTasksAndAlts()
	{
		var lookup = MemberLookup.profile("active main", Fixtures.directory(), null);

		assertEquals("Active Main", lookup.getName());
		assertTrue(lookup.isMember());
		assertEquals("Clan member", lookup.getSummary());
		assertEquals(Arrays.asList("Points: 250, clan points: 40", "Slayer tasks: 12", "Alts: Active Alt, Second Alt"), lookup.getDetails());
	}

	@Test
	public void anAltNamesItsOwnerAndShowsTheOwnersProfile()
	{
		var lookup = MemberLookup.profile("Active_Alt", Fixtures.directory(), null);

		assertEquals("Active Alt", lookup.getName());
		assertTrue(lookup.isMember());
		assertEquals("Alt of Active Main", lookup.getSummary());
		assertEquals(Arrays.asList("Points: 250, clan points: 40", "Slayer tasks: 12", "Other alts: Second Alt"), lookup.getDetails());
	}

	@Test
	public void theRankTheGameListsAnAccountUnderComesFirst()
	{
		assertEquals("Rank: Legend", MemberLookup.profile("Active Alt", Fixtures.directory(), "Legend").getDetails().get(0));
		// nothing the clan's records do not know is said of anyone else
		assertTrue(MemberLookup.profile("Who Dis", Fixtures.directory(), "Legend").getDetails().isEmpty());
	}

	@Test
	public void aMemberWithoutAltsShowsNone()
	{
		assertEquals(Arrays.asList("Points: 250, clan points: 40", "Slayer tasks: 12"),
			MemberLookup.profile("Quiet Main", Fixtures.directory(), null).getDetails());
	}

	@Test
	public void someoneWhoIsNotAMemberIsSaidNotToBe()
	{
		var outsider = MemberLookup.profile("Who Dis", Fixtures.directory(), null);

		assertEquals("Who Dis", outsider.getName());
		assertFalse(outsider.isMember());
		assertEquals("Not a clan member", outsider.getSummary());
		assertTrue(outsider.getDetails().isEmpty());
	}

	@Test
	public void nothingIsClaimedBeforeTheDataArrives()
	{
		assertEquals("Clan data has not been downloaded yet", MemberLookup.profile("Anyone", null, null).getSummary());
	}
}
