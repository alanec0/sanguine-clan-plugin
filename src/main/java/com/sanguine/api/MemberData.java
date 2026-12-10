package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** Everything one sync downloads. */
@Value
public class MemberData
{
	ApiMe me;
	List<ApiBounty> bounties;
	/** Null when the token belongs to no member, when no slayer event is running, or when {@link #slayerFailed}. */
	ApiSlayer slayer;
	/** Whether the slayer request failed, so it is unknown whether there is a standing. */
	boolean slayerFailed;
	/** Null when the token belongs to no member or the rank request returned none. */
	ApiRank rank;
	List<ApiMember> members;

	/**
	 * Carries over the earlier download's slayer standing when this one's slayer request failed.
	 *
	 * @param earlier null when there was none
	 */
	public MemberData keeping(MemberData earlier)
	{
		return earlier == null || !slayerFailed
			? this
			: new MemberData(me, bounties, earlier.slayer, earlier.slayerFailed, rank, members);
	}

	/** Replaces the slayer standing with the one returned for a new task. */
	public MemberData withSlayer(ApiSlayer rolled)
	{
		return new MemberData(me, bounties, rolled, false, rank, members);
	}
}
