package com.sanguine.api;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Value;
import lombok.With;

/** The raid finder's groups and the raids one can be started for, from GET /raid-groups. */
@Value
public class ApiRaidGroups
{
	/** Every group not yet closed, full ones included, oldest first. */
	@With
	List<Group> groups;
	List<Raid> raids;
	/** The intensities a leader can give a group, e.g. Learner. */
	List<Intensity> intensities;

	@Value
	public static class Group
	{
		String id;
		/** e.g. "Theatre Of Blood" */
		String raid;
		/** The raid's Wise Old Man metric. */
		String metric;
		/** How many the group is for, its leader included; null when it was started for any number. */
		Integer size;
		/** How many more can join. */
		int spotsLeft;
		/** The route the team means to take; null in a raid without routes and when it decides in the raid. */
		Route route;
		/** The raid level the team means to run; null in a raid without levels and when its leader named none. */
		Integer level;
		/** How the team means to run the raid; null when its leader did not say. */
		Intensity intensity;
		boolean split;
		/** ISO time it closes by itself; each member who joins moves it on. */
		String closesAt;
		/** Whether its raid has begun: nobody can join until its leader reopens it. */
		boolean inRaid;
		/** In join order, the leader first. */
		List<Member> members;
		/** What someone joining now can pick; empty when the team has no roles, or the group is full or in its raid. */
		List<Role> openRoles;
		/** The roles the open spots must be filled with; empty when any will do. */
		List<Role> needs;

		/** Whether someone can join it now. */
		public boolean hasRoom()
		{
			return spotsLeft > 0 && !inRaid;
		}

		/** Whether the token's owner leads it. */
		public boolean isLed()
		{
			return members.stream().anyMatch(member -> member.isYou() && member.isLeader());
		}

		/** Whether the token's owner is in it. */
		public boolean isMine()
		{
			return members.stream().anyMatch(Member::isYou);
		}
	}

	@Value
	public static class Member
	{
		String discordId;
		/** The account they started or joined on. */
		String rsn;
		/** Null in a team without roles. */
		Role role;
		boolean leader;
		/** Whether this is the token's owner. */
		boolean you;
	}

	/** A role in a team. Reads as its label. */
	@Value
	public static class Role
	{
		String id;
		/** e.g. "North freeze" */
		String label;

		@Override
		public String toString()
		{
			return label;
		}
	}

	/** How a team means to run its raid. Reads as its label. */
	@Value
	public static class Intensity
	{
		String id;
		/** e.g. "Learner" */
		String label;

		@Override
		public String toString()
		{
			return label;
		}
	}

	/** A route through a raid's rooms. Reads as its label. */
	@Value
	public static class Route
	{
		String id;
		/** e.g. "Full right" */
		String label;
		/** e.g. "Bork, Dreadnoth, Xarth" */
		String rooms;
		/** The roles a member can start or join as on it, the one for no role last. */
		List<Role> roles;

		@Override
		public String toString()
		{
			return label;
		}
	}

	/** A raid a group can be started for. */
	@Value
	public static class Raid
	{
		String metric;
		String name;
		int maxSize;
		/** Whether a group can be started without saying how many it is for. */
		boolean anySize;
		/** What the leader of a team of each size can start as, the one for any role last. A team of a size not listed has no roles. */
		Map<Integer, List<Role>> rolesBySize;
		/** The routes a group can be started for; empty for a raid without them. A team on a route has the route's roles, not its size's. */
		List<Route> routes;
		/** The raid levels a group can be started at; null for a raid without them. */
		Levels levels;
	}

	/** The raid levels one mode of a raid is run at, e.g. 300 to 600 in steps of 5. */
	@Value
	public static class Levels
	{
		int min;
		int max;
		int step;
	}

	/**
	 * The groups with the token owner's own {@code change} applied, until the next check. A group
	 * they left is dropped. One they removed someone from stays as it was until then, because the
	 * API sends no group back for a removal.
	 *
	 * @param changed the group the API answered with; null when it sent none
	 */
	public ApiRaidGroups after(RaidGroupRequest change, Group changed)
	{
		if (change.getMemberId() != null)
		{
			return this;
		}
		var id = changed == null ? change.getGroupId() : changed.getId();
		return withGroups(Stream.concat(groups.stream().filter(group -> !group.getId().equals(id)), Stream.ofNullable(changed))
			.collect(Collectors.toUnmodifiableList()));
	}
}
