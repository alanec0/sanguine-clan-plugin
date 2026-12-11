package com.sanguine.api;

import lombok.Value;

/** One kind of thing waiting on staff, from GET /approvals. */
@Value
public class ApiApprovalQueue
{
	String label;
	int count;
	/** Where staff deal with it; null when the API has no link. */
	String url;
}
