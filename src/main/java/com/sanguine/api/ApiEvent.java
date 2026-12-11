package com.sanguine.api;

import lombok.Value;

/** Something the clan is running right now, from GET /events. */
@Value
public class ApiEvent
{
	String title;
	/** The Wise Old Man metric of the boss, skill or raid a weekly event is about; null for any other event. */
	String metric;
	/** ISO time. */
	String startsAt;
	/** ISO time; null when it runs until staff end it. */
	String endsAt;
	/** Where to follow it; null when it has no page. */
	String url;
}
