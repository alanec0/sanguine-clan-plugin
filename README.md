# Sanguine Clan

RuneLite plugin for members of the Sanguine clan. It puts your points and rank, your
Sanguine Slayer task, the clan's raid groups and its open bounties in a side panel. You can
also get a new slayer task from it, start or join a raid group and look up other clan
members by name. Clan staff get extra tools for checking the in-game clan against the
clan's data.

It doesn't do anything in game for you. It shows clan info, lets you start and join raid
groups, and if you turn it on, sends the clan the raids you finish with clanmates.

![The Sanguine Clan side panel](images/panel.png)

## Setup

1. Run `/apitoken create` in the clan Discord. Only you can see the reply, and that's your
   token.
2. Paste it into **API token** in the plugin settings.

Staff tools show up once the clan owner has run `/apitoken staff` for you, and only while
you're on the mod team.

## What you get

- **Your account:** points, clan points and progress to your next rank.
- **Slayer task:** the boss you're on, what counts, when your next free task is, tasks
  completed and skips. Click the "Show the drops that count" line to list them.
- **Slayer buttons:** get a task, get a new one or skip, same as `/slayer` in Discord. It
  asks before replacing a task, and the new one still gets posted in the slayer channel.
  Buy skips with clan points, same as `/slayer buy-skip`.
- **Raid groups:** find a team on the Raids tab for a raid you're about to run. Each open
  group shows who's in it, the roles it needs, the loot rule, its intensity if the leader
  set one (learner, chill or efficient) and its leader's world (read from the in-game clan
  chat). Your own group also shows when it closes. Join one, or start your own; you can be
  in one at a time. Groups are also posted in the clan Discord, where members without the
  plugin can join. When the leader's raid begins the group closes to joins, and the
  leader can reopen it to fill a spot. A group closes when its leader closes it, after 30
  minutes without a join, 2 hours after its last raid began, or once its leader has been
  logged out for 10 minutes.
- **Bounties:** every open bounty with the boss, reward, winners left, when it ends, who
  has claimed it and with what, and what counts.
- **Events:** what the clan is running right now (boss, skill and raid of the week and the
  votes that pick them, learner raids and their sign-ups, a slayer competition, a tile race
  or bingo) and when each ends, with the icon of the week's boss, skill or raid. A weekly
  event shows its top 3 and your place, from Wise Old Man. A learner event shows how many
  have signed up. Click one to open its page, or for a vote or a learner event, its post in
  Discord.
- **Announcements:** the last few things staff posted in the Discord's announcements and
  events channels, and the bot's results posts, each as its headline and key lines. Ones
  posted since you last closed the panel are marked New.
  Click one to open it in Discord.
- **History tab:** your last five point changes (how many points or clan points, when, and
  what each was for), the top ten on this month's points board with your own place and
  points on it, and who you've raided with (from the clan's recorded raids;
  #team-raid-submissions is a click away): their current name, raids together, and the last
  raid and date.
- **Clan raids:** with **Submit clan raids** on, a raid you finish in a party of only clan
  members (Chambers of Xeric, Theatre of Blood, Tombs of Amascut or the Fractured Archive,
  two or more of you) earns the same clan points as `/submitraid`, automatically. If the
  raid's time is a personal best for any of you, that goes on the clan's PB board too, with
  a screenshot. One of you having it on is enough.
- **Lookup:** type a name, or right-click one in chat, the clan list or your friends list
  and pick "Sanguine lookup". Shows whose account it is, in-game clan rank, previous names,
  points, clan points, slayer tasks, alts and raids with you. Look up a previous name and
  it shows which account had it.
- **Infoboxes:** one for your task and one for open bounties.
- **Chat messages:** when a bounty opens or closes, when a raid group opens or yours
  changes, when an event starts, a vote opens or sign-ups open (also one from the
  last day that you weren't logged in for), when a new task is free, and when there are new
  announcements, including ones posted while you were logged out. They show in the Clan
  tab, and only you see them.

Infoboxes and those chat messages can each be turned off in the settings. Click the header of a
section (Slayer task, Bounties, the staff roster lists and so on) to hide it; click again to bring it
back. The plugin remembers which ones you've hidden, and whether the drops list is open.

## Staff tools

Staff get a **Staff** view next to the member one, with three tabs. A number on a tab is
how many things on it need doing.

**Now**

- **Lookup:** the member lookup, plus the rank the account should hold, its rank in game,
  Discord join date, last recorded activity, any blacklist entry, and what the clan knows
  about a name that isn't a member's.
- **Waiting on staff:** how many applications and raid, PB and event submissions are
  waiting. A row with a link opens it in the browser. You can get a chat message for what
  is waiting when you log in, and again whenever one of them grows.
- **Applicants:** everyone who has applied and isn't confirmed, by name. The ones already
  in the in-game clan come first, then the ones in the clan chat. Someone already in the
  clan has a **Copy** button that puts their `/confirm` command on the clipboard, to paste
  into Discord.
- **Guests in clan chat:** every guest in the clan chat, labelled as a member's alt, a
  member guesting, an applicant, someone in the Discord, blacklisted (with the reason) or
  unknown. Unknown, blacklisted and applicants come first. You can get a chat message when
  a guest joins, once per guest per login.

**Ranks**

- **Rank changes:** accounts whose in-game rank differs from the rank their points earn,
  as `current -> expected`. Alts are marked with their owner. Members whose rank isn't set
  by points aren't listed. **Copy** puts the list on the clipboard.
- **Blacklisted, in the clan:** accounts in the in-game clan whose name is on the
  blacklist, with the reason.

**Roster**

- **Roster age:** how old the newest roster the clan API holds is, whoever uploaded it.
  The API acts on none older than a week.
- **Probable name changes:** an unknown account that's very likely a known one under
  a new name. **Copy** gives the `/renamealt` command for an alt, and the new name for a
  main, whose name is their Discord nickname.
- **Left the clan, still verified:** verified members whose main used to be in the in-game
  clan and is gone.
- **In the clan, unknown:** accounts in the in-game clan that match no verified member
  or registered alt.
- **Verified, not in the clan:** verified Discord members whose main isn't in the in-game
  clan.
- **Joined in the last 7 days:** accounts new to the in-game clan, newest first, each
  labelled as a member, a member's alt, an applicant or unknown.
- **Quiet for N+ days:** members with no drop, raid, task, event placement or PB recorded
  for that long (60 days by default). It doesn't measure time played, so someone who plays
  daily and never submits anything is listed too.

Ranks and guests are only checked while you're on an account in Sanguine PvM.

## What it sends

The plugin only talks to the clan's own API, and only once you've entered a token. It
doesn't touch Wise Old Man, the wiki, the hiscores or Discord.

- A sync is ten GETs: `/me`, `/bounties`, `/members/{id}/slayer`, `/members/{id}/rank`,
  `/members`, `/events`, `/announcements`, `/members/{id}/points`, `/members/{id}/raids` and
  `/leaderboard?period=month`.
  It runs when you log in and then every 10 minutes. You can change the interval, but it
  never syncs more than once a minute, Refresh button included.
- For staff a sync is three more GETs: `/known-names`, `/approvals` and `/roster-check`.
- Between syncs, one GET of `/raid-groups` a minute while you're logged in, plus one at
  login and after each change you make. It also tells the API a group's leader is still
  online. After a failure it waits 1 minute, then 2. With the raid finder off, it's sent
  once per refresh interval.
- Every request has your token and the name of the account you're logged in to. Apart
  from the raid group requests and the two opt-in uploads, all below, nothing else about
  you or your game is sent.
- If a sync fails it backs off: 1 minute, then 2, 4 and so on, up to the refresh interval.
  If your token is rejected it stops syncing until you change the token or log in to
  another account.
- The slayer button sends one `POST /members/{id}/slayer/tasks` per press, for you only,
  and it's never retried. If no answer comes back, the panel says your task may or may not
  have changed and waits for the next sync to find out. If you've picked up a different
  task in Discord since the panel last synced, nothing changes.
- Buying skips sends one `POST /members/{id}/slayer/skip-purchases` per confirmed purchase,
  with how many and the price you were shown, and it's never retried. If the price has
  changed, nothing is bought.
- Raid groups, one request per press, never retried: starting sends `POST /raid-groups`
  (raid, team size, route, raid level, loot, intensity, role), joining
  `PUT /raid-groups/{id}/members/{id}` (role), leaving `DELETE` on that address, and
  reopening `PATCH /raid-groups/{id}`. Removing someone as the leader is the same
  `DELETE` with their Discord id, as the API listed it.
- One is sent without a press: that `PATCH`, each time a raid begins for a group you lead.
- Clan members see the account name you started or joined on, in the plugin and in Discord.
- Lookups and the guest check use what's already downloaded, so looking someone up or a
  guest joining sends nothing. The right-click option only opens the panel.
- Clearing the token or turning the plugin off stops a sync in progress and clears what
  was downloaded. Logging in to a different account clears it too and syncs again for that
  account.

### The roster upload

Staff only, off by default, with its own switch. When it's on, the plugin sends the in-game
clan member list (each account's name, rank and join date, plus the clan's name) to
`POST /roster-snapshots`. The Discord bot uses it for its nightly roster report.

- It only uploads while you're on an account in Sanguine PvM, so an account in another
  clan never uploads that clan.
- It uploads once after login and again only when the list changes, at most once every 10
  minutes. A failed upload is retried after 10 minutes.
- Nothing about players who aren't in the clan is sent.

### Raid submissions

Off by default, with its own switch (**Submit clan raids**). When it's on and the game
says you completed a raid, the plugin reads the raid's party from the client. If the party
is two or more and every name in it is on your clan's member list, it sends one
`POST /raids` with the raid's name, the party's names, the completion times the game
printed and, for Tombs of Amascut, the raid level. The clan records it and pays its clan points
like an approved `/submitraid`, files the time as a personal best for each member whose
best it is, and announces both in Discord.

The Chambers of Xeric lists its party only in the Raiding Party tab. When that tab isn't
showing at the end, the party is the players the plugin saw inside the raid, and only if
they number the team size the game printed. It keeps those names in memory and adds none
while the switch is off. They are forgotten when the raid is completed, when the next one
begins, and when the switch or the plugin is turned off.

When the clan API answers that the time is a personal best, the plugin sends one more
request, `PUT /personal-bests/{id}/screenshot`: a JPEG of the game as it looked when the
raid ended, which goes on the PB's post in Discord. It shows what was on your screen, the
chat box included. Split private messages (the game's "Split friends private chat"
setting) are hidden from it; private messages shown inside the chat box are not. No
screenshot is sent for a raid that set no personal best.

- It only sends while you're on an account in Sanguine PvM.
- A party with anyone outside the clan is never sent, and neither is a screenshot of it.
  Entry modes earn nothing and aren't sent either.
- Everyone in the party with the switch on sends the same raid. It is recorded once.
- When a raid is sent, chat says whether it was recorded. When a Chambers of Xeric party
  can't be worked out and everyone seen was in the clan, chat says the raid wasn't sent.
- With the switch off, chat mentions it once per session when you finish a clan-only raid
  (in the Chambers of Xeric, only with the Raiding Party tab showing).

## Settings

| Setting | Default | Notes |
| --- | --- | --- |
| API token | empty | From `/apitoken create` in the clan Discord. Nothing is sent until it's set |
| Refresh every | 10 minutes | 5 to 240 |
| Chat notice for bounties | on | When a bounty opens (or is already open when you log in) and when it closes |
| Chat notice for a free task | on | When a new slayer task becomes free while you're logged in |
| Chat notice for events | on | When an event starts, a vote opens or sign-ups open, or did in the last day |
| Chat notice for announcements | on | New announcements, including ones posted while you were logged out |
| Chat notice for raid groups | on | When a raid group opens (or is already open when you log in) and when yours changes |
| Slayer task infobox | on | |
| Bounty infobox | on | Shows how many are open, with the list on hover |
| Right-click lookup | on | Adds "Sanguine lookup" to player name menus |
| Submit clan raids | off | See "Raid submissions" |

Staff settings are in the Moderation section, which is closed by default and does nothing
without staff access.

| Setting | Default | Notes |
| --- | --- | --- |
| Upload clan roster | off | See "The roster upload" |
| Chat notice for guests | Unknown or blacklisted | Off, unknown or blacklisted (applicants too), or every guest |
| Chat notice for work waiting | on | What is waiting on staff as you log in, and again when a queue grows |
| Quiet after (days) | 60 | 0 turns the "Quiet for" list off |

## Building

You need a JDK (11 or newer) set as `JAVA_HOME`.

- `./gradlew build` compiles and runs the tests.
- `./gradlew run` starts a RuneLite client in developer mode with the plugin loaded. To log
  in with a Jagex account, follow
  https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts first.
