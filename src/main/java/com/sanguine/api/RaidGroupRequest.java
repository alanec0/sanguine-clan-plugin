package com.sanguine.api;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Value;

/**
 * A change to the raid finder's groups: starting one, joining one, leaving one, and for its leader
 * removing someone from it, saying its raid has begun or reopening it.
 */
@Value
@Builder(access = AccessLevel.PRIVATE)
public class RaidGroupRequest
{
	/** The group to change; null to start one. */
	String groupId;
	boolean leaving;
	/** The member the leader is removing; null otherwise. */
	String memberId;
	/** True to say the group's raid has begun, false to reopen it; null for any other change. */
	Boolean inRaid;
	/**
	 * Of the group to start: the raid's metric, how many it is for (null for any number), its route (null for none),
	 * its raid level (null in a raid without levels) and whether loot is split.
	 */
	String metric;
	Integer size;
	String route;
	Integer level;
	boolean split;
	/** The id of the intensity the group is started with; null when its leader gives none. */
	String intensity;
	/** What to start or join as; null for any role, and in a team without roles. */
	String role;

	public static RaidGroupRequest start(String metric, Integer size, String route, Integer level, boolean split, String intensity, String role)
	{
		return builder().metric(metric).size(size).route(route).level(level).split(split).intensity(intensity).role(role).build();
	}

	public static RaidGroupRequest join(String groupId, String role)
	{
		return builder().groupId(groupId).role(role).build();
	}

	/** Leaving a group one leads closes it. */
	public static RaidGroupRequest leave(String groupId)
	{
		return builder().groupId(groupId).leaving(true).build();
	}

	public static RaidGroupRequest remove(String groupId, String memberId)
	{
		return builder().groupId(groupId).leaving(true).memberId(memberId).build();
	}

	public static RaidGroupRequest raidBegan(String groupId)
	{
		return builder().groupId(groupId).inRaid(true).build();
	}

	public static RaidGroupRequest reopen(String groupId)
	{
		return builder().groupId(groupId).inRaid(false).build();
	}
}
