package com.sanguine.api;

import lombok.Value;

/** A message staff, or in the events channel the clan's bot, posted in the clan Discord, from GET /announcements. */
@Value
public class ApiAnnouncement
{
	/** The staff member's in-game name, or the bot's name. */
	String author;
	/** ISO time. */
	String postedAt;
	/** The message as plain text, which may run over several lines. */
	String text;
	/** The message in Discord. */
	String url;
}
