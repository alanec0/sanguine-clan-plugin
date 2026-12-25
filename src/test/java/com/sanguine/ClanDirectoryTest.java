package com.sanguine;

import com.sanguine.api.ApiMember;
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ClanDirectoryTest
{
	@Test
	public void namesCompareTheWayTheGameDoes()
	{
		assertEquals("iron man btw", Names.normalize("Iron_Man-BTW"));
		assertEquals("iron man btw", Names.normalize("  Iron Man  btw "));
	}

	@Test
	public void findsMainsAndAltsWhateverTheSpelling()
	{
		var directory = Fixtures.directory();

		var alt = directory.account("alt one");
		assertTrue(alt.isAlt());
		assertEquals("Main One", alt.getOwner().getRsn());
		assertEquals("Sage", alt.getExpectedRank());

		assertFalse(directory.account("MAIN ONE").isAlt());
		assertNull(directory.account("Lurker"));
		assertEquals("scammed", directory.known("bad_egg").getBlacklistReason());
		assertNull(directory.known("Who Dis"));
	}

	@Test
	public void findsTheAccountsThatWentByANameBefore()
	{
		var renamedAlt = Fixtures.with(Fixtures.member("Owner", "Sage"), "alts",
			Arrays.asList(new ApiMember.ApiAlt("New Alt", "Sage", Fixtures.previousNames("Old Name"))));
		var directory = Fixtures.directory(
			Arrays.asList(Fixtures.formerly(Fixtures.member("New Main", "Sage"), "Old_Name", "Older Name"), renamedAlt),
			Collections.emptyList());

		assertEquals(Arrays.asList("New Main", "New Alt"),
			directory.formerly("old name").stream().map(former -> former.getAccount().getRsn()).collect(Collectors.toList()));
		// a name someone went by is not their account
		assertNull(directory.account("Old Name"));
		assertTrue(directory.formerly("New Main").isEmpty());
		// an API older than the name history sends none
		assertTrue(directory.account("Owner").getPreviousNames().isEmpty());
	}

	@Test
	public void aMainWinsOverAnAltRegisteredUnderTheSameName()
	{
		var directory = Fixtures.directory(
			Arrays.asList(Fixtures.member("Owner", "Sage", "Shared"), Fixtures.member("Shared", "Myth")),
			Collections.emptyList());

		assertFalse(directory.account("Shared").isAlt());
		assertEquals("Myth", directory.account("Shared").getExpectedRank());
	}

	@Test
	public void anAccountRegisteredAsMainAndAltIsFoundOnceByItsPreviousName()
	{
		var owner = Fixtures.with(Fixtures.member("Owner", "Sage"), "alts",
			Arrays.asList(new ApiMember.ApiAlt("Shared", "Sage", Fixtures.previousNames("Old Name"))));
		var directory = Fixtures.directory(
			Arrays.asList(owner, Fixtures.formerly(Fixtures.member("Shared", "Myth"), "Old Name")),
			Collections.emptyList());

		assertEquals(1, directory.formerly("Old Name").size());
	}
}
