package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** Everything one sync downloads. */
@Value
public class MemberData
{
	ApiMe me;
	List<ApiBounty> bounties;
	/** Null when no slayer event is running, or when {@link #slayerFailed}. */
	ApiSlayer slayer;
	/** Whether the slayer request failed, so it is unknown whether there is a standing. */
	boolean slayerFailed;
	/** Null when the token belongs to no member or the rank request returned none. */
	ApiRank rank;
	/** For a member who is not staff, the members only. */
	ClanData records;
	/** What the clan is running; null when the API could not say. */
	List<ApiEvent> events;
	/** What staff announced lately, newest first; null when the API could not say. */
	List<ApiAnnouncement> announcements;
	/** The member's newest point changes, newest first; null when the API could not say or the token belongs to no member. */
	List<ApiPointChange> pointChanges;
	/** Who the member raided with; null when the API could not say or the token belongs to no member. */
	ApiRaids raids;
	/** This month's drop points board; null when the API could not say. */
	ApiMonthlyLeaderboard monthly;


	/**
	 * Carries over the earlier download's extras where this one's requests for them failed.
	 *
	 * @param earlier null when there was none
	 */
	public MemberData keeping(MemberData earlier)
	{
		if (earlier == null)
		{
			return this;
		}
		// a download made without staff access has none of the staff extras to take
		var kept = earlier.me.isStaff() ? records.keeping(earlier.records) : records;
		var keptEvents = events == null ? earlier.events : events;
		var keptAnnouncements = announcements == null ? earlier.announcements : announcements;
		var keptPointChanges = pointChanges == null ? earlier.pointChanges : pointChanges;
		var keptRaids = raids == null ? earlier.raids : raids;
		var keptMonthly = monthly == null ? earlier.monthly : monthly;
		return slayerFailed
			? new MemberData(me, bounties, earlier.slayer, earlier.slayerFailed, rank, kept, keptEvents, keptAnnouncements, keptPointChanges, keptRaids, keptMonthly)
			: new MemberData(me, bounties, slayer, false, rank, kept, keptEvents, keptAnnouncements, keptPointChanges, keptRaids, keptMonthly);
	}

	/** Replaces the slayer standing with the one returned for a new task. */
	public MemberData withSlayer(ApiSlayer rolled)
	{
		return new MemberData(me, bounties, rolled, false, rank, records, events, announcements, pointChanges, raids, monthly);
	}
}
