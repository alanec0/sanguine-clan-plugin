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
		return blacklisted || standing == Standing.UNKNOWN || standing == Standing.APPLICANT;
	}

	/** e.g. "Member's alt (Zezima)", "Blacklisted: scammed", "Clan member, blacklisted: left owing". */
	String describe()
	{
		var label = standing == Standing.ALT && ownerRsn != null ? standing.getLabel() + " (" + ownerRsn + ")" : standing.getLabel();
		if (!blacklisted)
		{
			return label;
		}
		var flagged = standing == Standing.BLACKLISTED ? label : label + ", blacklisted";
		var reason = blacklistReason == null ? "" : blacklistReason.trim();
		return reason.isEmpty() ? flagged : flagged + ": " + reason;
	}
}
