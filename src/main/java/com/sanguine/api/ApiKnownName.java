package com.sanguine.api;

import lombok.Value;

/** An in-game name the clan can account for, from GET /known-names. */
@Value
public class ApiKnownName
{
	public static final String KIND_MEMBER = "member";
	public static final String KIND_ALT = "alt";
	public static final String KIND_APPLICANT = "applicant";
	public static final String KIND_DISCORD = "discord";

	public static final String KIND_BLACKLISTED = "blacklisted";

	String rsn;
	String kind;
	/** Whose name it is; null for a name that is only on the blacklist. */
	String discordId;
	/** For alts: the main name of the account's owner. */
	String ownerRsn;
	/** Set when the name is on the blacklist, whatever its kind. */
	String blacklistReason;

	public boolean isBlacklisted()
	{
		return blacklistReason != null || KIND_BLACKLISTED.equals(kind);
	}
}
