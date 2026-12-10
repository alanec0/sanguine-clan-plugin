# Sanguine Clan

RuneLite plugin for members of the Sanguine clan. It puts your points and rank, your
Sanguine Slayer task and the clan's open bounties in a side panel. You can also get a new
slayer task from it and look up other clan members by name. Clan staff get extra tools for
checking the in-game clan against the clan's records.

It doesn't do anything in game for you. It only shows clan info.

![The Sanguine Clan side panel](images/panel.png)

## Setup

1. Run `/apitoken create` in the clan Discord. Only you can see the reply, and that's your
   token.
2. Paste it into **API token** in the plugin settings and turn on **Connect to the clan
   API**.

Staff tools show up once the clan owner has run `/apitoken staff` for you, and only while
you're on the mod team.

## What you get

- **Your account:** points, clan points and progress to your next rank.
- **Slayer task:** the boss you're on, what counts, when your next free task is, tasks
  completed and skips.
- **Slayer button:** get a task, get a new one or skip, same as `/slayer` in Discord. It
  asks before replacing a task, and the new one still gets posted in the slayer channel.
  Buying skips is Discord only.
- **Bounties:** every open bounty with the boss, reward, winners left, when it ends and
  what counts.
- **Lookup:** type a name, or right-click one in chat, the clan list or your friends list
  and pick "Sanguine lookup". Shows whose account it is, in-game clan rank, points, clan
  points, slayer tasks and alts.
- **Infoboxes:** one for your task and one for open bounties.
- **Chat messages:** when a bounty opens or closes and when a new task is free. Only you
  see them.

Infoboxes and chat messages can each be turned off in the settings.

## Staff tools

Staff get a **Staff** view next to the member one, with three tabs. A number on a tab is
how many things on it need doing.

**Now**

- **Lookup:** the member lookup, plus the rank the account should hold, its rank in game,
  Discord join date, last recorded activity, any blacklist entry, and what the clan knows
  about a name that isn't a member's.
- **Waiting on staff:** how many applications and raid, PB and event submissions are
  waiting. A row with a link opens it in the browser.
- **Guests in clan chat:** every guest in the clan chat, labelled as a member's alt, a
  member guesting, an applicant, someone in the Discord, blacklisted (with the reason) or
  unknown. Unknown and blacklisted come first. You can get a chat message when a guest
  joins, once per guest per login.

**Ranks**

- **Rank changes:** accounts whose in-game rank differs from the rank their points earn,
  as `current -> expected`. Alts are marked with their owner. Members whose rank isn't set
  by points aren't listed. **Copy** puts the list on the clipboard.
- **Blacklisted, in the clan:** accounts in the in-game clan whose name is on the
  blacklist, with the reason.

**Roster**

- **Probable name changes:** an unrecorded account that's very likely a recorded one under
  a new name.
- **Left the clan, still verified:** verified members whose main used to be in the in-game
  clan and is gone.
- **In the clan, unrecorded:** accounts in the in-game clan that match no verified member
  or registered alt.
- **Verified, not in the clan:** verified Discord members whose main isn't in the in-game
  clan.
- **Quiet for N+ days:** members with no drop, raid, task, event placement or PB recorded
  for that long (60 days by default). It doesn't measure time played, so someone who plays
  daily and never submits anything is listed too.

Ranks and guests are only checked while you're on an account in the clan named in the
**Clan name** setting.

## What it sends

The plugin only talks to the clan's own API, and only after you turn the connection on. It
doesn't touch Wise Old Man, the wiki, the hiscores or Discord.

- A sync is five GETs: `/me`, `/bounties`, `/members/{id}/slayer`, `/members/{id}/rank`
  and `/members`. It runs when you log in and then every 10 minutes. You can change the
  interval, but it never syncs more than once a minute, Refresh button included.
- For staff a sync is three more GETs: `/known-names`, `/approvals` and `/roster-check`.
- Every request has your token and the name of the account you're logged in to. Nothing
  else about you or your game is sent.
- If a sync fails it backs off: 1 minute, then 2, 4 and so on, up to the refresh interval.
  If your token is rejected it stops syncing until you change the token or log in to
  another account.
- The slayer button sends one `POST /members/{id}/slayer/tasks` per press, for you only,
  and it's never retried. If no answer comes back, the panel says your task may or may not
  have changed and waits for the next sync to find out. If you've picked up a different
  task in Discord since the panel last synced, nothing changes.
- Lookups and the guest check use what's already downloaded, so looking someone up or a
  guest joining sends nothing. The right-click option only opens the panel.
- Turning the connection or the plugin off stops a sync in progress and clears what was
  downloaded. Logging in to a different account clears it too and syncs again for that
  account.

### The roster upload

Staff only, off by default, with its own switch. When it's on, the plugin sends the in-game
clan member list (each account's name, rank and join date, plus the clan's name) to
`POST /roster-snapshots`. It's the only thing the plugin ever uploads, and the Discord bot
uses it for its nightly roster report.

- It only uploads while you're on an account in the clan named in **Clan name**, so an
  account in another clan never uploads that clan.
- It uploads once after login and again only when the list changes, at most once every 10
  minutes. A failed upload is retried after 10 minutes.
- Nothing about players who aren't in the clan is sent.

## Settings

| Setting | Default | Notes |
| --- | --- | --- |
| Connect to the clan API | off | Nothing works until this is on |
| API token | empty | From `/apitoken create` in the clan Discord |
| Refresh every | 10 minutes | 5 to 240 |
| Chat notice for bounties | on | When a bounty opens (or is already open when you log in) and when it closes |
| Chat notice for a free task | on | When a new slayer task becomes free while you're logged in |
| Slayer task infobox | on | |
| Bounty infobox | on | Shows how many are open, with the list on hover |
| Right-click lookup | on | Adds "Sanguine lookup" to player name menus |

Staff settings are in the Moderation section, which is closed by default and does nothing
without staff access.

| Setting | Default | Notes |
| --- | --- | --- |
| Clan name | `Sanguine PvM` | Ranks and guests are only checked on an account in this clan. Needed for the roster upload |
| Upload clan roster | off | See "The roster upload" |
| Chat notice for guests | Unknown or blacklisted | Off, unknown or blacklisted, or every guest |
| Quiet after (days) | 60 | 0 turns the "Quiet for" list off |

## Building

You need a JDK (11 or newer) set as `JAVA_HOME`.

- `./gradlew build` compiles and runs the tests.
- `./gradlew run` starts a RuneLite client in developer mode with the plugin loaded. To log
  in with a Jagex account, follow
  https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts first.
