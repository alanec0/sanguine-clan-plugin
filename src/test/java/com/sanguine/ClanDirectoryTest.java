package com.sanguine;

import java.util.Arrays;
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
		assertEquals("iron man btw", Names.normalize("  Iron Man  btw "));
	}

	@Test
	public void findsMainsAndAltsWhateverTheSpelling()
	{
		var directory = Fixtures.directory();

		var alt = directory.account("active_alt");
		assertTrue(alt.isAlt());
		assertEquals("Active Main", alt.getOwner().getRsn());

		assertFalse(directory.account("ACTIVE MAIN").isAlt());
		assertNull(directory.account("Who Dis"));
	}

	@Test
	public void aMainWinsOverAnAltRegisteredUnderTheSameName()
	{
		var directory = new ClanDirectory(Arrays.asList(Fixtures.member("Owner", "Shared"), Fixtures.member("Shared")));

		assertFalse(directory.account("Shared").isAlt());
		assertEquals("Shared", directory.account("Shared").getOwner().getRsn());
	}
}
