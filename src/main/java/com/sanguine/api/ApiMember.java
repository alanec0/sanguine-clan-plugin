package com.sanguine.api;

import java.util.List;
import lombok.Data;

/** A verified clan member's profile, from GET /members. */
@Data
public class ApiMember
{
	private String discordId;
	/** The main account's in-game name. */
	private String rsn;
	private Integer points;
	private Integer clanPoints;
	/** Tasks completed in the standing slayer grind; null when the API could not count them. */
	private Integer slayerTasksCompleted;
	private List<ApiAlt> alts;

	@Data
	public static class ApiAlt
	{
		private String rsn;
	}
}
