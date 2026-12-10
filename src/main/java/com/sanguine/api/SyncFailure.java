package com.sanguine.api;

public enum SyncFailure
{
	/** The API rejected the token; retrying is pointless until the settings or the account change. */
	UNAUTHORIZED,
	/** The token is good but may not have what was asked for: a staff resource, and it is not staff's any more. */
	FORBIDDEN,
	NETWORK,
	/** An error status, or a body that is not what the API documents. */
	SERVER_ERROR
}
