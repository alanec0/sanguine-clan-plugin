package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** The body of POST /roster-snapshots. */
@Value
public class RosterUpload
{
	String clanName;
	List<RosterMember> members;
}
