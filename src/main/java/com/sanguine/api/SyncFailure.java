package com.sanguine.api;

public enum SyncFailure
{
	/** The API rejected the token; retrying is pointless until the settings or the account change. */
	UNAUTHORIZED,
	NETWORK,
	/** An error status, or a body that is not what the API documents. */
	SERVER_ERROR
}
