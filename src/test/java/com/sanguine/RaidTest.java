package com.sanguine;

import java.util.List;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class RaidTest
{
	private final Client client = mock(Client.class);

	@Test
	public void aCompletedRaidIsNamedAsTheGameNamesItWithItsMode()
	{
		assertEquals(Optional.of(new Raid.Completion(Raid.THEATRE_OF_BLOOD, "Theatre of Blood: Hard Mode")),
			Raid.completedIn("Your completed Theatre of Blood: Hard Mode count is: 1,205."));
		assertEquals(Optional.of(new Raid.Completion(Raid.CHAMBERS_OF_XERIC, "Chambers of Xeric Challenge Mode")),
			Raid.completedIn("Your completed Chambers of Xeric Challenge Mode count is: 12."));
		assertEquals(Optional.of(new Raid.Completion(Raid.TOMBS_OF_AMASCUT, "Tombs of Amascut")),
			Raid.completedIn("Your completed Tombs of Amascut count is: 40."));
		assertEquals(Optional.of(new Raid.Completion(Raid.FRACTURED_ARCHIVE, "Fractured Archive")),
			Raid.completedIn("Your completed Fractured Archive count is: 2."));
		// the count coloured with a marker, which is not a tag and so is still in the line
		assertEquals(Optional.of(new Raid.Completion(Raid.FRACTURED_ARCHIVE, "Fractured Archive")),
			Raid.completedIn("Your completed Fractured Archive count is: @mes_hl_red@5."));
		assertEquals(Optional.of(new Raid.Completion(Raid.FRACTURED_ARCHIVE, "Fractured Archive")),
			Raid.completedIn("Your completed Fractured Archive count is:@mes_hl_red@5"));
	}

	@Test
	public void noOtherMessageIsACompletedRaid()
	{
		assertEquals(Optional.empty(), Raid.completedIn("Your Zulrah kill count is: 5."));
		assertEquals(Optional.empty(), Raid.completedIn("Your completed Hallowed Sepulchre count is: 5."));
		assertEquals(Optional.empty(), Raid.completedIn("Theatre of Blood total completion time: 25:28.80"));
		assertEquals(Optional.empty(), Raid.completedIn("lol Your completed Theatre of Blood count is: 5."));
	}

	@Test
	public void aRaidsOverallTimeIsReadAsTheGamePrintsIt()
	{
		assertEquals(Optional.of("24:40.20"), Raid.overallTimeIn("Theatre of Blood total completion time: 24:40.20. Personal best: 20:45.00"));
		assertEquals(Optional.of("25:01"), Raid.overallTimeIn("Tombs of Amascut: Expert Mode total completion time: 25:01 (new personal best)"));
		assertEquals(Optional.of("2:25.80"), Raid.overallTimeIn("The Fractured Archive: Total completion time: 2:25.80 (new personal best)"));
		assertEquals(Optional.of("1:02:25.80"), Raid.overallTimeIn("The Fractured Archive: Total completion time: @mes_hl_red@1:02:25.80 (new personal best)"));
		assertEquals(Optional.of("37:04.20"),
			Raid.overallTimeIn("Congratulations - your raid is complete!Team size: 3 players Duration: 37:04.20 (new personal best)"));
	}

	@Test
	public void aChambersTeamSizeIsReadWhenTheGameGivesItAsOneNumber()
	{
		assertEquals(Optional.of(3), Raid.teamSizeIn("Congratulations - your raid is complete!Team size: 3 players Duration: 37:04.20 (new personal best)"));
		assertEquals(Optional.empty(), Raid.teamSizeIn("Congratulations - your raid is complete!Team size: Solo Duration: 37:04 Personal best: 30:00"));
		assertEquals(Optional.empty(), Raid.teamSizeIn("Congratulations - your raid is complete!Team size: 11-15 players Duration: 37:04 Personal best: 30:00"));
		assertEquals(Optional.empty(), Raid.teamSizeIn("Theatre of Blood total completion time: 24:40.20. Personal best: 20:45.00"));
	}

	@Test
	public void theTimeOfARaidsRoomsAloneIsReadApartFromItsOverallTime()
	{
		var theatre = "Wave 'The Final Challenge' (Normal Mode) complete!Duration: 2:42Theatre of Blood completion time: 17:00.20 (new personal best)";
		var tombs = "Challenge complete: The Wardens. Duration: 8:30Tombs of Amascut: Expert Mode challenge completion time: 22:10. Personal best: 21:00";

		assertEquals(Optional.of("17:00.20"), Raid.challengeTimeIn(theatre));
		assertEquals(Optional.of("22:10"), Raid.challengeTimeIn(tombs));
		assertEquals(Optional.empty(), Raid.overallTimeIn(theatre));
		assertEquals(Optional.empty(), Raid.overallTimeIn(tombs));
		assertEquals(Optional.empty(), Raid.challengeTimeIn("Theatre of Blood total completion time: 24:40.20. Personal best: 20:45.00"));
		assertEquals(Optional.empty(), Raid.challengeTimeIn("The Fractured Archive: Total completion time: 2:25.80 (new personal best)"));
	}

	@Test
	public void aBossFightsTimeIsNoRaidTime()
	{
		assertEquals(Optional.empty(), Raid.overallTimeIn("Fight duration: 1:23.40 (new personal best)"));
		assertEquals(Optional.empty(), Raid.challengeTimeIn("Fight duration: 1:23.40 (new personal best)"));
	}

	@Test
	public void onlyATombsOfAmascutRaidHasALevel()
	{
		when(client.getVarbitValue(VarbitID.TOA_CLIENT_RAID_LEVEL)).thenReturn(385);

		assertEquals(Integer.valueOf(385), Raid.TOMBS_OF_AMASCUT.level(client));
		assertNull(Raid.THEATRE_OF_BLOOD.level(client));
	}

	@Test
	public void anEntryModeIsNoCompletedRaid()
	{
		assertEquals(Optional.empty(), Raid.completedIn("Your completed Tombs of Amascut: Entry Mode count is: 3."));
		assertEquals(Optional.empty(), Raid.completedIn("Your completed Theatre of Blood: Entry Mode count is: 3."));
	}

	@Test
	public void aPartyIsReadFromTheNamesTheRaidsOwnInterfaceHolds()
	{
		when(client.getVarcStrValue(VarClientID.TOB_CLIENT_NAME0)).thenReturn("Main\u00a0One");
		when(client.getVarcStrValue(VarClientID.TOB_CLIENT_NAME1)).thenReturn("Team_Mate");
		when(client.getVarcStrValue(VarClientID.TOB_CLIENT_NAME2)).thenReturn("");

		assertEquals(List.of("Main One", "Team Mate"), Raid.THEATRE_OF_BLOOD.party(client));
	}

	@Test
	public void aChambersPartyIsReadFromTheRaidingPartyList()
	{
		var named = mock(Widget.class);
		when(named.getName()).thenReturn("<col=ff9040>Main One</col>");
		var unnamed = mock(Widget.class);
		when(unnamed.getName()).thenReturn("");
		var list = mock(Widget.class);
		when(list.getChildren()).thenReturn(new Widget[]{named, unnamed, unnamed});
		when(client.getWidget(InterfaceID.RaidsSidepanel.LIST)).thenReturn(list);

		assertEquals(List.of("Main One"), Raid.CHAMBERS_OF_XERIC.party(client));
	}

	@Test
	public void aRaidingPartyListThatIsNotShowingIsNotRead()
	{
		// the client keeps the list of a tab it showed earlier, perhaps in another raid
		var named = mock(Widget.class);
		when(named.getName()).thenReturn("<col=ff9040>Earlier Mate</col>");
		var list = mock(Widget.class);
		when(list.getChildren()).thenReturn(new Widget[]{named});
		when(list.isHidden()).thenReturn(true);
		when(client.getWidget(InterfaceID.RaidsSidepanel.LIST)).thenReturn(list);

		assertEquals(List.of(), Raid.CHAMBERS_OF_XERIC.party(client));
	}

	@Test
	public void aPartyTheClientDoesNotHoldIsEmpty()
	{
		assertEquals(List.of(), Raid.CHAMBERS_OF_XERIC.party(client));
		assertEquals(List.of(), Raid.TOMBS_OF_AMASCUT.party(client));
	}

	@Test
	public void aRaidIsKnownByItsMetricInAnyMode()
	{
		assertTrue(Raid.THEATRE_OF_BLOOD.runs("theatre_of_blood_hard_mode"));
		assertTrue(Raid.CHAMBERS_OF_XERIC.runs("chambers_of_xeric"));
		assertFalse(Raid.TOMBS_OF_AMASCUT.runs("theatre_of_blood"));
	}

	@Test
	public void aRaidBeginsWithItsGameMessage()
	{
		assertEquals(Optional.of(Raid.FRACTURED_ARCHIVE), Raid.begunIn("You enter the Archive..."));
		assertEquals(Optional.of(Raid.TOMBS_OF_AMASCUT), Raid.begunIn("You enter the Tombs of Amascut (Expert Mode)..."));
		assertEquals(Optional.of(Raid.TOMBS_OF_AMASCUT), Raid.begunIn("You enter the Tombs of Amascut..."));
		assertEquals(Optional.of(Raid.CHAMBERS_OF_XERIC), Raid.begunIn("The raid has begun!"));
		assertEquals(Optional.empty(), Raid.begunIn("Challenge started: Archive Guardian."));
		assertTrue(Raid.chambersBegunIn("The raid has begun!"));
		assertFalse(Raid.chambersBegunIn("You enter the Archive..."));
	}
}
