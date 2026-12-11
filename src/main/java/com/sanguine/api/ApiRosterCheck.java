package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import java.util.List;
import lombok.Value;

/**
 * The API's check of the roster it was last sent, from GET /roster-check. Only the name changes
 * and departures are read: the plugin works out the rest from the live roster.
 */
@Value
public class ApiRosterCheck
{
	@Value
	public static class NameChange
	{
		String discordId;
		String oldRsn;
		String newRsn;
		@SerializedName("isAlt")
		boolean alt;
	}

	@Value
	public static class Departed
	{
		String rsn;
	}

	/** ISO time the API was sent that roster, by whichever client sent it. */
	String rosterReceivedAt;
	/** Recorded accounts that are probably in the clan under a new name. */
	List<NameChange> nameChanges;
	/** Verified members whose main was in the clan before and is gone now. */
	List<Departed> leftClan;
}
