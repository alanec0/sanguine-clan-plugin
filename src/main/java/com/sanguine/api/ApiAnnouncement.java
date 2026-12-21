package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** A post by staff or the clan's bot in the clan Discord, from GET /announcements. */
@Value
public class ApiAnnouncement
{
	@Value
	public static class Fact
	{
		String text;
		/** 1, 2 or 3 when the line names a placing; null otherwise. */
		Integer place;
	}

	/** The staff member's in-game name, or the bot's name. */
	String author;
	/** ISO time. */
	String postedAt;
	/** Plain text; may span several lines. */
	String text;
	/** What the post is about; null from an API that sends none. */
	String headline;
	/** Up to three lines with its point; null from an API that sends none. */
	List<Fact> facts;
	/** How many more such lines the post has. */
	int moreFacts;
	/** The message in Discord. */
	String url;
}
