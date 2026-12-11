package com.sanguine.api;

import lombok.Value;

/** The member's own points rank, from GET /members/{discordId}/rank. */
@Value
public class ApiRank
{
	@Value
	public static class Above
	{
		String name;
		int pointsNeeded;
		/** Progress through the current rank, from 0 at its start to 1 at this rank. */
		double progress;
	}

	/** The rank they should hold in game; null when points do not decide it. */
	String expectedRank;
	/** The rank their points earn, whatever they hold in game; null for a Grandmaster. */
	String pointsRank;
	/** Null at the top rank and for a Grandmaster. */
	Above rankAbove;

	/** The points rank, or for a Grandmaster the rank held. */
	public String getShownRank()
	{
		return pointsRank != null ? pointsRank : expectedRank;
	}
}
