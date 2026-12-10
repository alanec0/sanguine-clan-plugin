package com.sanguine.api;

import lombok.Data;

/** An open bounty, from GET /bounties. */
@Data
public class ApiBounty
{
	private String id;
	private ApiTask task;
	private int rewardClanPoints;
	private int maxWinners;
	private int slotsRemaining;
	/** ISO time; null when the bounty stays open until it is claimed. */
	private String expiresAt;
}
