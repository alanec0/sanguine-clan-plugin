package com.sanguine;

/** The clan bot's slash commands, as text to paste into Discord. A user option takes a Discord id. */
final class BotCommands
{
	private BotCommands()
	{
	}

	static String confirm(String discordId)
	{
		return "/confirm user:" + discordId;
	}

	static String renameAlt(String discordId, String oldName, String newName)
	{
		return "/renamealt user:" + discordId + " oldname:" + oldName + " newname:" + newName;
	}
}
