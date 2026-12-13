package com.sanguine;

import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RaidClearTest
{
	private static final List<String> SUBMITTABLE = Arrays.asList(
		"theatre_of_blood", "theatre_of_blood_hard_mode", "chambers_of_xeric_challenge_mode", "tombs_of_amascut_expert");

	@Test
	public void aClearOfARaidSubmitraidTakesIsSpotted()
	{
		assertTrue(RaidClear.isSubmittable("Your completed Theatre of Blood count is: <col=ff0000>45</col>.", SUBMITTABLE));
		assertTrue(RaidClear.isSubmittable("Your completed Theatre of Blood: Hard Mode count is: <col=ff0000>3</col>.", SUBMITTABLE));
		// the game leaves out the colon RuneLite's name has
		assertTrue(RaidClear.isSubmittable("Your completed Chambers of Xeric Challenge Mode count is: <col=ff0000>7</col>.", SUBMITTABLE));
		assertTrue(RaidClear.isSubmittable("Your completed Tombs of Amascut: Expert Mode count is: <col=ff0000>20</col>.", SUBMITTABLE));
	}

	@Test
	public void otherClearsAndMessagesAreNot()
	{
		assertFalse(RaidClear.isSubmittable("Your completed Theatre of Blood: Entry Mode count is: <col=ff0000>2</col>.", SUBMITTABLE));
		// a raid the list leaves out
		assertFalse(RaidClear.isSubmittable("Your completed Chambers of Xeric count is: <col=ff0000>100</col>.", SUBMITTABLE));
		assertFalse(RaidClear.isSubmittable("Your Zulrah kill count is: <col=ff0000>500</col>.", SUBMITTABLE));
		assertFalse(RaidClear.isSubmittable("Your completed Theatre of Blood count is: <col=ff0000>45</col>.", Arrays.asList("not_a_metric")));
	}
}
