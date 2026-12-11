# HearthTube boundaries

One page: what HearthTube owns, what it offers other apps, what it uses from them, and what it must leave alone.
Each interface has a detail page in this folder. Where another project owns an interface, its doc wins; the pages here
only say what HearthTube uses and which code does it.

HearthTube is two Android apps from this repository: `com.thesiegs.hearthtube` (Google TV) and
`com.thesiegs.hearthtube.mobile` (phones and tablets). It isn't a Home Assistant integration.

## Owns

- **Its watch log**: the videos a kids profile started (`WatchLogData`), kept in the app whatever else is installed.
- **The lists it applies**: a parent's blocks as last handed over by Hearth TV or set behind the PIN (`ParentBlockData`),
  and what a kid hid or blocked themselves (Not interested, Don't show this creator, own blocked words; `KidBlocks`).
- Its own settings, signed-in accounts, and the links from a Hearth TV profile to an account (`hearth_profile_links`).
- When neither Hearth TV nor Glint is there: its own countdown of the last allowance it was given, and a phone's own
  limit and PIN set in the app ([technical.md](../technical.md#how-it-works-with-hearth)).

## Exposes

| What | Who uses it | Detail |
|---|---|---|
| Intent `com.thesiegs.hearthtube.action.OPEN_SETTINGS`, String extra `section` | any app (Hearth TV's settings) | [open-settings.md](open-settings.md) |
| Plays a `https://www.youtube.com/watch?v=<id>` `ACTION_VIEW` link aimed at it | Hearth TV (search results; its proposed `hearth.play_on_tv`) | Hearth TV's [provider contract](https://github.com/theSiegs/HearthTV/blob/master/docs/provider-contract.md#proposed-playing-a-video-from-home-assistant) |
| Release signing certificate, SHA-256 `243bf074…2396d4c`, shared with Hearth TV | Hearth TV (answers only this certificate) | [technical.md](../technical.md#signing) |
| Release feeds `stable` and `latest` on its GitHub releases | its own updater, and Hearth TV, which updates it when it is the installer of record | [technical.md](../technical.md#versions-and-updates) |
| A media session with the playing video's title and channel (on by default, Hearth TV's `ha_share_now_playing` can turn it off) | anything that reads Android's media sessions (Home Assistant's Android TV integrations, for one) | [technical.md](../technical.md#how-it-works-with-hearth) |

## Consumes

| What | Owner | Version HearthTube speaks | Detail |
|---|---|---|---|
| Hearth TV's profile provider `content://com.thesiegs.hearth.profile` (`/active`, `/wallpaper`, `verify_parent_pin`, `report_playing`, `report_started`, `report_kid_blocks`) | HearthTV | 10 (the current one); older ones read as far as they go | [hearth-tv-provider.md](hearth-tv-provider.md) |
| Hearth TV's time's up card, intent `com.thesiegs.hearth.action.TIME_UP` | HearthTV | Hearth TV after 2026.11.07 | [hearth-tv-provider.md](hearth-tv-provider.md#the-times-up-card) |
| Glint's provider `content://com.thesiegs.glint.hearthtube` (phones and tablets only) | Glint | 3 (Glint is at 4) | [glint-provider.md](glint-provider.md) |
| YouTube itself, through SmartTube's libraries | upstream SmartTube | SmartTube 32.77 | [technical.md](../technical.md) |

HearthTube reaches Home Assistant only through Hearth TV (on the TV) or Glint (on a phone). It has no Home Assistant
address or token of its own.

## Must not

- Replace Family Link, or need Home Assistant: without either, HearthTube still works and keeps its own limits.
- Decide rules about a person or device (screen time, schedules, bedtime, approvals, Parent PINs). Hearth owns those;
  HearthTube applies what Hearth TV or Glint hands it, and keeps the last answer only to stay safe while they are silent.
- Talk to a TV's ports (7676 pop-ups, 7677/7678 remote) or to Home Assistant directly.
- Write into Hearth TV's or Glint's data except through the calls listed in their contracts.
- Take back a parent's block in a kids profile, or let a kid do so.

## Versions

| What | Version |
|---|---|
| SmartTube base | 32.77 |
| minSdk | 31 for both apps (the `hearthtube` TV flavor and the mobile app) |
| Hearth TV provider contract | knows up to 10 (`HearthProfile.KNOWN_CONTRACT`); logs once when Hearth TV reports a newer one |
| Glint ↔ HearthTube contract | speaks 3 (`GlintChannel.CONTRACT`), reads answers from 2 up |
| Minimum Home Assistant | none: HearthTube isn't an HA integration and never calls HA |
