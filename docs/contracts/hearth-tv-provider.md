# Hearth TV's profile provider (HearthTube's side)

**Owner: HearthTV.** The contract is Hearth TV's
[provider-contract.md](https://github.com/theSiegs/HearthTV/blob/master/docs/provider-contract.md) in the HearthTV
repository; where this page and that one differ, that one wins. Current version: **10**. Earlier copies of HearthTube's
docs pointed to the Hearth repository and said "up to 7"; both are out of date.

HearthTube is the provider's only client. This page lists what HearthTube uses and where in its code, so a change on
either side can be checked against the other.

## Finding and trusting Hearth TV

- Authority `com.thesiegs.hearth.profile`; a debug HearthTube also tries `com.thesiegs.hearth.debug.profile` after it
  (`HearthProfile.HEARTH_PACKAGES`, `ACTIVE_URIS`). The old `com.leanbitlab.ltvL.profile` is not tried; the contract
  calls accepting it optional.
- The provider's package must be signed with Hearth TV's release certificate
  (`243bf074648ab3bfebb260d129e7c8203b407ca7677507ce93dbe72b02396d4c`); a debug HearthTube also trusts the shared debug
  key (`HearthProfile.HEARTH_CERTS`). The older release certificate the contract still lists is not accepted.
- Visibility: the `hearthtube` flavor's manifest queries the provider and both Hearth TV packages
  (`smarttubetv/src/hearthtube/AndroidManifest.xml`).

## What HearthTube reads from `/active`

All columns of contract 10 are read in `HearthProfile` (constructor). Columns newer than 1 are read only when present,
and `ha_share_now_playing` (7), `parent_blocks` (8) and `kid_unblocks` (10) only when `contract_version` says Hearth TV
has them. A Hearth TV newer than 10 is logged once and read as 10.

| Contract | What HearthTube does with it |
|---|---|
| 1-5 | Profile following, wallpaper (`/wallpaper` too), accent, clock, language, kids profile, screen time up, `profile_ready`, `updates_hearthtube` (its own updater steps aside) |
| 6 | YouTube minutes left and the schedule lock (`HearthAllowance`, `HearthScreenTime`) |
| 7 | `ha_share_now_playing`: whether the media session shows what plays |
| 8 | `parent_blocks`: the parent's blocks, applied in a kids profile (`ParentChannel` → `ParentBlockData`) |
| 10 | `kid_unblocks`: what a parent took back of the kid's own hides (`ParentChannel` → `KidBlocks.applyUndo`) |

## Calls HearthTube makes

| Call | Code | Notes |
|---|---|---|
| `verify_parent_pin` | `HearthProfile.verifyParentPin` | |
| `report_playing` (`ms`, at most 10 minutes) | `HearthProfile.reportPlaying` | `HearthAllowance` reports in pieces of at most `MAX_REPORT_MS`; a bigger one isn't sent |
| `report_started` (`time_ms`, `video_id`, `title`, `channel`, `channel_id`, `parent_approved` when true) | `HearthProfile.reportStarted`, from `ParentChannel` | kept and sent again when Hearth TV's agent isn't connected |
| `report_kid_blocks` (`blocks`) | `HearthProfile.reportKidBlocks`, from `KidBlocks` | the whole list each time it changes |

## The time's up card

When a kid's YouTube time is up, "Ask for more time" starts `com.thesiegs.hearth.action.TIME_UP` aimed at
`com.thesiegs.hearth`, with `package` `com.thesiegs.hearthtube` (`HearthTimeUpActivity`). Not part of the provider's
version; described in the same Hearth TV page.

## When Hearth TV is silent

Covered in [technical.md](../technical.md#how-it-works-with-hearth): HearthTube keeps the last allowance and counts it
down for the rest of the day, and keeps unsent reports.
