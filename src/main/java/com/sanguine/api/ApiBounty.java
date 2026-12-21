package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** An open bounty, from GET /bounties. */
@Value
public class ApiBounty
{
	@Value
	public static class Claim
	{
		/** The account the drop came on; null when the API knows no name for it. */
		String rsn;
		String item;
		/** The caller's own claim. */
		boolean you;
	}

	String id;
	ApiTask task;
	int rewardClanPoints;
	int maxWinners;
	int slotsRemaining;
	/** ISO time; null when the bounty stays open until it is claimed. */
	String expiresAt;
	/** In claim order, which is placement order; null from an API that sends none. */
	List<Claim> claims;
}
