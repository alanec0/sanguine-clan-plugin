package com.sanguine.api;

import lombok.Value;

/** The result of asking the API for a change to a raid group. */
@Value
public class RaidGroupChange
{
	public enum Outcome
	{
		/** Made; {@link RaidGroupChange#group} holds the group as the change left it. */
		DONE,
		/** Not made; {@link RaidGroupChange#detail} says why. */
		REFUSED,
		UNAUTHORIZED,
		/** No answer or an unreadable one, so the change may or may not have been made. */
		UNKNOWN
	}

	Outcome outcome;
	/** With {@link Outcome#DONE}: the group as it is now; null for one that was left or that someone was removed from. Null otherwise. */
	ApiRaidGroups.Group group;
	/** With {@link Outcome#REFUSED}: the reason, in the API's words. Null otherwise. */
	String detail;

	public static RaidGroupChange of(Outcome outcome)
	{
		return new RaidGroupChange(outcome, null, null);
	}
}
