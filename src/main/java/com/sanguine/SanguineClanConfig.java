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
		description = "Where your slayer task, the bounties and the clan's data come from",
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
		description = "Staff only. Does nothing without staff access.",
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
		description = "From /apitoken create in the clan Discord. While set, the plugin sends it and your logged-in"
			+ " account name to the clan API. Clear it to stop.",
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
		description = "Chat message when a bounty opens or closes, and on login while one is open",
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
		description = "Chat message when a free new slayer task is available",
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
		description = "Chat message when a clan event starts, a vote opens or sign-ups open (or did in the last day)",
		section = memberSection,
		position = 2
	)
	default boolean eventNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "announcementNotice",
		name = "Chat notice for announcements",
		description = "Chat message for new announcements, also ones posted while you were logged out",
		section = memberSection,
		position = 3
	)
	default boolean announcementNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "raidGroupNotice",
		name = "Chat notice for raid groups",
		description = "Chat message when a clan raid group opens, and when yours changes",
		section = memberSection,
		position = 4
	)
	default boolean raidGroupNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "taskInfoBox",
		name = "Slayer task infobox",
		description = "Show your slayer task as an infobox",
		section = memberSection,
		position = 5
	)
	default boolean taskInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bountyInfoBox",
		name = "Bounty infobox",
		description = "Infobox while a bounty is open. Hover to list them.",
		section = memberSection,
		position = 6
	)
	default boolean bountyInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lookupMenu",
		name = "Right-click lookup",
		description = "Adds \"Sanguine lookup\" to player right-click menus in chat and the clan and friends lists."
			+ " Shows points, slayer tasks, alts and raids with you. Staff also see staff details.",
		section = memberSection,
		position = 7
	)
	default boolean lookupMenu()
	{
		return true;
	}

	@ConfigItem(
		keyName = "submitRaids",
		name = "Submit clan raids",
		description = "Send raids you finish with only clan members to the clan API, for clan points and PBs."
			+ " Sends the raid, its times and level, the party's names and, for a PB, a screenshot of the game.",
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
		section = memberSection,
		position = 8
	)
	default boolean submitRaids()
	{
		return false;
	}

	String COLLAPSED_SECTIONS = "collapsedSections";
	String LAST_RAID_GROUP = "lastRaidGroup";
	String ANNOUNCEMENTS_SEEN = "announcementsSeen";
	String ANNOUNCEMENTS_NOTICED = "announcementsNoticed";

	@ConfigItem(
		keyName = ANNOUNCEMENTS_SEEN,
		name = "Announcements seen",
		description = "ISO time of the newest announcement shown before the panel was last closed",
		hidden = true
	)
	default String announcementsSeen()
	{
		return "";
	}

	@ConfigItem(
		keyName = ANNOUNCEMENTS_SEEN,
		name = "",
		description = ""
	)
	void announcementsSeen(String postedAt);

	@ConfigItem(
		keyName = ANNOUNCEMENTS_NOTICED,
		name = "Announcements noticed",
		description = "ISO time of the newest announcement the chat has been told about",
		hidden = true
	)
	default String announcementsNoticed()
	{
		return "";
	}

	@ConfigItem(
		keyName = ANNOUNCEMENTS_NOTICED,
		name = "",
		description = ""
	)
	void announcementsNoticed(String postedAt);

	@ConfigItem(
		keyName = COLLAPSED_SECTIONS,
		name = "Collapsed sections",
		description = "Side panel sections that were collapsed and lists that were opened, one per line",
		hidden = true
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
		keyName = LAST_RAID_GROUP,
		name = "Last raid group",
		description = "The last raid group started, as JSON",
		hidden = true
	)
	default String lastRaidGroup()
	{
		return "";
	}

	@ConfigItem(
		keyName = LAST_RAID_GROUP,
		name = "",
		description = ""
	)
	void lastRaidGroup(String choices);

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
		description = "Chat message when a guest joins the clan chat. Applicants count as unknown.",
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
		description = "Chat message when new applications or submissions are waiting on staff,"
			+ " and on login",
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
		description = "List clan members with no activity for this many days. 0 turns it off.",
		section = moderationSection,
		position = 4
	)
	default int inactiveDays()
	{
		return 60;
	}
}
