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

	Event event;
	/** Null with no task in hand. */
	ApiTask task;
	int tasksCompleted;
	int skips;
}
