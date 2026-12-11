package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import java.util.List;
import lombok.Value;

/**
 * The roster the API was last sent, checked against the records and the rosters before it,
 * from GET /roster-check. Its rank changes and unknown accounts are not read: the plugin
 * works those out from the live roster.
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
