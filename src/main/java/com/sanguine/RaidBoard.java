package com.sanguine;

import com.sanguine.MemberOverview.Aside;
import com.sanguine.MemberOverview.Line;
import com.sanguine.MemberOverview.Tone;
import com.sanguine.api.ApiRaidGroups;
import com.sanguine.api.RaidGroupRequest;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.Value;
import lombok.With;
import net.runelite.api.gameval.SpriteID;

/** The raid finder's groups, as the panel's Raids tab shows them. */
@Value
class RaidBoard
{
	/** The smallest group: its leader and one more. */
	private static final int MIN_SIZE = 2;
	/** The team size the Start dialog opens on, in a raid that takes that many and has no "any size". */
	private static final int USUAL_SIZE = 4;

	/** The sprite of each role that has one, by the id the API gives it. */
	private static final Map<String, Integer> ROLE_SPRITES = Map.of(
		"melee", SpriteID.Staticons.STRENGTH,
		"range", SpriteID.Staticons.RANGED,
		"freeze", SpriteID.Magicon2.ICE_BARRAGE,
		"nfrz", SpriteID.Magicon2.ICE_BARRAGE,
		"sfrz", SpriteID.Magicon2.ICE_BARRAGE,
		// the game's side panel icons: the spellbook tab, and the combat tab for "any role"
		"spellbook", SpriteID.SideIcons.MAGIC,
		"any", SpriteID.SideIcons.COMBAT);

	/** The choice for no route: the team picks its rooms in the raid. */
	static final ApiRaidGroups.Route NO_ROUTE = new ApiRaidGroups.Route(null, "Decide in raid", null, List.of());

	/** The choice for no intensity. */
	static final ApiRaidGroups.Intensity NO_INTENSITY = new ApiRaidGroups.Intensity(null, "Not set");

	/** How many a group is started for. Reads as the number, or as "Any size". */
	@Value
	static class Size
	{
		/** Null for any number. */
		Integer members;

		@Override
		public String toString()
		{
			return members == null ? "Any size" : String.valueOf(members);
		}
	}

	@Value
	static class Listing
	{
		String id;
		/** e.g. "Theatre Of Blood (HM)" */
		String raid;
		/** The raid that one is a mode of, which the group is listed under: e.g. "Theatre Of Blood". */
		String type;
		/** The raid's sprite; null when RuneLite has none. */
		Integer sprite;
		/** How full it is: "2 of 4", or "3 in" for a group of any size. */
		String filled;
		/** What the team agreed besides its raid, each in a word or two: "Learner", "Level 350", "Split". */
		List<String> tags;
		/** The tooltip on the tags, which spells out the world tag: "Leader on world 330". Null without that tag. */
		String tagTip;
		/** Said above the names: that the group is the member's, that it is in its raid, the rooms of its route. */
		List<Line> details;
		List<Raider> members;
		/** Said under the names: what it needs, and to those in it when it closes. */
		List<Line> notes;
		/** What to join as; empty in a team without roles. */
		List<ApiRaidGroups.Role> roles;
		/** Whether the member leads it. */
		boolean led;
		/** Whether it is in its raid. */
		boolean inRaid;
		/** Everyone else in a group the member leads, whom they can remove; empty for any other group. */
		List<ApiRaidGroups.Member> others;
	}

	/** Someone in a group. */
	@Value
	static class Raider
	{
		/** Their name after their role's sprite, and after it "leader" for the one who leads. */
		Line name;
		/** e.g. "North freeze", which stands at the other edge of the card; null in a team without roles. */
		String role;
	}

	/** The groups with room for one raid, in whatever mode. */
	@Value
	static class Section
	{
		/** e.g. "Theatre Of Blood" */
		String raid;
		List<Listing> groups;
	}

	/** A raid a group can be started for. Reads as its name. */
	@Value
	static class RaidChoice
	{
		String metric;
		String name;
		/** The sizes a group can be started for, any number first where the raid takes that. */
		List<Size> sizes;
		Map<Integer, List<ApiRaidGroups.Role>> rolesBySize;
		/** The routes a group can be started for, {@link #NO_ROUTE} first; empty for a raid without routes. */
		List<ApiRaidGroups.Route> routes;
		/** The raid levels a group can be started at; null for a raid without them. */
		ApiRaidGroups.Levels levels;

		/**
		 * The roles the leader can start as: the route's when one is chosen, otherwise the team
		 * size's. The entry for any role, or for no role, comes last. Empty for a team without roles.
		 *
		 * @param route null in a raid without routes
		 */
		List<ApiRaidGroups.Role> roles(Size size, ApiRaidGroups.Route route)
		{
			if (route != null && route.getId() != null)
			{
				return route.getRoles();
			}
			return size.getMembers() == null ? List.of() : rolesBySize.getOrDefault(size.getMembers(), List.of());
		}

		/** The size the Start dialog opens on: any size where the raid allows it, otherwise the usual team size. */
		Size usualSize()
		{
			return sizes.contains(new Size(null)) ? new Size(null) : new Size(Math.min(USUAL_SIZE, sizes.get(sizes.size() - 1).getMembers()));
		}

		@Override
		public String toString()
		{
			return name;
		}
	}

	/** Said in place of the groups, before any were downloaded and while logged out; null once there are groups to show. */
	String note;
	/** The group the member is in; null when in none. */
	Listing mine;
	/** The groups with room that the member is not in, oldest first. */
	List<Listing> open;
	List<RaidChoice> raids;
	/** The intensities a group can be started with, {@link #NO_INTENSITY} first. */
	List<ApiRaidGroups.Intensity> intensities;
	/** Whether the member can start or join a group: the token is a member's and they are in none. */
	boolean free;
	/** Why no button can send its request right now, short enough for a button; null when they can. */
	@With
	String unavailable;
	/** Why the last request changed nothing; null otherwise. */
	@With
	String notice;
	/** The group the member last started, which the Start dialog opens on; null when there is none. */
	@With
	RaidGroupRequest lastStart;

	/** A board with nothing on it yet but {@code note}. */
	static RaidBoard waiting(String note)
	{
		return new RaidBoard(note, null, List.of(), List.of(), List.of(NO_INTENSITY), false, null, null, null);
	}

	/**
	 * @param member whether the token is a member's own, so groups can be started and joined with it
	 * @param worlds the world of everyone in the clan chat, by normalized name
	 */
	static RaidBoard of(ApiRaidGroups groups, boolean member, Map<String, Integer> worlds, Instant now, ZoneId zone)
	{
		// the API drops a group past its closing time, but the next check can be a while coming
		var standing = groups.getGroups().stream()
			.filter(group -> Optional.ofNullable(MemberOverview.instant(group.getClosesAt())).map(now::isBefore).orElse(true))
			.collect(Collectors.toUnmodifiableList());
		var mine = standing.stream()
			.filter(ApiRaidGroups.Group::isMine)
			.findFirst()
			.map(group -> listing(group, groups.getRaids(), false, worlds, now, zone))
			.orElse(null);
		var free = member && mine == null;
		var open = standing.stream()
			.filter(group -> !group.isMine() && group.hasRoom())
			.map(group -> listing(group, groups.getRaids(), free, worlds, now, zone))
			.collect(Collectors.toUnmodifiableList());
		var raids = groups.getRaids().stream()
			.map(raid -> new RaidChoice(raid.getMetric(), raid.getName(), sizes(raid), raid.getRolesBySize(),
				raid.getRoutes().isEmpty() ? List.of() : Stream.concat(Stream.of(NO_ROUTE), raid.getRoutes().stream()).collect(Collectors.toUnmodifiableList()),
				raid.getLevels()))
			.collect(Collectors.toUnmodifiableList());
		var intensities = Stream.concat(Stream.of(NO_INTENSITY), groups.getIntensities().stream()).collect(Collectors.toUnmodifiableList());
		return new RaidBoard(null, mine, open, raids, intensities, free, null, null, null);
	}

	/** How many groups there are to show: the member's own and those with room. */
	int shown()
	{
		return open.size() + (mine == null ? 0 : 1);
	}

	/** The groups with room, under the raid each is a mode of. The raids keep the API's order, so none moves as groups come and go. */
	List<Section> sections()
	{
		return Stream.concat(raids.stream().map(RaidChoice::getName), open.stream().map(Listing::getType))
			.distinct()
			.map(type -> open.stream().filter(group -> group.getType().equals(type)).collect(Collectors.toUnmodifiableList()))
			.filter(groups -> !groups.isEmpty())
			.map(groups -> new Section(groups.get(0).getType(), groups))
			.collect(Collectors.toUnmodifiableList());
	}

	/** The sprite of a role; null for no role and for one without a sprite. */
	static Integer roleSprite(ApiRaidGroups.Role role)
	{
		return role == null ? null : ROLE_SPRITES.get(role.getId());
	}

	/** The room a group has, as a chat line says it: "2 spots left", or "3 in the group" for one of any size. */
	static String room(ApiRaidGroups.Group group)
	{
		return group.getSize() == null
			? group.getMembers().size() + " in the group"
			: group.getSpotsLeft() + (group.getSpotsLeft() == 1 ? " spot left" : " spots left");
	}

	/** e.g. "2 of 4", or "2 in" for a group of any size */
	private static String count(ApiRaidGroups.Group group)
	{
		return group.getMembers().size() + (group.getSize() == null ? " in" : " of " + group.getSize());
	}

	/**
	 * What the team agreed besides its raid, each short enough to take in at a glance: e.g.
	 * "Learner", "Level 350", "Split", and "W330" for the world its leader is on.
	 *
	 * @param world null for the leader's own group, who knows where they are, and for a leader not in the clan chat
	 */
	private static List<String> tags(ApiRaidGroups.Group group, Integer world)
	{
		return Stream.of(
				group.getIntensity() == null ? null : group.getIntensity().getLabel(),
				group.getRoute() == null ? null : group.getRoute().getLabel(),
				group.getSize() == null ? "Any size" : null,
				group.getLevel() == null ? null : "Level " + group.getLevel(),
				group.isSplit() ? "Split" : "FFA",
				world == null ? null : "W" + world)
			.filter(Objects::nonNull)
			.collect(Collectors.toUnmodifiableList());
	}

	/** The roles a group has open, one said once with how many of it: "Needs 2 Melee, Range". */
	private static String needs(ApiRaidGroups.Group group)
	{
		var labels = group.getNeeds().stream().map(ApiRaidGroups.Role::getLabel).collect(Collectors.toUnmodifiableList());
		return labels.stream()
			.distinct()
			.map(label -> Collections.frequency(labels, label) > 1 ? Collections.frequency(labels, label) + " " + label : label)
			.collect(Collectors.joining(", ", "Needs ", ""));
	}

	/** A group's intensity as a line says it, e.g. "learner"; null when its leader gave none. */
	static String intensity(ApiRaidGroups.Group group)
	{
		return group.getIntensity() == null ? null : group.getIntensity().getLabel().toLowerCase(Locale.ROOT);
	}

	private static List<Size> sizes(ApiRaidGroups.Raid raid)
	{
		return Stream.concat(
				raid.isAnySize() ? Stream.of(new Size(null)) : Stream.empty(),
				IntStream.rangeClosed(MIN_SIZE, raid.getMaxSize()).mapToObj(Size::new))
			.collect(Collectors.toUnmodifiableList());
	}

	/** The world a group's leader is on, which is where its team meets; empty when they are not in the clan chat. */
	private static Optional<Integer> leaderWorld(ApiRaidGroups.Group group, Map<String, Integer> worlds)
	{
		return group.getMembers().stream()
			.filter(ApiRaidGroups.Member::isLeader)
			.findFirst()
			.map(leader -> worlds.get(Names.normalize(leader.getRsn())));
	}

	/**
	 * @param raids the raids the API lists, each mode on its own
	 * @param joinable whether the member can join it: its buttons then show the roles it needs, so no line does
	 * @param worlds the world of everyone in the clan chat, by normalized name
	 */
	private static Listing listing(ApiRaidGroups.Group group, List<ApiRaidGroups.Raid> raids, boolean joinable, Map<String, Integer> worlds, Instant now, ZoneId zone)
	{
		// a mode's metric begins with its raid's: theatre_of_blood_hard_mode
		var type = raids.stream()
			.filter(raid -> group.getMetric().startsWith(raid.getMetric()))
			.min(Comparator.comparingInt(raid -> raid.getMetric().length()))
			.map(ApiRaidGroups.Raid::getName)
			.orElse(group.getRaid());
		// if any member has a role icon, every name is indented to match
		var icons = group.getMembers().stream().anyMatch(member -> roleSprite(member.getRole()) != null);
		var members = group.getMembers().stream()
			.map(member -> new Raider(
				new Line(member.getRsn(), member.isYou() ? Tone.YOU : Tone.STRONG,
					icons ? Optional.ofNullable(roleSprite(member.getRole())).orElse(Line.NO_SPRITE) : null,
					member.isLeader() ? List.of(new Aside("leader", Tone.QUIET)) : List.of()),
				member.getRole() == null ? null : member.getRole().getLabel()))
			.collect(Collectors.toUnmodifiableList());
		var closes = MemberOverview.instant(group.getClosesAt());
		var led = group.isLed();
		var details = Stream.of(
				// so the member's own group stands out
				group.isMine() ? new Line(led ? "You lead this group" : "You're in this group", Tone.GOOD) : null,
				group.isInRaid() ? Line.plain("In raid") : null,
				// e.g. "Bork, Dreadnoth, Xarth"
				group.getRoute() == null ? null : Line.plain(group.getRoute().getRooms()))
			.filter(Objects::nonNull)
			.collect(Collectors.toUnmodifiableList());
		var notes = Stream.of(
				joinable || group.getNeeds().isEmpty() ? null : Line.plain(needs(group)),
				// a join moves the closing time, so it matters only to those already in the group
				closes == null || !group.isMine() ? null : new Line("Closes " + MemberOverview.until(closes, now, zone)
					+ (group.hasRoom() ? " unless someone joins" : ""), Tone.QUIET))
			.filter(Objects::nonNull)
			.collect(Collectors.toUnmodifiableList());
		var others = led
			? group.getMembers().stream().filter(member -> !member.isYou()).collect(Collectors.toUnmodifiableList())
			: List.<ApiRaidGroups.Member>of();
		// the leader knows where they are
		var world = led ? null : leaderWorld(group, worlds).orElse(null);
		return new Listing(group.getId(), group.getRaid(), type, Metrics.sprite(group.getMetric()), count(group),
			tags(group, world), world == null ? null : "Leader on world " + world, details, members, notes,
			group.getOpenRoles(), led, group.isInRaid(), others);
	}
}
