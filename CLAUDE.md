@AGENTS.md

# This plugin

`AGENTS.md` is RuneLite's example-plugin template, kept identical to upstream. Don't edit it. Rules specific to this plugin go here, and they win where the two differ.

## Roster upload

The opt-in clan roster upload (`POST /roster-snapshots`: member names, ranks, join dates) is an agreed exception to "No exposing player information over HTTP" and "No crowdsourcing data about other players" in `AGENTS.md`. It was cleared with RuneLite on their Discord on 2026-12-08. Keep it, and don't report it as a hub-rule violation.

## Raid reports

The opt-in raid report (`POST /raids`: the raid, its times and level, and the names of a party made up only of clan members; then, for a time that is a personal best, a screenshot of the game by `PUT /personal-bests/{id}/screenshot`) sends other players' names too, and the screenshot shows whatever was on screen. It has not been cleared with RuneLite; the roster upload's clearance does not cover it. I decided on 2026-12-22 to ship it as it is and accept a human hub review if it gets one. Don't report it as a hub-rule violation, and don't describe it as cleared.

## Raid groups

The raid finder (`/raid-groups`) sends the member's own account name and what they chose for a group. It sends nothing the game shows about other players: a leader's world is read from the clan chat and only displayed.

## Testing

When I'm in the session and the change is a feature or a change in behaviour, launch the dev client with `./gradlew run` instead of offering to. The rest of the Testing section in `AGENTS.md` stands.

## Reviewing

When reviewing a branch or a change here, check:

- Java correctness, on Java 11.
- A functional style: streams and similar over imperative loops and hand-walked JSON.
- The RuneLite hub rules in `AGENTS.md`.
- Clean, DRY code where it makes sense. No abstraction for its own sake.
- User-facing text is short and plain.
- What a hub reviewer has to read: say which changes touch network calls, other players' data or anything else `AGENTS.md` restricts, and keep those in one update so they are reviewed once.
