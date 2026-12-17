<p align="center">
  <img src="docs/images/icon.png" width="112" alt="HearthTube logo">
</p>

<h1 align="center">HearthTube</h1>

<p align="center">An ad-free YouTube app for Google TV, made for families: no Shorts or AI-made channels in kids' profiles, and limits a parent sets.</p>

HearthTube is a fork of [SmartTube](https://github.com/yuliskov/SmartTube) with family features added. It's for
families who want their kids on YouTube on the TV without ads, Shorts or AI-made channels, and with the limits they
set in Family Link and (optionally) the [Hearth TV](https://github.com/theSiegs/HearthTV) launcher.

> [!NOTE]
> **Early development.** Every build so far is a pre-release, and things change between versions. The TV app is tested
> on Google TV. The phone and tablet app had its first pre-release in December 2026 and hasn't been tried on a real
> supervised phone yet.

## Features

**In kids' profiles**
- **Only what their account allows.** The kid's supervised YouTube account decides; the content level and channel
  blocks set in Family Link apply. Without a signed-in account, nothing shows or plays.
- **No Shorts**, and no TikTok or Instagram clip compilations.
- **No AI-made channels**, from the [AiSList](https://github.com/Override92/AiSList) lists, refreshed daily.
- **Blocked words.** Videos with them in the title or channel name don't show up or play.
- **No nagging.** What's filtered out simply isn't there; there are no "you can't watch this" messages.
- **A parent PIN** guards settings, accounts and blocking. Kids can still subscribe to channels and hide videos or
  creators they don't want.
- **A watch log** of what the profile started, kept apart from YouTube history, for a parent to read behind the PIN.

**For everyone**
- No ads. Shorts are off unless you turn them on.
- A "Likely AI" label on videos from AI-made channels.
- Hide a video, or "Don't show this creator", from a video's menu; one panel shows what's hidden and brings it back.
- Report a video or channel (AI generated, not for some ages, sponsored, other). Reports are saved on the device
  (Settings > General > Reports) for you to share as text; nothing is sent.
- Home starts with Continue watching; a Library with history, Watch later and playlists; subscriptions as channel
  circles.
- Even volume between videos (loudness normalization).
- SponsorBlock (on by default) and DeArrow (off by default).
- Cast from a phone to the TV. In a kids profile a parent approves each phone with the PIN first.

**With the Hearth TV launcher**
- Each Google TV profile gets its own YouTube account; switch profiles and HearthTube switches account.
- A daily YouTube time limit per kid, and bedtime or school-time locks when Hearth is connected to Home Assistant.
  When time is up the kid can ask for more from HearthTube. A parent's PIN can let one more video play to its end.
- If Hearth TV goes quiet, HearthTube keeps enforcing the last limit and lock it was given.
- Each kid's watch log goes up to Hearth TV, and blocks a parent sets there (or in Home Assistant) come down to the
  kid's HearthTube, so a parent doesn't have to go to the kid's TV.
- Hearth TV installs HearthTube on every profile and keeps it up to date.
- Family Link's own screen time still applies.

**HearthTube for phones and tablets** (early): the same filters, parent PIN and daily limit on Android phones and
tablets, as a separate app. See [docs/mobile.md](docs/mobile.md).

## What it doesn't do

- It doesn't replace Family Link. Set content levels and screen time there; HearthTube makes sure they apply.
- It doesn't watch the videos for you. It filters by Shorts, words and a list of AI channels, not by what's said.
- The kids features need Google TV profiles with Family Link.

## Requirements

- A Google TV (or Android TV) device with **Android 12 or later**.
- For the phone app: Android 12 or later.

## Install

**With Hearth TV:** open Hearth TV's **Settings > System > Updates** and install HearthTube. Hearth TV keeps it up to
date.

**Without Hearth TV:** install the free **Downloader** app on the TV and enter:

```
https://github.com/theSiegs/HearthTube/releases/download/latest/hearthtube_universal.apk
```

**Phone or tablet:** download `hearthtube-mobile_universal.apk` from the
[latest release](https://github.com/theSiegs/HearthTube/releases/tag/latest) and allow the browser or file manager to
install it.

Other files and ways to install: [technical notes](docs/technical.md).

## Updates

HearthTube updates itself from this repository's [GitHub releases](https://github.com/theSiegs/HearthTube/releases):
pre-releases under the tag `latest`, releases under `stable`. **Settings > About > Include pre-releases** chooses which.
It only installs an update that is HearthTube, newer, and signed with the same key.

- On a TV, only the copy in the TV owner's profile checks, and not when Hearth TV handles the updates.
- On a phone, it checks once a day and installs while the screen is off. The first update asks for one tap.

## Privacy

No ads, no analytics, no HearthTube account or server. Besides YouTube, HearthTube connects to GitHub (updates and
the AI-channel list), SponsorBlock, DeArrow and Return YouTube Dislike (each can be turned off), and, with Hearth TV,
shares play time for the daily limit. Details: [PRIVACY.md](PRIVACY.md).

## Building

JDK 17. Clone with submodules (`git clone --recursive`), then:

```sh
./gradlew :smarttubetv:assembleHearthtubeDebug      # TV app
./gradlew :hearthtubemobile:assembleDebug           # phone and tablet app
```

Release builds need the signing key, which isn't in the repository.

## Help and feedback

Open an [issue](https://github.com/theSiegs/HearthTube/issues). HearthTube isn't part of SmartTube, so please report
HearthTube problems here, not there.

## License and credits

[MIT](LICENSE), as SmartTube. HearthTube is built on:

- [SmartTube](https://github.com/yuliskov/SmartTube) and [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore)
  by Yuriy Liskov and contributors (HearthTube uses a [fork](https://github.com/theSiegs/MediaServiceCore) of
  MediaServiceCore)
- [ExoPlayer](https://github.com/google/ExoPlayer) and code from [NewPipe](https://github.com/TeamNewPipe/NewPipe)
- [SponsorBlock](https://github.com/ajayyy/SponsorBlock) and DeArrow by Ajay Ramachandran,
  [Return YouTube Dislike](https://returnyoutubedislike.com)
- [AiSList](https://github.com/Override92/AiSList) AI-channel lists by the AiSList contributors, under
  [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/); a copy ships with the app
- [Material Design icons](https://github.com/google/material-design-icons)

It works with [Hearth TV](https://github.com/theSiegs/HearthTV) and [Hearth](https://github.com/theSiegs/Hearth)
for Home Assistant. Developed with AI assistance.
