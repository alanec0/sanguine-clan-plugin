# Sanguine Clan

RuneLite plugin for members of the Sanguine clan. It puts your points and rank, your
Sanguine Slayer task and the clan's open bounties in a side panel. You can also get a new
slayer task from it and look up other clan members by name.

It doesn't do anything in game for you. It only shows clan info.

## Setup

1. Run `/apitoken create` in the clan Discord. Only you can see the reply, and that's your
   token.
2. Paste it into **API token** in the plugin settings and turn on **Connect to the clan
   API**.

Your token only works on your own accounts: your main and any alts you've registered with
the clan. If you leave the Discord, lose the member role, or your main leaves the clan in
game, it stops working until you're back. Running `/apitoken create` again gives you a new
token and kills the old one. `/apitoken revoke` kills it without making a new one.

## What you get

**Your account.** Points, clan points and a progress bar to your next rank.

**Slayer task.** The boss you're on, what counts for it, when your next free task is, and
your tasks completed and skips. The button under it does what `/slayer` does in Discord:
get a task, get a new one once your free one is up, or skip. If you still have a task it
asks first and tells you what it'll cost. The new task gets posted in the slayer channel
like normal. Buying skips is still Discord only.

Your task also shows as an infobox, and you can get a chat message when a new task is free.

**Bounties.** Every open bounty with the boss, the reward, how many winners are left, when
it ends and what counts. There's an infobox while any are open, and you can get a chat
message when one opens or closes.

**Lookup.** Type a name in the search box, or right-click a name in chat, the clan list or
your friends list and pick "Sanguine lookup". For a clan member or a registered alt you'll
see whose account it is, its rank in the in-game clan, points, clan points, slayer tasks
completed and their other accounts.

The chat messages are only visible to you, and the infoboxes and chat messages can each be
turned off.

## What it sends

The plugin only talks to the clan's own API, and only after you turn the connection on. It
doesn't touch Wise Old Man, the wiki, the hiscores or Discord.

- A sync is five GETs: `/me`, `/bounties`, `/members/{id}/slayer`, `/members/{id}/rank`
  and `/members`. It runs when you log in and then every 10 minutes. You can change the
  interval, but it never syncs more than once a minute, Refresh button included.
- Every request has your token and the name of the account you're logged in to. Nothing
  else about you or your game is sent.
- If a sync fails it backs off: 1 minute, then 2, 4 and so on, up to the refresh interval.
  If your token is rejected it stops syncing until you change the token or the address, or
  log in to another account.
- The slayer button sends one `POST /members/{id}/slayer/tasks` per press, for you only,
  and it's never retried. If no answer comes back, the panel says your task may or may not
  have changed and waits for the next sync to find out. If you've picked up a different
  task in Discord since the panel last synced, nothing changes.
- Lookups use the member list that's already downloaded, so looking someone up sends
  nothing. The right-click option only opens the panel.
- Turning the connection or the plugin off stops a sync in progress and clears what was
  downloaded. Logging in to a different account clears it too and syncs again for that
  account.

## Settings

| Setting | Default | Notes |
| --- | --- | --- |
| Connect to the clan API | off | Nothing works until this is on |
| API address | `https://api.sanguine-osrs.com` | Has to be HTTPS, or `http://localhost` if you run the API yourself |
| API token | empty | From `/apitoken create` in the clan Discord |
| Refresh every | 10 minutes | 5 to 240 |
| Chat notice for bounties | on | When a bounty opens (or is already open when you log in) and when it closes |
| Chat notice for a free task | on | When a new slayer task becomes free while you're logged in |
| Slayer task infobox | on | |
| Bounty infobox | on | Shows how many are open, with the list on hover |
| Right-click lookup | on | Adds "Sanguine lookup" to player name menus |

## Building

You need a JDK (11 or newer) set as `JAVA_HOME`.

- `./gradlew build` compiles and runs the tests.
- `./gradlew run` starts a RuneLite client in developer mode with the plugin loaded. To log
  in with a Jagex account, follow
  https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts first.
