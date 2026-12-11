package com.sanguine;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(SanguineClanConfig.GROUP)
public interface SanguineClanConfig extends Config
{
	String GROUP = "sanguine-clan";

	enum GuestNotice
	{
		OFF("Off"),
		UNKNOWN_ONLY("Unknown or blacklisted"),
		ALL("Every guest");

		private final String label;

		GuestNotice(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigSection(
		name = "Clan API",
		description = "Where your slayer task, the bounties and the clan's records come from",
		position = 0
	)
	String apiSection = "api";

	@ConfigSection(
		name = "Member features",
		description = "What every clan member gets",
		position = 1
	)
	String memberSection = "members";

	@ConfigSection(
		name = "Moderation",
		description = "For clan staff. These settings do nothing without staff access.",
		position = 2,
		closedByDefault = true
	)
	String moderationSection = "moderation";

	// hidden: members have no reason to change it, and a changed address would receive their token
	@ConfigItem(
		keyName = "apiUrl",
		name = "API address",
		description = "Address of the clan API",
		hidden = true,
		section = apiSection,
		position = 1
	)
	default String apiUrl()
	{
		return "https://api.sanguine-osrs.com";
	}

	@ConfigItem(
		keyName = "apiToken",
		name = "API token",
		description = "Your personal token, from /apitoken create in the clan Discord. While one is entered, the plugin contacts the clan API,"
			+ " sending the token and the name of the account you are logged in to. Clear it to stop.",
		secret = true,
		section = apiSection,
		position = 2
	)
	default String apiToken()
	{
		return "";
	}

	@Range(min = 5, max = 240)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "refreshMinutes",
		name = "Refresh every",
		description = "How often to download from the clan API while logged in",
		section = apiSection,
		position = 3
	)
	default int refreshMinutes()
	{
		return 10;
	}

	@ConfigItem(
		keyName = "bountyNotice",
		name = "Chat notice for bounties",
		description = "Show a chat message, visible only to you, when a bounty opens, is open as you log in, or closes",
		section = memberSection,
		position = 0
	)
	default boolean bountyNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "freeTaskNotice",
		name = "Chat notice for a free task",
		description = "Show a chat message, visible only to you, when a new slayer task becomes free while you play",
		section = memberSection,
		position = 1
	)
	default boolean freeTaskNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "eventNotice",
		name = "Chat notice for events",
		description = "Show a chat message, visible only to you, when a clan event starts or a vote for one opens, or did in the last day",
		section = memberSection,
		position = 2
	)
	default boolean eventNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "taskInfoBox",
		name = "Slayer task infobox",
		description = "Show your slayer task as an infobox on the game screen",
		section = memberSection,
		position = 3
	)
	default boolean taskInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bountyInfoBox",
		name = "Bounty infobox",
		description = "While a bounty is open, show an infobox on the game screen that lists the open bounties on hover",
		section = memberSection,
		position = 4
	)
	default boolean bountyInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lookupMenu",
		name = "Right-click lookup",
		description = "Add \"Sanguine lookup\" to the right-click menu of player names in chat and the clan and friends lists."
			+ " It shows a member's points, slayer tasks and alts; staff also see the clan's records.",
		section = memberSection,
		position = 5
	)
	default boolean lookupMenu()
	{
		return true;
	}

	String COLLAPSED_SECTIONS = "collapsedSections";

	@ConfigItem(
		keyName = COLLAPSED_SECTIONS,
		name = "Collapsed sections",
		description = "The sections of the side panel that are hidden under their header, one per line",
		hidden = true,
		section = memberSection,
		position = 6
	)
	default String collapsedSections()
	{
		return "";
	}

	@ConfigItem(
		keyName = COLLAPSED_SECTIONS,
		name = "",
		description = ""
	)
	void collapsedSections(String titles);

	@ConfigItem(
		keyName = "uploadRoster",
		name = "Upload clan roster",
		description = "Send the in-game clan member list (names, ranks, join dates) to the clan API when it changes",
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
		section = moderationSection,
		position = 1
	)
	default boolean uploadRoster()
	{
		return false;
	}

	@ConfigItem(
		keyName = "guestNotice",
		name = "Chat notice for guests",
		description = "Show a chat message, visible only to you, when a guest joins the clan chat. Applicants count with the unknown and blacklisted.",
		section = moderationSection,
		position = 2
	)
	default GuestNotice guestNotice()
	{
		return GuestNotice.UNKNOWN_ONLY;
	}

	@ConfigItem(
		keyName = "approvalNotice",
		name = "Chat notice for work waiting",
		description = "Show a chat message, visible only to you, when more applications or submissions are waiting on staff than before,"
			+ " and for what is waiting as you log in",
		section = moderationSection,
		position = 3
	)
	default boolean approvalNotice()
	{
		return true;
	}

	@Range(min = 0, max = 730)
	@ConfigItem(
		keyName = "inactiveDays",
		name = "Quiet after (days)",
		description = "List members in the in-game clan with nothing recorded for this many days. 0 turns the list off.",
		section = moderationSection,
		position = 4
	)
	default int inactiveDays()
	{
		return 60;
	}
}
