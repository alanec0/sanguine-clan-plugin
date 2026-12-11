package com.sanguine;

import com.sanguine.api.RosterMember;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Value;

/** Someone who applied and has not been confirmed, with where they are now. */
@Value
class Applicant
{
	String name;
	/** Null when the API did not say. */
	String discordId;
	/** Whether the in-game clan lists them already, so that confirming them is all that is left. */
	boolean inClan;
	/** Whether they are a guest in the clan chat right now. */
	boolean inChat;

	/**
	 * Those to confirm first, then those in the clan chat, each by name.
	 *
	 * @param roster null when the in-game member list could not be read
	 * @param guests null when not in the clan chat
	 */
	static List<Applicant> find(ClanDirectory directory, List<RosterMember> roster, List<GuestEntry> guests)
	{
		var inClan = Stream.ofNullable(roster).flatMap(List::stream)
			.map(member -> Names.normalize(member.getRsn()))
			.collect(Collectors.toUnmodifiableSet());
		var inChat = Stream.ofNullable(guests).flatMap(List::stream)
			.map(guest -> Names.normalize(guest.getName()))
			.collect(Collectors.toUnmodifiableSet());
		return directory.applicants().stream()
			.map(known ->
			{
				var name = Names.normalize(known.getRsn());
				return new Applicant(known.getRsn(), known.getDiscordId(), inClan.contains(name), inChat.contains(name));
			})
			.sorted(Comparator.comparing((Applicant applicant) -> !applicant.inClan)
				.thenComparing(applicant -> !applicant.inChat)
				.thenComparing(Applicant::getName, String.CASE_INSENSITIVE_ORDER))
			.collect(Collectors.toUnmodifiableList());
	}

	String describe()
	{
		if (inClan)
		{
			return "In the clan in game: needs /confirm";
		}
		return inChat ? "In the clan chat now, not confirmed yet" : "Applied, not confirmed yet";
	}

	/** The bot command that confirms them; null until they are in the clan, and without an id. */
	String command()
	{
		return inClan && discordId != null ? BotCommands.confirm(discordId) : null;
	}
}
