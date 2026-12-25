package com.sanguine;

import static com.sanguine.Fixtures.TODAY;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class MemberLookupTest
{
	private static MemberLookup find(String query)
	{
		return MemberLookup.find(query, Fixtures.datedDirectory(), Fixtures.datedRoster(), null, TODAY);
	}

	@Test
	public void aMainShowsItsRanksPointsAltsAndActivity()
	{
		var lookup = find("active main");

		assertEquals("Active Main", lookup.getName());
		assertEquals(Standing.MEMBER, lookup.getStanding());
		assertEquals("Clan member", lookup.getSummary());
		assertEquals(Arrays.asList(
			"Should be Legend",
			"In game: Sage",
			"Drop points: 250, clan points: 40",
			"Slayer tasks: 12",
			"Alts: Active Alt, Second Alt",
			"Joined Discord 2024-01-05",
			"Last activity 2026-11-30 (7 days ago)"), lookup.getDetails());
	}

	@Test
	public void anAltNamesItsOwnerAndShowsTheOwnersRecord()
	{
		var lookup = find("Active_Alt");

		assertEquals("Active Alt", lookup.getName());
		assertEquals(Standing.ALT, lookup.getStanding());
		assertEquals("Alt of Active Main", lookup.getSummary());
		assertEquals(Arrays.asList(
			"Should be Legend",
			"Not in the in-game clan",
			"Drop points: 250, clan points: 40",
			"Slayer tasks: 12",
			"Other alts: Second Alt",
			"Joined Discord 2024-01-05",
			"Last activity 2026-11-30 (7 days ago)"), lookup.getDetails());
	}

	@Test
	public void theRankTheGameListsAnAccountUnderComesFirst()
	{
		assertEquals("Rank: Legend", MemberLookup.profile("Active Alt", Fixtures.datedDirectory(), "Legend", null).getDetails().get(0));
		// nothing the clan does not know is said of anyone else
		assertTrue(MemberLookup.profile("Who Dis", Fixtures.datedDirectory(), "Legend", null).getDetails().isEmpty());
	}

	@Test
	public void aMemberSeesOnlyTheProfile()
	{
		var alt = MemberLookup.profile("Active_Alt", Fixtures.datedDirectory(), null, null);
		assertEquals("Alt of Active Main", alt.getSummary());
		assertEquals(Arrays.asList("Drop points: 250, clan points: 40", "Slayer tasks: 12", "Other alts: Second Alt"), alt.getDetails());

		// nothing of what the clan holds on a member or on anyone else
		var owing = MemberLookup.profile("Quiet Main", Fixtures.datedDirectory(), null, null);
		assertFalse(owing.isBlacklisted());
		assertEquals(Arrays.asList("Drop points: 250, clan points: 40", "Slayer tasks: 12"), owing.getDetails());
		var outsider = MemberLookup.profile("Bad Egg", Fixtures.datedDirectory(), null, null);
		assertEquals("Not a clan member", outsider.getSummary());
		assertFalse(outsider.isBlacklisted());
		assertTrue(outsider.getDetails().isEmpty());
	}

	@Test
	public void aLookupSaysHowOftenTheMemberLookingRaidedWithTheNamesOwner()
	{
		var buddy = Fixtures.with(Fixtures.member("Raid Buddy", "Sage", "Buddy Alt"), "discordId", "7");
		var directory = Fixtures.directory(Arrays.asList(buddy), Collections.emptyList());
		var raids = Fixtures.raids(3, Fixtures.raidPartner("7", "Raid Buddy", 2));
		var line = "Raids with you: 2, last Theatre of Blood";

		// by an alt's name too: the raids are the owner's
		assertTrue(MemberLookup.profile("Buddy Alt", directory, null, raids).getDetails().contains(line));
		assertTrue(MemberLookup.find("Raid Buddy", directory, null, raids, TODAY).getDetails().contains(line));
		assertTrue(MemberLookup.profile("Active Main", Fixtures.datedDirectory(), null, raids).getDetails().stream()
			.noneMatch(detail -> detail.startsWith("Raids with you")));
	}

	@Test
	public void aLookupShowsPreviousNamesAndWhoUsedToHaveTheName()
	{
		var directory = Fixtures.directory(
			Arrays.asList(
				Fixtures.formerly(Fixtures.member("Cow Walk", "Sage"), "Beast", "Busts", "Plank"),
				Fixtures.formerly(Fixtures.member("Busts", "Sage"), "Zebra")),
			Collections.emptyList());

		assertEquals(Arrays.asList("Previous names: Beast, Busts, Plank", "Drop points: 250, clan points: 40", "Slayer tasks: 12"),
			MemberLookup.profile("cow walk", directory, null, null).getDetails());

		// an old name is not the account: whoever has it now is not said to be the member
		var old = MemberLookup.profile("beast", directory, null, null);
		assertEquals("beast", old.getName());
		assertEquals("Not a clan member", old.getSummary());
		assertEquals(Collections.singletonList("Cow Walk used to be Beast"), old.getDetails());
		assertEquals(Collections.singletonList("Cow Walk used to be Beast"), MemberLookup.find("Beast", directory, null, null, TODAY).getDetails());

		// a name that is one member's now and was another's before
		assertEquals(Arrays.asList("Previous names: Zebra", "Cow Walk used to be Busts"),
			MemberLookup.profile("Busts", directory, null, null).getDetails().subList(0, 2));
		assertEquals(Arrays.asList("Should be Sage", "Previous names: Zebra", "Cow Walk used to be Busts"),
			MemberLookup.find("Busts", directory, null, null, TODAY).getDetails().subList(0, 3));
	}

	@Test
	public void aBlacklistedMemberIsFlagged()
	{
		var lookup = find("Quiet Main");

		assertEquals(Standing.MEMBER, lookup.getStanding());
		assertTrue(lookup.isBlacklisted());
		assertEquals("Blacklisted: owes a split", lookup.getDetails().get(lookup.getDetails().size() - 1));
	}

	@Test
	public void someoneWhoIsNotAMemberShowsWhatTheClanKnows()
	{
		var applicant = find("New Person");
		assertEquals("Applicant", applicant.getSummary());
		assertFalse(applicant.isBlacklisted());
		assertEquals(Collections.singletonList("Not in the in-game clan"), applicant.getDetails());

		var blacklisted = find("bad egg");
		assertEquals("Bad Egg", blacklisted.getName());
		assertEquals(Arrays.asList("In game: Recruit", "Blacklisted: scammed"), blacklisted.getDetails());
	}

	@Test
	public void aStrangerIsNotInTheRecords()
	{
		// with no clan list to read, nothing is claimed about the in-game clan
		var stranger = MemberLookup.find("Who Dis", Fixtures.datedDirectory(), null, null, TODAY);

		assertEquals(Standing.UNKNOWN, stranger.getStanding());
		assertEquals("Unknown to the clan", stranger.getSummary());
		assertTrue(stranger.getDetails().isEmpty());
	}

	@Test
	public void nothingIsClaimedBeforeTheDataArrives()
	{
		assertEquals("Clan data has not been downloaded yet", MemberLookup.profile("Anyone", null, null, null).getSummary());
	}
}
