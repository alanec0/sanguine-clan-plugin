package com.sanguine.api;

import lombok.Value;

/** A change to one of a member's point balances, from GET /members/{id}/points. */
@Value
public class ApiPointChange
{
	public static final String CLAN_POINTS = "clanPoints";

	/** ISO time. */
	String at;
	/** Negative for points taken away or spent. */
	int points;
	/** The balance it moved: {@link #CLAN_POINTS}, or the points that earn ranks. */
	String bucket;
	/** What it was for. */
	String description;
	/** The Wise Old Man metric of the boss or raid it came from; null for none. */
	String metric;
}
