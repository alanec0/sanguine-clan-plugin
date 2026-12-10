package com.sanguine.api;

import lombok.Data;

/** An in-game name the clan can account for, from GET /known-names. */
@Data
public class ApiKnownName
{
	public static final String KIND_MEMBER = "member";
	public static final String KIND_ALT = "alt";
	public static final String KIND_APPLICANT = "applicant";
	public static final String KIND_DISCORD = "discord";

	public static final String KIND_BLACKLISTED = "blacklisted";

	private String rsn;
	private String kind;
	/** For alts: the main name of the account's owner. */
	private String ownerRsn;
	/** Set when the name is on the blacklist, whatever its kind. */
	private String blacklistReason;

	public boolean isBlacklisted()
	{
		return blacklistReason != null || KIND_BLACKLISTED.equals(kind);
	}
}
