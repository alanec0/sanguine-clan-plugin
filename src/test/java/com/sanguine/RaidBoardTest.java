package com.sanguine;

import static com.sanguine.Fixtures.NOW;
import static com.sanguine.Fixtures.raidGroup;
import static com.sanguine.Fixtures.raidGroups;
import static com.sanguine.Fixtures.raidRoles;
import static com.sanguine.Fixtures.raider;
import com.sanguine.MemberOverview.Line;
import com.sanguine.MemberOverview.Tone;
import com.sanguine.api.ApiRaidGroups;
import com.sanguine.api.RaidGroupRequest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.hiscore.HiscoreSkill;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RaidBoardTest
{
	private static RaidBoard board(ApiRaidGroups groups)
	{
		return RaidBoard.of(groups, true, Map.of(), NOW, ZoneOffset.UTC);
	}

	/** A card as it reads from the top: its tags as one line, then each line, a leader marked in brackets and a role after a dash: "Main One (leader) - Melee". */
	private static List<String> texts(RaidBoard.Listing listing)
	{
		return Stream.of(
				Stream.of(String.join(", ", listing.getTags())),
				listing.getDetails().stream().map(Line::getText),
				listing.getMembers().stream().map(member -> member.getName().getText()
					+ member.getName().getAsides().stream().map(aside -> " (" + aside.getText() + ")").collect(Collectors.joining())
					+ (member.getRole() == null ? "" : " - " + member.getRole())),
				listing.getNotes().stream().map(Line::getText))
			.flatMap(lines -> lines)
			.collect(Collectors.toList());
	}

	/** The tone of a line's text, then of each thing after it. */
	private static List<Tone> tones(Line line)
	{
		return Stream.concat(Stream.of(line.getTone()), line.getAsides().stream().map(MemberOverview.Aside::getTone)).collect(Collectors.toList());
	}

	@Test
	public void aGroupSaysWhichWorldItsLeaderIsOnWhenTheClanChatHasThemExceptToTheLeader()
	{
		var theirs = raidGroup("g1", 4, raider("2", "Team_Mate", "nfrz"), raider("3", "Third One", "melee"));
		var led = raidGroup("g2", 4, raider("1", "Main One", "range"));
		// only the leader's world is where the team meets
		var worlds = Map.of("team mate", 416, "third one", 302, "main one", 330);

		var shown = RaidBoard.of(raidGroups(theirs), true, worlds, NOW, ZoneOffset.UTC).getOpen().get(0);
		assertEquals(Arrays.asList("Split", "W416"), shown.getTags());
		// the pointer over the tags is told what that one is
		assertEquals("Leader on world 416", shown.getTagTip());
		var unknown = RaidBoard.of(raidGroups(theirs), true, Map.of("third one", 302), NOW, ZoneOffset.UTC).getOpen().get(0);
		assertEquals(Arrays.asList("Split"), unknown.getTags());
		assertNull(unknown.getTagTip());
		assertEquals(Arrays.asList("Split"), RaidBoard.of(raidGroups(led), true, worlds, NOW, ZoneOffset.UTC).getMine().getTags());
	}

	@Test
	public void aGroupSaysItsRaidLevelWithWhatElseTheTeamAgreed()
	{
		var toa = Fixtures.with(raidGroup("g1", 4, raider("2", "Team Mate", null)), "raid", "Tombs of Amascut (Expert Mode)", "metric", "tombs_of_amascut_expert", "level", 350);

		var listing = board(raidGroups(toa)).getOpen().get(0);

		assertEquals("1 of 4", listing.getFilled());
		assertEquals(Arrays.asList("Level 350", "Split"), listing.getTags());
	}

	@Test
	public void aGroupSaysWhoIsInItAndWhatItNeedsWhereNoButtonDoes()
	{
		var group = Fixtures.with(raidGroup("g1", 4, raider("2", "Old Friend", "nfrz"), raider("3", "New Face", "any")),
			"needs", raidRoles("range", "melee"), "openRoles", raidRoles("range", "melee", "any"));

		var listing = board(raidGroups(group)).getOpen().get(0);

		assertEquals("Theatre Of Blood", listing.getRaid());
		assertEquals(Integer.valueOf(HiscoreSkill.THEATRE_OF_BLOOD.getSpriteId()), listing.getSprite());
		// how full it is stands beside the raid, apart from the lines under them
		assertEquals("2 of 4", listing.getFilled());
		assertEquals(Arrays.asList(
			"Split",
			"Old Friend (leader) - North freeze",
			"New Face - Any role"), texts(listing));
		// the name stands out, and the leader's mark after it is quieter
		assertEquals(Arrays.asList(Tone.STRONG, Tone.QUIET), tones(listing.getMembers().get(0).getName()));
		// someone who cannot join has no buttons to read the open roles from
		assertEquals("Needs Range, Melee", texts(RaidBoard.of(raidGroups(group), false, Map.of(), NOW, ZoneOffset.UTC).getOpen().get(0)).get(3));
		// a role open more than once is said once
		assertEquals("Needs 2 Melee, Range", texts(RaidBoard.of(raidGroups(Fixtures.with(group, "needs", raidRoles("melee", "melee", "range"))), false, Map.of(), NOW, ZoneOffset.UTC)
			.getOpen().get(0)).get(3));
		assertEquals(Arrays.asList("Range", "Melee", "Any role"), listing.getRoles().stream().map(ApiRaidGroups.Role::getLabel).collect(Collectors.toList()));
		assertEquals("range", listing.getRoles().get(0).getId());
	}

	@Test
	public void aRaidWithoutRolesListsNamesOnlyAndFreeForAllSaysSo()
	{
		var group = Fixtures.with(raidGroup("g1", 3, raider("2", "Old Friend", null), raider("4", "Other One", null), raider("5", "Third One", null)),
			"split", false, "openRoles", List.of());

		var mine = board(raidGroups(Fixtures.with(group, "id", "g2", "size", 4, "spotsLeft", 1), raidGroup("g3", 2, raider("1", "Main One", null), raider("2", "Old Friend", null))));

		assertEquals(Arrays.asList("FFA", "Old Friend (leader)", "Other One", "Third One"), texts(mine.getOpen().get(0)));
		assertEquals("3 of 4", mine.getOpen().get(0).getFilled());
		assertTrue(mine.getOpen().get(0).getRoles().isEmpty());
		// a full group only says when it closes
		assertEquals(Arrays.asList("Split", "You lead this group", "Main One (leader)", "Old Friend", "Closes in 30m"), texts(mine.getMine()));
	}

	@Test
	public void aGroupOfAnySizeCountsWhoIsInWithoutATotal()
	{
		var group = Fixtures.with(raidGroup("g1", 4, raider("2", "Old Friend", null), raider("4", "Other One", null)),
			"raid", "Chambers Of Xeric", "size", null, "spotsLeft", 8, "openRoles", List.of());

		var listing = board(raidGroups(group)).getOpen().get(0);

		assertEquals("2 in", listing.getFilled());
		assertEquals(Arrays.asList("Any size", "Split"), listing.getTags());
		// in chat, where nothing else says what the numbers are
		assertEquals("2 in the group", RaidBoard.room(group));
		assertEquals("1 spot left", RaidBoard.room(Fixtures.with(group, "size", 3, "spotsLeft", 1)));
		assertEquals("3 spots left", RaidBoard.room(Fixtures.with(group, "size", 5, "spotsLeft", 3)));
	}

	@Test
	public void theMembersOwnGroupIsApartAndSaysItIsTheirs()
	{
		var board = board(raidGroups(
			raidGroup("g1", 4, raider("2", "Old Friend", "nfrz"), raider("1", "Main One", "range")),
			raidGroup("g2", 4, raider("3", "New Face", "melee")),
			// full, so nothing to join
			raidGroup("g3", 2, raider("4", "Other One", "any"), raider("5", "Third One", "any"))));

		assertEquals("g1", board.getMine().getId());
		assertFalse(board.getMine().isLed());
		assertEquals(new Line("You're in this group", Tone.GOOD), board.getMine().getDetails().get(0));
		assertEquals(Arrays.asList(Tone.STRONG, Tone.YOU), board.getMine().getMembers().stream().map(member -> member.getName().getTone()).collect(Collectors.toList()));
		// when it closes, and what moves that, is said to those in the group
		assertEquals("Closes in 30m unless someone joins", texts(board.getMine()).get(4));
		assertEquals(Arrays.asList("g2"), board.getOpen().stream().map(RaidBoard.Listing::getId).collect(Collectors.toList()));
		// a group they are not in says nothing of the kind: joining it moves its closing time
		assertEquals(Arrays.asList("Split", "New Face (leader) - Melee"), texts(board.getOpen().get(0)));
		// in a group, so none to start or join
		assertFalse(board.isFree());
	}

	@Test
	public void aMemberInNoGroupCanStartOneForAnyRaidTheFinderTakes()
	{
		var board = board(raidGroups(raidGroup("g2", 4, raider("3", "New Face", "melee"))));

		assertNull(board.getMine());
		assertTrue(board.isFree());
		assertEquals(Arrays.asList("Theatre Of Blood", "Chambers Of Xeric", "The Fractured Archive", "Tombs of Amascut (Expert Mode)"), board.getRaids().stream().map(RaidBoard.RaidChoice::toString).collect(Collectors.toList()));
	}

	@Test
	public void aGroupCanBeStartedWithAnIntensityOrWithNone()
	{
		assertEquals(Arrays.asList("Not set", "Learner", "Chill", "Efficient"),
			board(raidGroups()).getIntensities().stream().map(ApiRaidGroups.Intensity::toString).collect(Collectors.toList()));
		assertNull(board(raidGroups()).getIntensities().get(0).getId());
	}

	@Test
	public void theRolesAGroupIsStartedWithGoByItsSizeAndTheChambersTakeAnySize()
	{
		var raids = board(raidGroups()).getRaids();
		var theatre = raids.get(0);
		var chambers = raids.get(1);

		assertEquals(Arrays.asList("2", "3", "4", "5"), theatre.getSizes().stream().map(RaidBoard.Size::toString).collect(Collectors.toList()));
		assertEquals(new RaidBoard.Size(4), theatre.usualSize());
		// a trio has one freeze, a team of four a north and a south, and a duo no roles at all
		assertEquals(raidRoles("melee", "range", "freeze", "any"), theatre.roles(new RaidBoard.Size(3), null));
		assertEquals(raidRoles("melee", "range", "nfrz", "sfrz", "any"), theatre.roles(new RaidBoard.Size(4), null));
		assertTrue(theatre.roles(new RaidBoard.Size(2), null).isEmpty());
		assertEquals("Any role", theatre.roles(new RaidBoard.Size(4), null).get(4).toString());
		assertTrue(theatre.getRoutes().isEmpty());

		assertEquals(Arrays.asList("Any size", "2", "3"), chambers.getSizes().stream().limit(3).map(RaidBoard.Size::toString).collect(Collectors.toList()));
		assertEquals(10, chambers.getSizes().size());
		assertEquals(new RaidBoard.Size(null), chambers.usualSize());
		assertTrue(chambers.roles(chambers.usualSize(), null).isEmpty());
		// only the Tombs of Amascut are started at a raid level
		assertNull(chambers.getLevels());
		assertEquals(new ApiRaidGroups.Levels(300, 600, 5), raids.get(3).getLevels());
	}

	@Test
	public void theFracturedArchiveIsStartedOnARouteWithItsNamedPlaceOrOnNone()
	{
		var archive = board(raidGroups()).getRaids().get(2);
		var five = new RaidBoard.Size(5);

		assertEquals(Arrays.asList("Decide in raid", "Full left", "Full right", "BMX"), archive.getRoutes().stream().map(ApiRaidGroups.Route::toString).collect(Collectors.toList()));
		assertEquals(raidRoles("freeze", "none"), archive.roles(five, archive.getRoutes().get(2)));
		assertEquals(raidRoles("spellbook", "none"), archive.roles(five, archive.getRoutes().get(1)));
		// a team that decides in the raid has no roles, and nothing is sent as its route
		assertTrue(archive.roles(five, RaidBoard.NO_ROUTE).isEmpty());
		assertNull(RaidBoard.NO_ROUTE.getId());
	}

	@Test
	public void aGroupOnARouteNamesItAndItsRooms()
	{
		var group = Fixtures.with(raidGroup("g1", 5, raider("2", "Old Friend", null), raider("4", "Other One", "freeze")),
			"raid", "The Fractured Archive", "route", Fixtures.rightRoute(), "openRoles", raidRoles("none"));

		var listing = board(raidGroups(group)).getOpen().get(0);

		assertEquals(Arrays.asList("Full right, Split", "Bork, Dreadnoth, Xarth", "Old Friend (leader)", "Other One - Freeze"), texts(listing));
		assertEquals(Arrays.asList("No role"), listing.getRoles().stream().map(ApiRaidGroups.Role::getLabel).collect(Collectors.toList()));
	}

	@Test
	public void aTokenThatBelongsToNoMemberOnlyLooks()
	{
		var board = RaidBoard.of(raidGroups(raidGroup("g2", 4, raider("3", "New Face", "melee"))), false, Map.of(), NOW, ZoneOffset.UTC);

		assertFalse(board.isFree());
		assertEquals(Arrays.asList("g2"), board.getOpen().stream().map(RaidBoard.Listing::getId).collect(Collectors.toList()));
	}

	@Test
	public void theMembersOwnChangeShowsBeforeTheApiIsAskedAgain()
	{
		var theirs = raidGroup("g1", 4, raider("2", "Old Friend", "nfrz"));
		var led = raidGroup("g2", 4, raider("1", "Main One", "nfrz"), raider("3", "New Face", "melee"));
		var joined = raidGroup("g1", 4, raider("2", "Old Friend", "nfrz"), raider("1", "Main One", "range"));

		// joined: the group as the API answered
		assertEquals(Arrays.asList(joined), raidGroups(theirs).after(RaidGroupRequest.join("g1", "range"), joined).getGroups());
		// started: one more group
		assertEquals(Arrays.asList(theirs, led), raidGroups(theirs).after(RaidGroupRequest.start("theatre_of_blood", 4, null, null, true, null, "nfrz"), led).getGroups());
		// left: the group is not shown until the API says how it stands without them
		assertEquals(Arrays.asList(theirs), raidGroups(theirs, led).after(RaidGroupRequest.leave("g2"), null).getGroups());
		// someone removed: the group stays as it was until then
		assertEquals(Arrays.asList(theirs, led), raidGroups(theirs, led).after(RaidGroupRequest.remove("g2", "2"), null).getGroups());
	}

	@Test
	public void theGroupsWithRoomAreListedUnderTheirRaidsWhateverTheModeInTheOrderTheApiHasThem()
	{
		var hard = Fixtures.with(raidGroup("g1", 4, raider("2", "Old Friend", "melee")), "raid", "Theatre Of Blood (HM)", "metric", "theatre_of_blood_hard_mode");
		var chambers = Fixtures.with(raidGroup("g2", 3, raider("3", "Other One", null)), "raid", "Chambers Of Xeric", "metric", "chambers_of_xeric");
		var unlisted = Fixtures.with(raidGroup("g3", 3, raider("4", "Third One", null)), "raid", "Nex", "metric", "nex");
		var mine = raidGroup("g5", 4, raider("1", "Main One", "melee"));

		var board = board(raidGroups(unlisted, chambers, hard, raidGroup("g4", 4, raider("5", "Fourth One", "range")), mine));

		assertEquals(Arrays.asList("Theatre Of Blood: g1, g4", "Chambers Of Xeric: g2", "Nex: g3"), board.sections().stream()
			.map(section -> section.getRaid() + ": " + section.getGroups().stream().map(RaidBoard.Listing::getId).collect(Collectors.joining(", ")))
			.collect(Collectors.toList()));
		assertEquals("Theatre Of Blood (HM)", board.sections().get(0).getGroups().get(0).getRaid());
		assertEquals(5, board.shown());
	}

	@Test
	public void aMemberWithARoleHasItsSpriteAndTheOthersKeepRoomForOne()
	{
		var withRoles = raidGroup("g1", 5, raider("2", "Old Friend", "nfrz"), raider("3", "Other One", "melee"), raider("4", "Third One", "any"), raider("5", "Fourth One", "none"));
		var withNone = Fixtures.with(raidGroup("g2", 3, raider("2", "Old Friend", null), raider("3", "Other One", null)), "openRoles", List.of());

		var board = board(raidGroups(withRoles, withNone));

		assertEquals(Arrays.asList(SpriteID.Magicon2.ICE_BARRAGE, SpriteID.Staticons.STRENGTH, SpriteID.SideIcons.COMBAT, Line.NO_SPRITE), sprites(board.getOpen().get(0)));
		assertEquals(Arrays.asList(null, null), sprites(board.getOpen().get(1)));
	}

	private static List<Integer> sprites(RaidBoard.Listing listing)
	{
		return listing.getMembers().stream().map(member -> member.getName().getSprite()).collect(Collectors.toList());
	}

	@Test
	public void aGroupInItsRaidSaysSoAndItsLeaderCanRemoveTheOthers()
	{
		var led = Fixtures.with(raidGroup("g2", 4, raider("1", "Main One", "nfrz"), raider("2", "Old Friend", "range")), "inRaid", true, "openRoles", List.of());
		var joined = raidGroup("g3", 4, raider("2", "Old Friend", "nfrz"), raider("1", "Main One", "range"));
		var theirs = Fixtures.with(raidGroup("g4", 4, raider("2", "Old Friend", "nfrz")), "inRaid", true);

		var leading = board(raidGroups(led, theirs)).getMine();

		assertEquals(Arrays.asList("Split", "You lead this group", "In raid"), texts(leading).subList(0, 3));
		assertTrue(leading.isInRaid());
		assertEquals(Arrays.asList("2"), leading.getOthers().stream().map(ApiRaidGroups.Member::getDiscordId).collect(Collectors.toList()));
		// nobody can join a group in its raid, and only a leader removes
		assertTrue(board(raidGroups(led, theirs)).getOpen().isEmpty());
		assertTrue(board(raidGroups(joined)).getMine().getOthers().isEmpty());
	}

	@Test
	public void aGroupPastItsClosingTimeIsNotShown()
	{
		var groups = raidGroups(raidGroup("g1", 4, raider("2", "Old Friend", "nfrz")), raidGroup("g2", 4, raider("1", "Main One", "nfrz")));

		var board = RaidBoard.of(groups, true, Map.of(), Instant.parse("2026-12-07T12:30:00Z"), ZoneOffset.UTC);

		assertTrue(board.getOpen().isEmpty());
		assertNull(board.getMine());
		assertTrue(board.isFree());
	}
}
