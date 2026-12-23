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
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.util.Text;

/**
 * The raids: the name the game gives each when one is completed, the Wise Old Man metric its modes
 * start with, the game message that says it has begun, and where the client keeps its party.
 */
@Slf4j
enum Raid
{
	// a party can be inside the Chambers long before it starts
	CHAMBERS_OF_XERIC("Chambers of Xeric", "chambers_of_xeric", "The raid has begun!", Raid::chambersParty),
	// no message says it has begun: the plugin goes by its party status
	THEATRE_OF_BLOOD("Theatre of Blood", "theatre_of_blood", null, partyNames(VarClientID.TOB_CLIENT_NAME0, 5)),
	// these two have a message, and their party status stays at 1 inside; the Tombs' line can read "... (Expert Mode)..."
	TOMBS_OF_AMASCUT("Tombs of Amascut", "tombs_of_amascut", "You enter the Tombs of Amascut", partyNames(VarClientID.TOA_CLIENT_NAME0, 8)),
	FRACTURED_ARCHIVE("Fractured Archive", "the_fractured_archive", "You enter the Archive...", partyNames(VarClientID.TFA_CLIENT_NAME0, 8));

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
	// only Chambers prints one, with its time: "3 players", but "Solo" alone and "11-15 players" for a large team
	private static final Pattern TEAM_SIZE = Pattern.compile("(?i)your raid is complete!.*Team size:" + MARKER + "(\\d{1,3}) players");

	/** A raid the game said the account completed. */
	@Value
	static class Completion
	{
		Raid raid;
		/** As the game named it, with its mode: "Theatre of Blood: Hard Mode". */
		String name;
	}

	private final String gameName;
	private final String metric;
	private final String beginLine;
	private final Function<Client, Stream<String>> party;

	Raid(String gameName, String metric, String beginLine, Function<Client, Stream<String>> party)
	{
		this.gameName = gameName;
		this.metric = metric;
		this.beginLine = beginLine;
		this.party = party;
	}

	/** The raid a game message says has begun; empty for any other message. */
	static Optional<Raid> begunIn(String message)
	{
		return Arrays.stream(values()).filter(raid -> raid.beginLine != null && message.startsWith(raid.beginLine)).findFirst();
	}

	/** Whether a Wise Old Man metric is this raid, in any of its modes. */
	boolean runs(String raidMetric)
	{
		return raidMetric.startsWith(metric);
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
		return firstGroup(OVERALL_TIME, message);
	}

	/** The challenge time (rooms only) in a raid's completion message. */
	static Optional<String> challengeTimeIn(String message)
	{
		return firstGroup(CHALLENGE_TIME, message);
	}

	/** The team size in the Chambers of Xeric's completion message; empty for a solo raid and for a size given as a range. */
	static Optional<Integer> teamSizeIn(String message)
	{
		return firstGroup(TEAM_SIZE, message).map(Integer::valueOf);
	}

	/** Whether a game message says a Chambers of Xeric raid has started. */
	static boolean chambersBegunIn(String message)
	{
		return begunIn(message).filter(CHAMBERS_OF_XERIC::equals).isPresent();
	}

	/** Whether the account is inside the Chambers of Xeric. */
	static boolean inChambers(Client client)
	{
		return client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON) == 1;
	}

	/** The players the client is showing, the account itself included. Inside a raid they are all in its party. */
	static List<String> playersInView(Client client)
	{
		return client.getTopLevelWorldView().players().stream()
			.map(Player::getName)
			.filter(Objects::nonNull)
			.map(Text::toJagexName)
			.distinct()
			.collect(Collectors.toUnmodifiableList());
	}

	private static Optional<String> firstGroup(Pattern pattern, String message)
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

	/**
	 * The raiding party list of the side panel, while that tab is showing. The client keeps the list it last
	 * showed, which may be an earlier raid's, so one that is not showing is not read.
	 */
	private static Stream<String> chambersParty(Client client)
	{
		var list = client.getWidget(InterfaceID.RaidsSidepanel.LIST);
		var rows = list == null ? null : list.getChildren();
		var hidden = list != null && list.isHidden();
		log.debug("Raiding Party list. Loaded: {}. Hidden: {}. Rows: {}", list != null, hidden, rows == null ? 0 : rows.length);
		return rows == null || hidden ? Stream.empty() : Arrays.stream(rows).map(Widget::getName);
	}

	/** The names the raid's own party interface shows, one client variable per place in the party. */
	private static Function<Client, Stream<String>> partyNames(int firstVarClient, int places)
	{
		return client -> IntStream.range(0, places).mapToObj(place -> client.getVarcStrValue(firstVarClient + place));
	}
}
