package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** A verified clan member, from GET /members. Staff get every field, a member the profile: names, points and tasks. */
@Value
public class ApiMember
{
	String discordId;
	/** The main account's in-game name. */
	String rsn;
	Integer points;
	Integer clanPoints;
	/** Tasks completed in the standing slayer grind; null when the API could not count them. */
	Integer slayerTasksCompleted;
	/** ISO time the member joined the Discord server. */
	String joinedAt;
	/** ISO time of the newest activity the clan recorded; null when there is none. */
	String lastActivityAt;
	/** In-game rank the main should hold; null when points do not decide it. */
	String expectedRank;
	List<ApiAlt> alts;

	@Value
	public static class ApiAlt
	{
		String rsn;
		String expectedRank;
	}
}
