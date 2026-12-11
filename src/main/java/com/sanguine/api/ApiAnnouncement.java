package com.sanguine.api;

import lombok.Value;

/** A post by staff or the clan's bot in the clan Discord, from GET /announcements. */
@Value
public class ApiAnnouncement
{
	/** The staff member's in-game name, or the bot's name. */
	String author;
	/** ISO time. */
	String postedAt;
	/** Plain text; may span several lines. */
	String text;
	/** The message in Discord. */
	String url;
}
