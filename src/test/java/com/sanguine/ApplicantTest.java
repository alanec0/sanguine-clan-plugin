package com.sanguine;

import com.sanguine.api.ApiKnownName;
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class ApplicantTest
{
	private static ApiKnownName applicant(String rsn, String discordId)
	{
		return Fixtures.with(Fixtures.known(rsn, ApiKnownName.KIND_APPLICANT), "discordId", discordId);
	}

	private static final ClanDirectory DIRECTORY = Fixtures.directory(Collections.emptyList(), Arrays.asList(
		applicant("Gone Quiet", "1"),
		applicant("At The Door", "2"),
		applicant("Let In", "3"),
		applicant("No Id", null),
		Fixtures.known("Lurker", ApiKnownName.KIND_DISCORD)));

	@Test
	public void listsThoseToConfirmFirstThenThoseInTheChat()
	{
		var applicants = Applicant.find(DIRECTORY,
			Collections.singletonList(Fixtures.inGame("let_in", "Recruit")),
			Collections.singletonList(GuestEntry.of("At The Door", 330, DIRECTORY)));

		assertEquals(Arrays.asList("Let In", "At The Door", "Gone Quiet", "No Id"),
			applicants.stream().map(Applicant::getName).collect(Collectors.toList()));
		assertEquals(Arrays.asList(
			"In the clan in game: needs /confirm",
			"In the clan chat now, not confirmed yet",
			"Applied, not confirmed yet",
			"Applied, not confirmed yet"), applicants.stream().map(Applicant::describe).collect(Collectors.toList()));
	}

	@Test
	public void offersTheConfirmCommandOnlyForThoseInTheClan()
	{
		var applicants = Applicant.find(DIRECTORY,
			Arrays.asList(Fixtures.inGame("Let In", "Recruit"), Fixtures.inGame("No Id", "Recruit")), null);

		assertEquals("/confirm user:3", applicants.get(0).command());
		assertNull(applicants.get(1).command());
		assertNull(applicants.get(2).command());
	}

	@Test
	public void listsThemAllWithNoRosterOrChatToGoBy()
	{
		assertEquals(4, Applicant.find(DIRECTORY, null, null).size());
	}
}
