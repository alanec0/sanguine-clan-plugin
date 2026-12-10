package com.sanguine.api;

import lombok.Value;

/** Sent with every request: the member's token and the logged-in account's name. */
@Value
public class Credentials
{
	String token;
	/** The API only accepts a token from its holder's own main or registered alts. */
	String accountName;
}
