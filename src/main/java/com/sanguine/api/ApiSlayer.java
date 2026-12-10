package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import lombok.Data;

/** A member's standing in the running slayer event, from GET /members/{discordId}/slayer. */
@Data
public class ApiSlayer
{
	@Data
	public static class Event
	{
		private String name;
		@SerializedName("isCompetition")
		private boolean competition;
		/** ISO time; null for the standing event, which has no end. */
		private String endsAt;
	}

	private Event event;
	/** Null with no task in hand. */
	private ApiTask task;
	private int tasksCompleted;
	private int skips;
}
