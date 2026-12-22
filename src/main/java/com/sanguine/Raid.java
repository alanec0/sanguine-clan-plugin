package com.sanguine;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.Value;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.util.Text;

/** The raids, as the game names them when one is completed, and where the client keeps each one's party. */
enum Raid
{
	CHAMBERS_OF_XERIC("Chambers of Xeric", Raid::chambersParty),
	THEATRE_OF_BLOOD("Theatre of Blood", partyNames(VarClientID.TOB_CLIENT_NAME0, 5)),
	TOMBS_OF_AMASCUT("Tombs of Amascut", partyNames(VarClientID.TOA_CLIENT_NAME0, 8)),
	FRACTURED_ARCHIVE("Fractured Archive", partyNames(VarClientID.TFA_CLIENT_NAME0, 8));

	// a colour marker such as @mes_hl_red@, which removeTags leaves in
	private static final String MARKER = "\\s*(?:@[^@\\s]+@)?";
	private static final Pattern COMPLETED = Pattern.compile("^Your completed (.+) count is:" + MARKER + "[\\d,]+\\.?$");
	// on no hiscore, and the clan pays nothing for one
	private static final String ENTRY_MODE = "Entry Mode";
	private static final String TIME = MARKER + "(\\d+(?::\\d{2}){1,2}(?:\\.\\d{1,2})?)";
	// from start to finish: Chambers says it with its team size, the others as their total
	private static final Pattern OVERALL_TIME = Pattern.compile("(?i)(?:your raid is complete!.*Duration:|total completion time:)" + TIME);
	// the rooms alone, which the Theatre of Blood and the Tombs of Amascut print as well
	private static final Pattern CHALLENGE_TIME = Pattern.compile("(?i)(?<!total )completion time:" + TIME);

	/** A raid the game said the account completed. */
	@Value
	static class Completion
	{
		Raid raid;
		/** As the game named it, with its mode: "Theatre of Blood: Hard Mode". */
		String name;
	}

	private final String gameName;
	private final Function<Client, Stream<String>> party;

	Raid(String gameName, Function<Client, Stream<String>> party)
	{
		this.gameName = gameName;
		this.party = party;
	}

	/** The raid a game message says was completed; empty for any other message, and for an entry mode. */
	static Optional<Completion> completedIn(String message)
	{
		return Optional.of(COMPLETED.matcher(message))
			.filter(Matcher::matches)
			.map(matcher -> matcher.group(1))
			.filter(name -> !name.endsWith(ENTRY_MODE))
			.flatMap(name -> Arrays.stream(values())
				.filter(raid -> name.startsWith(raid.gameName))
				.findFirst()
				.map(raid -> new Completion(raid, name)));
	}

	/** The overall time in a raid's completion message, e.g. "24:40.20". */
	static Optional<String> overallTimeIn(String message)
	{
		return timeIn(OVERALL_TIME, message);
	}

	/** The challenge time (rooms only) in a raid's completion message. */
	static Optional<String> challengeTimeIn(String message)
	{
		return timeIn(CHALLENGE_TIME, message);
	}

	private static Optional<String> timeIn(Pattern pattern, String message)
	{
		var matcher = pattern.matcher(message);
		return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
	}

	/** The invocation level of a Tombs of Amascut raid; null for the others, which have none. */
	Integer level(Client client)
	{
		return this == TOMBS_OF_AMASCUT ? client.getVarbitValue(VarbitID.TOA_CLIENT_RAID_LEVEL) : null;
	}

	/** Everyone in the raid's party, the account itself included. Read when the raid ends, while the client still holds it. */
	List<String> party(Client client)
	{
		return party.apply(client)
			.filter(Objects::nonNull)
			.map(name -> Text.toJagexName(Text.removeTags(name)))
			.filter(name -> !name.isEmpty())
			.distinct()
			.collect(Collectors.toUnmodifiableList());
	}

	/** The raiding party list of the side panel. */
	private static Stream<String> chambersParty(Client client)
	{
		var list = client.getWidget(InterfaceID.RaidsSidepanel.LIST);
		var rows = list == null ? null : list.getChildren();
		return rows == null ? Stream.empty() : Arrays.stream(rows).map(Widget::getName);
	}

	/** The names the raid's own party interface shows, one client variable per place in the party. */
	private static Function<Client, Stream<String>> partyNames(int firstVarClient, int places)
	{
		return client -> IntStream.range(0, places).mapToObj(place -> client.getVarcStrValue(firstVarClient + place));
	}
}
