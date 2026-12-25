package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** A boss task: a bounty's, or a member's slayer task. */
@Value
public class ApiTask
{
	String boss;
	/** The boss's hiscore key, e.g. {@code kril_tsutsaroth}. */
	String metric;
	/** Other bosses whose drops count as well. */
	List<String> alsoCounts;
	/** The only items that count; empty when any drop worth points does. */
	List<String> onlyItems;
	/** The drops that complete the task; empty when none are listed for the boss, null from an API that sends none. */
	List<String> drops;
	/** A requirement to know about, e.g. a slayer level; null when there is none. */
	String note;
	/** Slayer tasks only: the ISO time it was assigned, which identifies the task. */
	String assignedAt;
	/** Slayer tasks only: the ISO time from which a new task is free. */
	String freeNewTaskAt;
	/** Slayer tasks only: whether skipping costs no skip, as for a boss that needs a slayer task in game. */
	boolean skipIsFree;
}
