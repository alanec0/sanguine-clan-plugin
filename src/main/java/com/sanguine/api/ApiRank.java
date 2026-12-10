package com.sanguine.api;

import lombok.Data;

/** The member's own points rank, from GET /members/{discordId}/rank. */
@Data
public class ApiRank
{
	@Data
	public static class Above
	{
		private String name;
		private int pointsNeeded;
		/** Progress through the current rank, from 0 at its start to 1 at this rank. */
		private double progress;
	}

	/** The rank they should hold in game; null when points do not decide it. */
	private String expectedRank;
	/** The rank their points earn, whatever they hold in game; null for a Grandmaster. */
	private String pointsRank;
	/** Null at the top rank and for a Grandmaster. */
	private Above rankAbove;

	/** The points rank, or for a Grandmaster the rank held. */
	public String getShownRank()
	{
		return pointsRank != null ? pointsRank : expectedRank;
	}
}
