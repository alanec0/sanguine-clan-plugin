package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** Drop points earned this month so far, from GET /leaderboard?period=month. */
@Value
public class ApiMonthlyLeaderboard
{
	/** e.g. "December" */
	String month;
	/** Clan members with points this month, most first. */
	List<Standing> standings;

	@Value
	public static class Standing
	{
		String discordId;
		String rsn;
		int points;
	}
}
