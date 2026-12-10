package com.sanguine.api;

import lombok.Data;

/** The token's owner, from GET /me. */
@Data
public class ApiMe
{
	/** Null for a token that belongs to no member. */
	private String discordId;
}
