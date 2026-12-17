# HearthTube Mobile

The phone and tablet app. **Early: published as a pre-release since 2026.12.17, and not yet tried on a real supervised phone.** It is a
separate app (`com.thesiegs.hearthtube.mobile`) built from the same code as the TV app, so the kids' protections work
the same way.

## What it is

- One Android app for phones and tablets (Android 12 and up). It has its own touch screens; everything behind them is
  the TV app's: the YouTube service, the presenters, the video player engine, the parent PIN, blocked words, the
  AI-channel list, the no-Shorts rule and the daily allowance.
- Works as an ordinary YouTube client on anyone's phone or tablet, and as a locked-down one on a kid's. For a kid it
  is meant for a supervised Google account in Family Link: the kid is signed in to YouTube with that account, so
  YouTube's own content level and channel blocks apply, and HearthTube adds its own on top.
- It lives in the `hearthtubemobile` module. `common` holds everything it shares with the TV app.
- **It looks like HearthTube on the TV.** The same wallpaper behind every screen (Bing's picture of the day, or
  Hearth's own when Hearth is on the device), under a shade that is darker at the top and bottom; dark glass pills for
  the sections and buttons, the open one in white; rounded cards with the "Likely AI" label; and Hearth's accent color on
  the Search and Settings buttons, switches and the player's seek bar. The video itself stays on black.
- **The same settings as the TV app, by the same names.** Both apps make their Settings menu from one list
  (`HearthSettings`): Accounts, Look and layout, Player, Content and safety, Language/Country (only without Hearth) and
  About, in that order. The TV adds Cast from phone, General, Search and Backup/Restore. On the phone, Look and layout is
  the accent color and the wallpaper; Player is playback mode, video presets, buffer, speed, audio language and
  subtitles; Content and safety holds blocked words, the AI-channel label, Shorts, what to hide, SponsorBlock and
  DeArrow; About names the day's picture and its photographer. A page opens over the Settings menu, and Back goes
  back to it, as on the TV; Back again closes Settings.
- **Four destinations on a bottom bar** (a side rail on the start edge from 600 dp of width, so on a tablet or a phone
  turned sideways): Home, Subscriptions, Library and Search, as floating dark glass with the open one in white.
  - **Home** holds the TV's sections as chips across the top: the sections the person chose as tabs on the TV (Edit menu
    and tabs) first, in that order, then the rest (Sports, Live, News, Podcasts...).
  - **Subscriptions** keeps the channels' circles; a long press on one opens the channel's menu.
  - **Library** holds the library list (Continue watching is Home's first row; History and the playlists are rows
    inside Library), Watch later and the play queue, as chips.
  - **Search** opens the search screen with the keyboard up.
  A destination remembers the chip last picked in it. A tap on the destination that is open scrolls to the top. Back
  from Subscriptions or Library goes to Home; Back at Home leaves the app. The open destination and chips survive a
  turn of the screen and the system stopping the app (they are in its saved state; not a swipe away from recents).
- **The bars get out of the way.** On a phone the chips and the bar slide away as the list goes down, come back as it
  goes up, and are always there at the top; a rail on a tablet stays. Every bar item and chip is at least 48 dp, has a
  name for screen readers, and its text follows the system font size (the bar's labels shrink a little before they would
  be cut).
- **Sub-pills, like the TV's strip under its tabs.** A section with several rows (Ambiance: Fireplace, Rain...;
  Podcasts; Music) has a second row of pills under the chips, one per row, and shows the picked row's videos.
  A channel's page (Videos, Playlists, Live...) and a search with several shelves have the same strip under their top
  bar. In Subscriptions the strip is the channels' circles.
- **Home starts with "Continue watching"** (the most recent history), so a video is resumed from the first screen in
  one or two taps. The TV's Home has the same row.
- **A channel is one tap away.** The channel's name under a card opens the channel's page.

## Adults and kids

- **Anyone else's device works as a normal YouTube client.** Sign in from the Sign in button wherever a screen needs an
  account (it can open the sign-in page right on the phone). Settings holds accounts, content and safety (blocked words among it) and a switch for
  kids mode.
- **A Family Link device starts in kids mode.** The app looks for the restrictions Family Link puts on a supervised
  user, and treats the device as a kid's when it finds them. Whoever sets the device up can also switch kids mode on
  by hand (Settings → Kids mode on this device). Switching it off on a device that Family Link supervises doesn't
  work: supervision wins. **Not yet confirmed on a real phone:** if the check misses, the device acts as an adult's
  until kids mode is switched on by hand. `adb shell dumpsys user | grep -i restrictions` on a supervised phone shows
  what Family Link sets.
- **In kids mode, nobody signed in means nothing to see.** The home screen, search results and channel pages stay
  empty ("Ask a parent to sign in"), the bottom bar is not drawn at all (only the Parent button is left), and nothing plays, including a video opened from a link. What YouTube lists
  signed out isn't supervised. The TV build follows the same rule now. A kid's phone never shows an account
  chooser and never picks one for the kid: the selected account stays, else the only account is selected. After a
  parent signs in and that leaves several accounts, the parent gets a list and picks; with several and none selected,
  the screens say "Ask a parent to sign in" until a parent picks one in Settings (behind the PIN).
- **The bar follows the kid rules.** A destination with nothing for this person is left off the bar (a kid whose
  account has no subscriptions section, say). A kid's Library has no play queue (adding to it is a parent's, behind
  the PIN). Settings stays the Parent button behind the PIN.
- **The parent PIN.** In kids mode the first parent to open the Parent menu chooses it. It protects that menu,
  signing in, the PIN itself, and what a video's long-press menu holds beyond the TV's kid rule. A kid's long-press
  menu has only "Open channel" and "Subscribe"/"Unsubscribe", as on the TV; blocking channels, playlists and blocked
  words are behind "More (parent)" and the PIN. Outside kids mode none of this asks for a PIN. Five wrong tries lock
  the PIN for a minute (as in Hearth). Known gap: nothing forces the PIN on the very first launch, so on a device that
  is already in kids mode a child who opens the Parent menu before any parent has done so could choose it. Set it up
  before handing the device over.
- **Daily YouTube time.** A parent can set it on a kid's device (15 minutes to 2 hours). It counts what played and
  starts again at midnight. When Hearth is on the device, Hearth's limit takes its place. (The counting is unit
  tested; stopping a video at the limit hasn't been run on a device yet.)
- **Links.** Links to youtube.com and youtu.be can open in this app, so they go through the same filters. Android
  doesn't hand them over by itself: see "Installing" below.
- **Picture-in-picture** for adults: swiping the video down, or leaving the app while it plays, keeps it in a small
  window. Not in kids mode.
- **Left out on purpose:** background play (not offered), voice search, the TV's play queue and notifications
  tabs, boot receivers, overlay and package-delete permissions, and the zip restore screen.

## Installing on a supervised phone

Family Link has no way to push an app that isn't from Google Play. What works (reported by others; confirm on your
device):

1. In the Family Link parent app: the child → Signed-in devices → the device → **Apps from unknown sources** on.
2. On the phone, allow the app you install from (Files, a browser) to install unknown apps, and install the APK.
3. Turn both switches off again.
4. Block the YouTube app and the browsers' youtube.com in Family Link, so a kid can't go around HearthTube.

Things to check on a real device, because nothing documents them: that the app stays installed after the switch goes
off; whether Family Link lists it and can block it or limit its time (the TV shows sideloaded apps without a block
control); and whether the kid can change the default home app.

To make a YouTube link open here after the official YouTube app is blocked, the app must be approved for the
domains: `adb shell pm set-app-links-user-selection --user 0 --package <package> true youtu.be www.youtube.com m.youtube.com youtube.com`
(Android 12 and up; the filter alone isn't enough, since Chrome and the YouTube app are verified for those domains).

## Updates

Its version is the TV app's: a release date (2026.10.18.2) built on the same SmartTube, read from the same file
(`smarttubetv/src/hearthtube/release_version.txt`, through `gradle/hearthtube_version.gradle`), so About shows the same
line in both. The version code rises with every release, which is what an update needs.

Each release publishes `hearthtube-mobile_<abi>.apk` and a feed, `hearthtube-mobile.json`, next to the TV app's
(`release.ps1`). Once a day the app reads the feed on the `stable` release (and `latest` when pre-releases are
included, as they are by default in a pre-release build), downloads the APK for its ABI, and keeps it only if it
matches the release asset's digest and is HearthTube signed with this app's key (`PhoneUpdater`). It installs
with the screen off and no call. The first update needs one tap (offered when the app opens, and in About); after
that HearthTube is its installer of record and updates go in without asking. If Family Link blocks installs, About
says so and nothing else happens. It never offers SmartTube's updates. Android's developer verification (from 2026 in some countries,
worldwide in 2027) will need the package registered; the limited-distribution account (up to 20 devices) fits a
family.

Android 12 is the minimum because that is the first version where an installer (a store, or an updater of its own) can
update an app it installed without asking. On older versions every update would show the install prompt.

## Signing

Release builds are signed with the same key as Hearth and the TV app (certificate SHA-256 in the
[technical notes](technical.md)), so Hearth can trust the app by its package and certificate. The key stays in the
git-ignored local file `keystore.properties` points at; nothing here needs it except a release build. A debug build
has its own package (`.debug` added) and the debug key, which Hearth doesn't trust.

## For developers

```sh
.\gradlew.bat :hearthtubemobile:assembleDebug          # one APK per ABI in hearthtubemobile/build/outputs/apk/debug
.\gradlew.bat :hearthtubemobile:assembleRelease        # signed when keystore.properties points at the key
.\gradlew.bat :hearthtubemobile:testDebugUnitTest      # unit tests
.\gradlew.bat :hearthtubemobile:lintDebug
```

JDK 17, as for the TV app. CI builds, lints and tests it next to the TV app.

How it is put together:

| Part | What it does |
|---|---|
| `MobileApplication` | Registers which screen shows each shared view (`ViewManager`) |
| `MobileSplashActivity` | The launcher. The shared splash presenter starts the kids filters and reads the link or search the app was opened with. Nothing else may be the launcher |
| `browse/`, `search/`, `channel/` | Touch screens on one shared `ui/VideoGrid` (one column on a phone, more on a tablet) |
| `playback/MobilePlaybackActivity` | ExoPlayer's controls over the TV app's player engine and presenter; pauses when headphones are unplugged |
| `dialogs/MobileDialogActivity` | Draws every settings screen and menu the shared presenters build; a dialog opened from a dialog goes on its stack (Back returns to the page before) |
| `parent/MobileParentMenu`, `signin/` | The parent's menu and the sign-in code screen |
| `ui/KidGate` | "Kids mode and nobody signed in": every video screen asks it |
| `ui/KidMenu` | A long-press menu: the TV's, or on a kid's phone only channel and subscribe (the rest behind the PIN) |
| `browse/NavBar`, `NavRules`, `NavState`, `ScrollHide` | The bottom bar or rail, and the plain-Java rules behind it (which destinations a person gets, each one's chips, Back, the saved state, hide on scroll), unit tested |
| `ui/SubPillStrip` | The strip of sub-pills under a screen's top bar, one view for the home screen, channels and search |

Shared pieces added for it in `common`: `KidsDecision` and `KidsMode` (is this a kids device), `LocalAllowance` (the
daily limit without Hearth; the day never goes back or skips ahead when the phone's date is changed), the signed-out rule in `KidsRefused`, and `MotherActivity.initDpi()` made overridable
(the TV's fixed-width scaling is wrong on a phone).

## Open

- Tablet and phone layouts are checked on emulators only. Hearth's own wallpaper and accent reach the app only once
  Hearth accepts its package; until then it shows Bing's picture and the default accent.
- Suggestions while typing in search, the player's suggestion rows, comments and chat, subtitles menus.
- With Hearth on the phone (a launcher), reading its profile and allowance like the TV does: needs a package
  and signing agreement on Hearth's side.
