package com.sanguine;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(SanguineClanConfig.GROUP)
public interface SanguineClanConfig extends Config
{
	String GROUP = "sanguine-clan";

	@ConfigItem(
		keyName = "syncEnabled",
		name = "Connect to the clan API",
		description = "Download your slayer task, your rank, the open bounties and the member list from the clan API, and ask it for a new slayer task when you press the button for one."
			+ " Each request carries your token and the name of the account you are logged in to.",
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
		position = 0
	)
	default boolean syncEnabled()
	{
		return false;
	}

	// hidden: members have no reason to change it, and a changed address would receive their token
	@ConfigItem(
		keyName = "apiUrl",
		name = "API address",
		description = "Address of the clan API",
		hidden = true,
		position = 1
	)
	default String apiUrl()
	{
		return "https://api.sanguine-osrs.com";
	}

	@ConfigItem(
		keyName = "apiToken",
		name = "API token",
		description = "Your personal token, from /apitoken create in the clan Discord",
		secret = true,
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
		position = 4
	)
	default boolean bountyNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "freeTaskNotice",
		name = "Chat notice for a free task",
		description = "Show a chat message, visible only to you, when a new slayer task becomes free while you play",
		position = 5
	)
	default boolean freeTaskNotice()
	{
		return true;
	}

	@ConfigItem(
		keyName = "taskInfoBox",
		name = "Slayer task infobox",
		description = "Show your slayer task as an infobox on the game screen",
		position = 6
	)
	default boolean taskInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bountyInfoBox",
		name = "Bounty infobox",
		description = "While a bounty is open, show an infobox on the game screen that lists the open bounties on hover",
		position = 7
	)
	default boolean bountyInfoBox()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lookupMenu",
		name = "Right-click lookup",
		description = "Add \"Sanguine lookup\" to the right-click menu of player names in chat and the clan and friends lists."
			+ " It shows a member's points, slayer tasks and alts.",
		position = 8
	)
	default boolean lookupMenu()
	{
		return true;
	}
}
