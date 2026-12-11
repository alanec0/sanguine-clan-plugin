package com.sanguine;

import com.sanguine.api.ApiKnownName;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What the clan's records say an in-game name is. */
@Getter
@RequiredArgsConstructor
enum Standing
{
	MEMBER("Clan member"),
	ALT("Member's alt"),
	APPLICANT("Applicant"),
	DISCORD("In Discord"),
	BLACKLISTED("Blacklisted"),
	UNKNOWN("Unknown"),
	/** Nothing to go on: no data yet, or a member looked up a name that is not a member's. */
	UNCHECKED("Not checked");

	private final String label;

	/** @param known the clan's record of a name, or null when it has none */
	static Standing of(ApiKnownName known)
	{
		if (known == null)
		{
			return UNKNOWN;
		}
		switch (known.getKind())
		{
			case ApiKnownName.KIND_MEMBER:
				return MEMBER;
			case ApiKnownName.KIND_ALT:
				return ALT;
			case ApiKnownName.KIND_APPLICANT:
				return APPLICANT;
			case ApiKnownName.KIND_BLACKLISTED:
				return BLACKLISTED;
			default:
				// includes kinds added to the API after this was built: the clan does know the name
				return DISCORD;
		}
	}
}
