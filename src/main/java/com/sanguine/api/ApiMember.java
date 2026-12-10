package com.sanguine.api;

import java.util.List;
import lombok.Data;

/** A verified clan member, from GET /members. Staff get every field, a member the profile: names, points and tasks. */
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
	/** ISO time the member joined the Discord server. */
	private String joinedAt;
	/** ISO time of the newest activity the clan recorded; null when there is none. */
	private String lastActivityAt;
	/** In-game rank the main should hold; null when points do not decide it. */
	private String expectedRank;
	private List<ApiAlt> alts;

	@Data
	public static class ApiAlt
	{
		private String rsn;
		private String expectedRank;
	}
}
