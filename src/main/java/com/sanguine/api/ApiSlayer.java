package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import lombok.Value;

/** A member's standing in the running slayer event, from GET /members/{discordId}/slayer. */
@Value
public class ApiSlayer
{
	@Value
	public static class Event
	{
		String name;
		@SerializedName("isCompetition")
		boolean competition;
		/** ISO time; null for the standing event, which has no end. */
		String endsAt;
	}

	/** Buying task skips with clan points, as /slayer buy-skip does. */
	@Value
	public static class SkipShop
	{
		/** Clan points per skip. */
		int price;
		/** The clan points a purchase takes from; the clan points earned in all never go down. */
		int spendableClanPoints;
	}

	Event event;
	/** Null with no task in hand. */
	ApiTask task;
	int tasksCompleted;
	int skips;
	/** Null during a competition, which sells no skips, and from an API that does not sell them. */
	SkipShop skipShop;
}
