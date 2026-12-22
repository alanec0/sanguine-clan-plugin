package com.sanguine.api;

import lombok.Value;

/** The result of reporting a raid to the API. */
@Value
public class RaidSubmission
{
	public enum Outcome
	{
		/** Saved, by this report or a teammate's before it; {@link RaidSubmission#detail} names the raid. */
		RECORDED,
		/** Not recorded; {@link RaidSubmission#detail} says why. */
		REFUSED,
		UNAUTHORIZED,
		/** No answer or an unreadable one, so the raid may or may not have been recorded. */
		UNKNOWN
	}

	Outcome outcome;
	/** Null with {@link Outcome#UNAUTHORIZED} and {@link Outcome#UNKNOWN}. */
	String detail;
	/** Id of the personal best this report set; null when it set none. */
	String personalBestId;

	public static RaidSubmission of(Outcome outcome)
	{
		return new RaidSubmission(outcome, null, null);
	}
}
