package com.sanguine.api;

import lombok.Data;

/** One kind of thing waiting on staff, from GET /approvals. */
@Data
public class ApiApprovalQueue
{
	private String label;
	private int count;
	/** Where staff deal with it; null when the API has no link. */
	private String url;
}
