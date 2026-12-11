package com.sanguine;

import java.util.Arrays;
import java.util.Collections;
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
	public void aMainWinsOverAnAltRegisteredUnderTheSameName()
	{
		var directory = Fixtures.directory(
			Arrays.asList(Fixtures.member("Owner", "Sage", "Shared"), Fixtures.member("Shared", "Myth")),
			Collections.emptyList());

		assertFalse(directory.account("Shared").isAlt());
		assertEquals("Myth", directory.account("Shared").getExpectedRank());
	}
}
