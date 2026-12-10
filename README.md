# Sanguine Clan

A RuneLite plugin for members of the Sanguine clan. It shows your points and rank, your
Sanguine Slayer task and the clan's open bounties in a side panel, and gets you a new slayer
task when you press the button for one. For clan staff it also compares what the game client
can see with the clan's own records (Discord members, points, registered alts, the
blacklist). It changes nothing in game: it shows, you click.

## Setting it up

1. In the clan Discord, run `/apitoken create`. The reply, visible only to you, is your
   personal token.
2. In the plugin settings, paste it into **API token** and turn on **Connect to the clan
   API**.

The token is yours alone: it only works while you are logged in to your main or to an alt
you have registered with the clan, and the plugin sends that account's name with each
request so the API can tell. It stops working when you leave the clan's Discord, lose the
member role, or your main account leaves the in-game clan, and it works again once you are
back. `/apitoken create` again replaces it; `/apitoken revoke` cancels it.

Staff tools appear once the clan owner has run `/apitoken staff` for you, and only while you
are on the mod team.

## What it shows

### Every member

- **Your account** - under the name of the account you are on, with the icon of its rank in
  the in-game clan: your points and clan points, and a bar from the rank your points earn to
  the next one, each with its clan icon, with the points the next one still takes.
- **Slayer task** - the boss you are on, other bosses whose drops count, the items that
  count when only some do, when a new task is free, and your tasks completed and skips.
  Under it is a button for what `/slayer` does in the clan Discord: **Get a task** with
  none in hand, **Get a new task** once the free one is due, **Skip task** while you have a
  skip to spend or the task is one that costs none to skip. It asks before it gives up a
  task you have, and it says what that costs. The clan's rules decide, the same ones as in
  Discord, and the new task is posted in the clan's slayer channel as it is there. Buying
  skips stays in Discord. The task is also an infobox on the game screen, with the same
  details on hover, and optionally a chat message, visible only to you, says when a new
  task becomes free while you play.
- **Bounties** - each open bounty: the boss, the reward, how many winners are left, when it
  ends and what counts. Optionally a chat message, visible only to you, when a bounty opens
  and when it closes. While any is open, one infobox on the game screen says how many
  there are and lists them on hover.
- **Lookup** - type an in-game name into the search field, or right-click a name in the chat
  box, the clan lists or the friends list and choose "Sanguine lookup". For a clan member
  or a registered alt the panel shows whose account it is, the rank the game lists that
  account under in the clan, their points and clan points, their slayer tasks completed
  and their other accounts. The menu entry only opens the panel; it sends nothing to the
  game.

Bosses are drawn with the icons RuneLite's hiscore panel uses; a boss it has none for is
shown without one.

### Staff

Staff get a **Staff** view next to the member one, with three tabs. A number next to a
tab's name is how many things on it need doing.

**Now**

- **Lookup** - the same lookup, with what only staff see: the rank the account should hold
  and the rank it has in game, the Discord join date, the last recorded activity, any
  blacklist entry, and what the clan knows about a name that is not a member's.
- **Waiting on staff** - how many applications, raid submissions, PB submissions and (while
  one is running) tile race or bingo submissions are waiting. A row with a link opens it in
  the browser.
- **Guests in clan chat** - every guest currently in the clan chat, labelled as a member's
  alt (with the owner), a clan member guesting, an applicant, someone in the Discord, a
  blacklisted name (with the reason), or unknown. Unknown and blacklisted guests are listed
  first. Optionally a chat message, visible only to you, when a guest joins (once per guest
  per login, so a guest hopping worlds is not announced again). Neither is done while
  logged in to an account in another clan than the **Clan name** setting.

**Ranks**

- **Rank changes** - accounts whose in-game rank differs from the rank their points
  earn, as `current -> expected`. A registered alt is marked "Alt of" with its owner's main
  name. A member whose rank is not set by points is never listed. **Copy** puts the list on
  the clipboard as text.
- **Blacklisted, in the clan** - accounts in the in-game clan whose name is on the blacklist,
  with the reason. Only shown when there is one.

**Roster**

- **Probable name changes** - an unrecorded account in the clan that is very likely a
  recorded one under a new name. The API works this out from the rosters uploaded to it.
- **Left the clan, still verified** - verified members whose main was in the in-game clan in
  an earlier uploaded roster and is gone now.
- **In the clan, unrecorded** - accounts in the in-game clan that match no verified member
  or registered alt, and are not explained by a name change.
- **Verified, not in the clan** - verified Discord members whose main is not in the in-game
  clan and is in neither list above.
- **Quiet for N+ days** - members in the in-game clan for whom the clan has
  recorded no drop, raid, task, event placement or personal best for that long (60 days
  unless changed; a member with nothing at all is counted from the day they joined the
  Discord). It says nothing about time spent in game: someone who plays daily and never
  submits anything is listed too.

## Network use

The plugin talks to one server: the clan's own API. It never contacts Wise Old Man, the
wiki, the hiscores or Discord. It asks the API to change one thing for you, your slayer
task, and only when you press the button for it. Staff can also upload the clan roster,
described below.

- One sync is five requests for a member (`GET /me`, `GET /bounties`,
  `GET /members/{id}/slayer`, `GET /members/{id}/rank`, `GET /members`) and three more
  for staff (`GET /known-names`, `GET /approvals`, `GET /roster-check`), made one after
  the other. The slayer standing, the approvals and the roster check are extras: if one
  fails, the sync still succeeds, and the panel keeps what the sync before had for it, or
  says that it could not be loaded. If the rank request fails, the panel shows your points
  without a rank.
- Every request carries your token and the name of the account you are logged in to, and
  nothing else about you.
- A sync runs on login and then every 10 minutes (configurable, 5 minutes at the lowest),
  only while logged in; the Refresh button does nothing at the login screen. Whether one
  is due is checked once a minute.
- Logging in to a different account drops what was downloaded for the last one and syncs
  again for that account.
- After a failure it waits 1 minute, then 2, 4, 8 and so on, up to the refresh interval. A
  rejected token removes what was downloaded with it and stops automatic syncs until the
  address or token changes, or you log in to another account.
- Two syncs are never less than a minute apart, whatever triggers them; that is also the
  limit on the Refresh button.
- Pressing the slayer task button is one request (`POST /members/{id}/slayer/tasks`, saying
  whether a skip is asked for and which task you agreed to give up), for your own member
  and nobody else's. If you hold a different task by then, say one you took in Discord a
  minute ago, the API changes nothing and the panel says so. It is sent once and never
  repeated: if no answer comes back, the panel says the task may or may not have changed
  and offers no task again until a sync has shown which. A refusal (a task still in hand,
  no skips left, no event running) is shown the same way. That sync follows as soon as the
  minute between two syncs allows, without waiting for the refresh interval. No sync runs
  while the request is on its way, and nothing but a press of the button ever sends it.
- Every lookup about a player is answered from the downloaded copy. Seeing a player, a
  guest joining, a lookup or the panel redrawing never causes a request.

The connection is off until you turn it on in the settings, as RuneLite requires for
anything that contacts a third-party server. Turning it off again, or turning the plugin
off, ends a download in progress and clears what was downloaded.

### The roster upload

Staff only, off by default, with its own switch. When it is on, the plugin sends the in-game
clan member list (each account's name, rank title and join date, and the clan's name) to
`POST /roster-snapshots`. That is the only thing the plugin ever uploads. The Discord bot
uses it for its nightly roster report: in-game ranks to change, probable name changes and
members who left the in-game clan.

- It needs the **Clan name** setting, and only uploads when the account's clan matches it,
  so logging in to an account in another clan never uploads that clan. The API refuses
  the roster of any other clan as well.
- It uploads once after login and again only when the list has changed (a rank edit, a
  join, a leave), at most once every 10 minutes. A failed upload is tried again after 10
  minutes. The list is reread once a minute, because the game raises no event for a rank
  edit.
- An upload the API refuses because your staff access has ended starts a sync, which is
  what takes the staff tools away. It does not stop the syncs.
- Nothing about players who are not in the clan is ever sent.

## Settings

| Section | Setting | Default | Notes |
| --- | --- | --- | --- |
| Clan API | Connect to the clan API | off | Must be on for the plugin to do anything |
| | API address | `https://api.sanguine-osrs.com` | Must be HTTPS (or `http://localhost` for a local API) |
| | API token | empty | Your own, from `/apitoken create` in the clan Discord |
| | Refresh every | 10 minutes | 5 to 240 |
| Member features | Chat notice for bounties | on | One message when a bounty opens, including ones open as you log in, and one when it closes |
| | Chat notice for a free task | on | One message when a new slayer task becomes free while you are logged in |
| | Slayer task infobox | on | Your task on the game screen |
| | Bounty infobox | on | One box while any bounty is open, with the count on it and the list on hover |
| | Right-click lookup | on | Adds "Sanguine lookup" to the menu of player names |
| Moderation | Clan name | `Sanguine PvM` | Ranks are not compared and guests are not checked when logged in to an account in another clan. Required for the roster upload |
| | Upload clan roster | off | See "The roster upload" |
| | Chat notice for guests | Unknown or blacklisted | Off, unknown or blacklisted only, or every guest |
| | Quiet after (days) | 60 | 0 turns the "Quiet for" list off |

The Moderation section is closed by default and does nothing without staff access.

## Building

Needs a JDK (11 or newer) as `JAVA_HOME`.

- `./gradlew build` compiles and runs the tests.
- `./gradlew run` starts a RuneLite client in developer mode with the plugin loaded. To log
  in with a Jagex account, follow
  https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts once.
