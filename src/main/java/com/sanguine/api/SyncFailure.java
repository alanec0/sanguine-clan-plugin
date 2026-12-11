package com.sanguine.api;

public enum SyncFailure
{
	/** The API rejected the token; retrying is pointless until the settings or the account change. */
	UNAUTHORIZED,
	/** The token is valid but no longer has staff access. */
	FORBIDDEN,
	NETWORK,
	/** An error status, or a body that is not what the API documents. */
	SERVER_ERROR
}
