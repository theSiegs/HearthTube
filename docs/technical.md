# HearthTube technical notes

For people sideloading HearthTube, or curious how it works. Parents don't need any of this: see the
[README](../README.md).

## Install files

Every release has four TV files. Hearth picks the right one by itself.

| File | For |
|---|---|
| `hearthtube_universal.apk` | Any device. Use this if you're not sure |
| `hearthtube_armeabi-v7a.apk` | 32-bit systems, which includes most Google TV sticks |
| `hearthtube_arm64-v8a.apk` | 64-bit systems |
| `hearthtube_x86.apk` | x86 devices and emulators |

`adb shell getprop ro.product.cpu.abilist` shows which system you have (`arm64-v8a` first means 64-bit).

```sh
adb install hearthtube_universal.apk
```

The phone and tablet app has the same four, named `hearthtube-mobile_<abi>.apk` (see [mobile.md](mobile.md)).

All files: [releases](https://github.com/theSiegs/HearthTube/releases).

## Versions and updates

- Package: `com.thesiegs.hearthtube`. It installs next to YouTube and SmartTube.
- Versions are release dates: 2026.10.14, then 2026.10.14.2 for a second release that day. Settings → About shows the
  SmartTube version each one is built on.
- There are two channels: pre-releases (GitHub tag `latest`) and releases (tag `stable`). Every release is a
  pre-release for now.
- **Settings → About → Include pre-releases** follows the build you run: on in a pre-release, off in a release. You
  can change it; your choice stands until you install a build of the other kind.
- Only the copy in the TV owner's profile checks for updates. When Hearth updates HearthTube, HearthTube leaves updating
  to Hearth, and Hearth's own "Include pre-releases" switch decides.

## Updating a Google TV that has kids' profiles

Read this before installing or updating anything (HearthTube, Hearth, any app) on a Google TV with a kid's profile. It
has already cost a family their kid's apps once (2026-10-20); it will come up again.

**What happens.** Google TV's home app (`com.google.android.apps.tv.launcherx`) keeps each kid's profile (an Android
user, with Family Link supervision) matched to Google TV's own approved-apps list for that kid. It does this whenever
any app is installed or updated in the owner's user, and at boot. Every non-system app in the kid's profile that is
not on the list is uninstalled (a system app is disabled instead). In the log it reads
`TvProfileHelper: UNINSTALLING package=... because it is NOT in target packagesForProfile`, followed by
`deletePackageX` for that user. The Play Store, Family Link and Hearth don't do it.

**Which apps are on the list.** The ones a parent approved in Google TV: owner profile → Settings → Accounts & Sign
In → the kid → Manage apps. Apps the kid's profile installed from the Play Store opened inside that profile are
**not** added, even when Family Link doesn't block them. HearthTube and Hearth stay because the TV owner's Hearth sets
their block-uninstall flag in the kid's profile; that flag makes Google TV refuse the removal.

**What triggers it.** Any install or update completing in user 0: `adb install -r` with or without `--user` (a plain
one also installs the app into every user), the in-app updater, Play auto-updates of any app, and a reboot or many
profile starts. Adding an app to the kid's user alone didn't (emulator). A stopped kid user is skipped, so the cleanup
is only postponed. No install flag avoids it.

**Before any update**
1. For every profile, record `adb shell pm list packages -3 --user N` (users 0, 10, 11, ...), the disabled list
   (`pm list packages -d --user N`) and `dumpsys activity users | grep mStartedUserArray`.
2. Check that every non-system app in a running kid's profile is approved in Manage apps. If one isn't, don't update:
   approve it first, or accept that it will be removed.
3. Update with `adb install -r --user 0 <apk>`, never a plain `adb install -r`. The in-app updater is equally fine.
4. Record the same lists afterwards and compare. Re-enable Hearth's services after a Hearth install.

**Evidence and open points.** Reproduced on a Google TV emulator, and the Living Room TV log (17:12 on 2026-10-20)
shows the same lines; the investigation and its logs are in the developer's `ht-work/tv-app-removal` folder (not in
the repository). Not yet proven on a real TV: that approving the apps in Manage apps keeps them across an update.
The phone app has no such mechanism (a child's phone has no Google TV home app).

## Signing

Releases are signed with the same key as Hearth, rotated from the earlier development key, so existing installs update
in place. Certificate SHA-256: `243bf074648ab3bfebb260d129e7c8203b407ca7677507ce93dbe72b02396d4c`. Hearth only
trusts a HearthTube signed with it.

## How it works with Hearth

HearthTube reads Hearth's profile provider (`content://com.thesiegs.hearth.profile`). The provider belongs to Hearth
TV, the launcher app (HearthTV repository), and its contract is HearthTV's
[provider-contract.md](https://github.com/theSiegs/HearthTV/blob/master/docs/provider-contract.md), current version 10.
HearthTube uses contract versions up to 10; what it uses from each, and where in the code, is in
[contracts/hearth-tv-provider.md](contracts/hearth-tv-provider.md). All of HearthTube's boundaries are on
[contracts/BOUNDARIES.md](contracts/BOUNDARIES.md).

| What | Since Hearth |
|---|---|
| Profile following, wallpaper, accent, clock and language | earlier versions |
| YouTube time per day and the Home Assistant schedule lock (contract 6) | 2026.10.28 (kids only from 2026.10.49) |
| "Share what's playing with Home Assistant", asked in Hearth's Home Assistant setup (contract 7) | 2026.10.58 |
| A kids profile's started videos up, a parent's blocks down (contract 8) | contract 8 (2026-10-27) |
| A kid's own hides up, a parent's "show it again" down (contract 10) | contract 10 (2026-10-28) |

HearthTube tells Hearth how long videos played (milliseconds only), for the daily limit.

When Hearth is silent (suspended, older than contract 6, or in a kids profile whose Hearth agent isn't connected), the
limit doesn't lapse: HearthTube keeps the last allowance Hearth gave each profile, with the time of that check, and
counts it down itself for the rest of that calendar day. At zero it refuses. Time played meanwhile is not forgotten:
Hearth gets the full figure, ten minutes per report, when it is back. A kid Hearth never gave a limit for has none,
except a limit a parent set on the phone. The bedtime lock needs Hearth and lapses with it. Without Hearth, the day for
the countdown and the phone's own limit never goes back, and a changed device date is ignored while the phone stays
on (a reboot with a later date is taken as a new day).

**Opening HearthTube's settings from another app:** start the action
`com.thesiegs.hearthtube.action.OPEN_SETTINGS`, optionally with a String extra `section`: `general`, `player`,
`accounts`, `blocked_words` or `about`. Without one, or with an unknown one, the main settings menu opens. Kids
profiles ask for the parent PIN first.

```sh
adb shell am start -a com.thesiegs.hearthtube.action.OPEN_SETTINGS --es section blocked_words
```

## Which account a launch uses

Two situations, two rules (`ProfileFollowRule`, applied by `ProfilePickerPresenter.followGoogleTvProfile`):

- **A kid's profile** (a Google TV profile that is its own Android user, or a supervised or kids-mode phone, decided
  by `ParentGate.isKidsProfile`, with or without Hearth). One account is the normal case. HearthTube never shows a
  chooser and writes no links: the selected account stays, else the only account is selected. Nobody signed in is the
  "Ask a parent to sign in" welcome. Adding or changing an account stays behind the parent PIN. More than one account
  can happen (a parent signs in twice, or one Google account has several channels, which YouTube lists as accounts).
  The app never picks one for the kid: right after a sign-in that leaves several accounts, the parent (already past the
  PIN) gets a list and what they pick is selected. With several accounts and none selected (the selected one was
  removed, say) a kid's profile is back at "Ask a parent to sign in", whose button leads a parent, after the PIN, to
  that list. Changing it later: sign out and in again, or the PIN-protected Accounts page. The "Follow Google TV
  profile" switch is not shown in a kid's profile.
- **The TV owner's user**, shared by adults who each have their own Google TV profile. With Hearth, the profile is
  linked to an account under Hearth's lasting profile key. No link: the account named like the profile's first name
  (not one another profile is linked to), with a short message; else the picker, which offers the accounts no other
  profile is linked to, plus "Sign in". A link or a cast never takes the selected account away. One login per
  profile, and an account's own PIN (the lock), stay as they were. Without Hearth, or with following switched off, the
  usual SmartTube launch applies (the account dialog at boot, if turned on).

Links live in `hearth_profile_links` as `link:<key>`; removing an account clears the links to it. Older versions
also saved `kids:<key>` flags and links for kids profiles. A one-time cleanup (flag `kids_profile_links_purged` in
`hearthtube_migrations`) removes the `kids:` flags and the links of kids profiles; in a kid's own copy that is every
link and remembered profile name. The parent PIN and the other settings are not touched.

## Kids profiles

- A Google TV kids profile is its own Android user, with its own copy of HearthTube and its own settings and
  blocked-word list. Adults share the TV owner's copy.
- A kid signed in to their own supervised account only plays what YouTube allows that account. When YouTube refuses a
  video, HearthTube doesn't fetch it another way.
- The parent PIN is Hearth's when Hearth has one. Without it, a kids profile can't choose a PIN: HearthTube's own is
  chosen only without Hearth and before any account is signed in, or in an adult's profile. After five wrong tries
  in a row, each further wrong one makes the pad wait, from 30 seconds doubling up to an hour (as Hearth's PIN does).
- A kids profile with nobody signed in shows and plays nothing, however HearthTube was opened (launcher, link, cast,
  voice or Google TV search, Watch Next, a shortcut): Home says "Ask a parent to sign in", search, channels and the
  player refuse, and the welcome asks for the parent PIN (`LaunchGate`). Adult profiles are unchanged.
- Shorts and TikTok-style clips are blocked in kids profiles even when the process starts without the splash screen
  (`KidsShorts` asks `ParentGate` itself).
- Refused videos close quietly and leave the rows. Only a video opened from a link or a cast shows a short reason.

## Building

Build with JDK 17: `./gradlew :smarttubetv:assembleHearthtubeDebug`. `release.ps1` builds, signs and publishes
releases; it needs the signing key, which isn't in the repository.
