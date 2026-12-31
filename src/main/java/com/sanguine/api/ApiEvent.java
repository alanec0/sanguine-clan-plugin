package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** Something the clan is running right now, from GET /events. */
@Value
public class ApiEvent
{
	@Value
	public static class Competitor
	{
		String rsn;
		/** Whole for experience, kills and scores; EHB and EHP have decimals. */
		double gained;
		/** Shared by everyone on the same gain. */
		int rank;
	}

	/** Where members stand in the Wise Old Man competitions a weekly event runs on. */
	@Value
	public static class Standings
	{
		/** What {@code gained} counts: xp, kc, score, ehb or ehp. */
		String unit;
		/** Everyone with any gain. */
		int competitors;
		/** The first three. */
		List<Competitor> top;
		/** The member's best-placed account; null when none of theirs has gained. */
		Competitor you;
	}

	String title;
	/** The Wise Old Man metric of the boss, skill or raid a weekly event is about; null for any other event. */
	String metric;
	/** ISO time. */
	String startsAt;
	/** ISO time; null when it runs until staff end it. */
	String endsAt;
	/** Where to follow it; null when it has no page. */
	String url;
	/** Null when the event has no competition, or the API could not read it. */
	Standings standings;
	/** How many members have signed up; null for an event that takes no sign-ups. */
	Integer signedUp;
}
