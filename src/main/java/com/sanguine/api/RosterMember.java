package com.sanguine.api;

import lombok.Value;

/** An account in the in-game clan, as the client lists it and as POST /roster-snapshots takes it. */
@Value
public class RosterMember
{
	String rsn;
	String rank;
	/** ISO date the account joined the clan; null when the client does not say. */
	String joinedDate;
}
