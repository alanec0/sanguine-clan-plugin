package com.sanguine.api;

import lombok.Value;

/** An open bounty, from GET /bounties. */
@Value
public class ApiBounty
{
	String id;
	ApiTask task;
	int rewardClanPoints;
	int maxWinners;
	int slotsRemaining;
	/** ISO time; null when the bounty stays open until it is claimed. */
	String expiresAt;
}
