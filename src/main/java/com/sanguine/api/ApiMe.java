package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import lombok.Value;

/** The token's owner, from GET /me. */
@Value
public class ApiMe
{
	/** Null for a token that belongs to no member. */
	String discordId;
	/** Whether the staff resources are open to the token. */
	@SerializedName("isStaff")
	boolean staff;
}
