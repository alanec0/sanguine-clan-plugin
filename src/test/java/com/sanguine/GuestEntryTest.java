package com.sanguine;

import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class GuestEntryTest
{
	private static GuestEntry guest(String name)
	{
		return GuestEntry.of(name, 330, Fixtures.directory());
	}

	@Test
	public void guestsAreLabelledFromTheRecords()
	{
		assertEquals("Member's alt (Main One)", guest("Alt One").describe());
		assertEquals(Standing.MEMBER, guest("staff guy").getStanding());
		assertEquals(Standing.APPLICANT, guest("New Person").getStanding());
		assertEquals(Standing.DISCORD, guest("Lurker").getStanding());
		assertEquals("Unknown", guest("Who Dis").describe());
	}

	@Test
	public void blacklistedGuestsCarryTheReason()
	{
		assertEquals("Blacklisted: scammed", guest("bad egg").describe());
		assertEquals("Blacklisted", guest("No Reason").describe());
		// a member can be on the list too
		assertEquals("Clan member, blacklisted: left the clan", guest("Not Joined").describe());
	}

	@Test
	public void strangersAndBlacklistedNamesAreTheOnesWorthALook()
	{
		assertTrue(guest("Who Dis").isConcerning());
		assertTrue(guest("Bad Egg").isConcerning());
		assertTrue(guest("Not Joined").isConcerning());
		// an applicant in the chat is someone to invite
		assertTrue(guest("New Person").isConcerning());
		assertFalse(guest("Alt One").isConcerning());
		assertFalse(guest("Lurker").isConcerning());
	}


	@Test
	public void aKindThisBuildDoesNotKnowStillCountsAsKnown()
	{
		var directory = Fixtures.directory(Collections.emptyList(),
			Collections.singletonList(Fixtures.known("Future", "friend-of-clan")));

		assertEquals(Standing.DISCORD, GuestEntry.of("Future", 0, directory).getStanding());
	}
}
