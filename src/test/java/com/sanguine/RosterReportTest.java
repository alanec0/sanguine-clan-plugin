package com.sanguine;

import static com.sanguine.Fixtures.inGame;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class RosterReportTest
{
	@Test
	public void listsWrongRanksStrangersAndAbsentees()
	{
		var report = RosterReport.compare(Arrays.asList(
			inGame("Main One", "Natural"),
			inGame("Alt One", "sage"),
			inGame("Staff Guy", "Owner"),
			inGame("Staff Alt", "No title"),
			inGame("New Person", "Recruit"),
			inGame("Lurker", "Recruit"),
			inGame("Who Dis", "Recruit")), Fixtures.directory());

		// the alt already holds Sage (case aside); staff have no expected rank, so are never listed
		assertEquals(
			Collections.singletonList(new RosterReport.RankMismatch("Main One", "Natural", "Sage", null)),
			report.getRankMismatches());
		// an applicant waiting to be verified is expected; someone merely in the Discord is not
		assertEquals(Arrays.asList("Lurker", "Who Dis"), report.getUnknownInClan());
		assertEquals(Collections.singletonList("Not Joined"), report.getMissingFromClan());
	}

	@Test
	public void aRankChangeForAnAltNamesItsOwner()
	{
		var report = RosterReport.compare(
			Arrays.asList(inGame("Main One", "Natural"), inGame("Alt One", "No title")), Fixtures.directory());

		assertEquals(Arrays.asList(
			new RosterReport.RankMismatch("Alt One", "No title", "Sage", "Main One"),
			new RosterReport.RankMismatch("Main One", "Natural", "Sage", null)), report.getRankMismatches());
		assertEquals("Alt One (alt of Main One): No title -> Sage\nMain One: Natural -> Sage", report.rankChangesAsText());
	}

	@Test
	public void renamesAndDeparturesFromTheApiExplainStrangersAndAbsentees()
	{
		var directory = Fixtures.directory(Fixtures.rosterCheck(
			Arrays.asList(
				Fixtures.renamed("Staff Guy", "New Name", false),
				// the API's roster is older than this one: the new name is not in the clan
				Fixtures.renamed("Alt One", "Never Seen", true),
				// or the old name is back in it, so the new one is someone else
				Fixtures.renamed("Main One", "Who Dis", false)),
			// Main One has come back since the API's roster
			"Not Joined", "Main One"));

		var report = RosterReport.compare(
			Arrays.asList(inGame("Main One", "Sage"), inGame("new_name", "Owner"), inGame("Who Dis", "Recruit")), directory);

		assertEquals(Collections.singletonList(new RosterReport.NameChange("Staff Guy", "New Name", false, null)), report.getNameChanges());
		assertEquals(Collections.singletonList("Not Joined"), report.getLeftClan());
		assertEquals(Collections.singletonList("Who Dis"), report.getUnknownInClan());
		assertEquals(Collections.emptyList(), report.getMissingFromClan());
	}

	@Test
	public void aRenamedAltComesWithTheCommandThatRecordsIt()
	{
		assertEquals("/renamealt user:42 oldname:Alt One newname:New Alt",
			new RosterReport.NameChange("Alt One", "New Alt", true, "42").command());
		// a main's record is their Discord nickname, which no command sets
		assertNull(new RosterReport.NameChange("Main One", "New Main", false, "42").command());
	}

	@Test
	public void blacklistedAccountsInTheClanAreListedWithTheReason()
	{
		var report = RosterReport.compare(
			Arrays.asList(inGame("Not Joined", "Natural"), inGame("No Reason", "Recruit"), inGame("Main One", "Sage")),
			Fixtures.directory());

		assertEquals(Arrays.asList(
			new RosterReport.Blacklisted("No Reason", ""),
			new RosterReport.Blacklisted("Not Joined", "left the clan")), report.getBlacklistedInClan());
	}
}
