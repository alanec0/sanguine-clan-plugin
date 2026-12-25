package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** A verified clan member, from GET /members. Staff get every field; a member gets names, points and tasks. */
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
	/** The main's previous names, newest first; null from an API that sends none. */
	List<PreviousName> previousNames;
	List<ApiAlt> alts;

	@Value
	public static class ApiAlt
	{
		String rsn;
		String expectedRank;
		/** Null from an API that sends none. */
		List<PreviousName> previousNames;
	}

	/** The API also sends `changedAt`, which the plugin does not use. */
	@Value
	public static class PreviousName
	{
		String name;
	}
}
