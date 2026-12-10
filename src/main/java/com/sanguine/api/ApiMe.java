package com.sanguine.api;

import com.google.gson.annotations.SerializedName;
import lombok.Data;

/** The token's owner, from GET /me. */
@Data
public class ApiMe
{
	/** Null for a token that belongs to no member. */
	private String discordId;
	/** Whether the staff resources are open to the token. */
	@SerializedName("isStaff")
	private boolean staff;
}
