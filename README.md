# Sanguine Clan

A RuneLite plugin for members of the Sanguine clan. It shows your points and rank, your
Sanguine Slayer task and the clan's open bounties in a side panel, gets you a new slayer
task when you press the button for one, and looks clan members up by in-game name. It
changes nothing in game: it shows, you click.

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

## What it shows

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

## Network use

The plugin talks to one server: the clan's own API. It never contacts Wise Old Man, the
wiki, the hiscores or Discord. It sends nothing about your game: the one thing it can ask
the API to change is your slayer task, and only when you press the button for it.

- One sync is five requests (`GET /me`, `GET /bounties`, `GET /members/{id}/slayer`,
  `GET /members/{id}/rank`, `GET /members`), made one after the other. If the slayer
  request fails, the sync still succeeds, and the panel keeps the slayer task the sync
  before had, or says that it could not be loaded. If the rank request fails, the panel
  shows your points without a rank.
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
- Every lookup is answered from the downloaded member list. Seeing a player, a lookup or
  the panel redrawing never causes a request, and no name you look up is sent anywhere.

The connection is off until you turn it on in the settings, as RuneLite requires for
anything that contacts a third-party server. Turning it off again, or turning the plugin
off, ends a download in progress and clears what was downloaded.

## Settings

| Setting | Default | Notes |
| --- | --- | --- |
| Connect to the clan API | off | Must be on for the plugin to do anything |
| API address | `https://api.sanguine-osrs.com` | Must be HTTPS (or `http://localhost` for a local API) |
| API token | empty | Your own, from `/apitoken create` in the clan Discord |
| Refresh every | 10 minutes | 5 to 240 |
| Chat notice for bounties | on | One message when a bounty opens, including ones open as you log in, and one when it closes |
| Chat notice for a free task | on | One message when a new slayer task becomes free while you are logged in |
| Slayer task infobox | on | Your task on the game screen |
| Bounty infobox | on | One box while any bounty is open, with the count on it and the list on hover |
| Right-click lookup | on | Adds "Sanguine lookup" to the menu of player names |

## Building

Needs a JDK (11 or newer) as `JAVA_HOME`.

- `./gradlew build` compiles and runs the tests.
- `./gradlew run` starts a RuneLite client in developer mode with the plugin loaded. To log
  in with a Jagex account, follow
  https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts once.
