package com.sanguine;

import lombok.Value;

/** A guest in the clan chat, labelled with what the clan knows about them. */
@Value
class GuestEntry
{
	String name;
	int world;
	Standing standing;
	/** For alts: the owner's main name. */
	String ownerRsn;
	boolean blacklisted;
	String blacklistReason;

	static GuestEntry of(String name, int world, ClanDirectory directory)
	{
		var known = directory.known(name);
		if (known == null)
		{
			return new GuestEntry(name, world, Standing.UNKNOWN, null, false, null);
		}
		return new GuestEntry(name, world, Standing.of(known), known.getOwnerRsn(), known.isBlacklisted(), known.getBlacklistReason());
	}

	/** Whether staff would want to know this guest is here. */
	boolean isConcerning()
	{
		return blacklisted || standing == Standing.UNKNOWN;
	}

	/** e.g. "Member's alt (Zezima)", "Blacklisted: scammed", "Clan member, blacklisted: left owing". */
	String describe()
	{
		var text = standing.getLabel();
		if (standing == Standing.ALT && ownerRsn != null)
		{
			text += " (" + ownerRsn + ")";
		}
		if (!blacklisted)
		{
			return text;
		}
		if (standing != Standing.BLACKLISTED)
		{
			text += ", blacklisted";
		}
		var reason = blacklistReason == null ? "" : blacklistReason.trim();
		return reason.isEmpty() ? text : text + ": " + reason;
	}
}
