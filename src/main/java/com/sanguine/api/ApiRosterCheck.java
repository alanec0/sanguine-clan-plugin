package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import java.util.List;
import lombok.Data;

/**
 * The roster the API was last sent, checked against the records and the rosters before it,
 * from GET /roster-check. Its rank changes and unknown accounts are not read: the plugin
 * works those out from the live roster.
 */
@Data
public class ApiRosterCheck
{
	@Data
	public static class NameChange
	{
		private String oldRsn;
		private String newRsn;
		@SerializedName("isAlt")
		private boolean alt;
	}

	@Data
	public static class Departed
	{
		private String rsn;
	}

	/** Recorded accounts that are probably in the clan under a new name. */
	private List<NameChange> nameChanges;
	/** Verified members whose main was in the clan before and is gone now. */
	private List<Departed> leftClan;
}
