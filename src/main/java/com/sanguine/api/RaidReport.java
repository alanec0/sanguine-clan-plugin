package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** The body of POST /raids: a raid the account just finished. */
@Value
public class RaidReport
{
	/** The raid as the game's completion message names it, e.g. "Theatre of Blood: Hard Mode". */
	String raid;
	/** Everyone in the party by in-game name, the account itself included. */
	List<String> participants;
	/** The time of the raid's rooms alone as the game printed it, e.g. "17:00.20"; null when it printed none. */
	String challengeTime;
	/** The raid's time from start to finish as the game printed it; null when the client did not see it. */
	String overallTime;
	/** The invocation level of a Tombs of Amascut raid; null for any other. */
	Integer raidLevel;
}
