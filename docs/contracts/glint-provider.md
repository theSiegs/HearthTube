# Glint's HearthTube provider (HearthTube's side)

**Owner: Glint.** The contract is Glint's
[glint-hearthtube.md](https://github.com/theSiegs/Glint/blob/main/docs/contracts/glint-hearthtube.md); where this
page and that one differ, that one wins. Glint's current version is **4**; HearthTube speaks **3**.

Phones and tablets only (the mobile app): the TV app never asks Glint. Without a Glint signed with Glint's key,
nothing is sent or asked and HearthTube goes its own way.

## What HearthTube uses (`GlintChannel`)

- Authorities `com.thesiegs.glint.hearthtube`, `com.thesiegs.glint.nightly.hearthtube` and
  `com.thesiegs.glint.debug.hearthtube`, package and certificate checked first; the mobile manifest queries them.
- Every call carries `contract: 3`; answers with `contract` 2 or more are read, an older one is "too old".
- Reports (fire and forget): `report_started`, `report_state` (playing, paused, stopped, with time played).
- Questions: `minutes_left` (Glint owns the phone's one daily limit when it is there; also its kids mode),
  `parent_pin_status`, `verify_parent_pin`.
- Change notifications on `/minutes_left`.

## Not used yet

Contract 4 added the question `parent_blocks` (a parent's blocks for the phone, change URI `/parent_blocks`).
HearthTube doesn't ask it, so on a phone with Glint a parent's blocks from Hearth don't reach HearthTube yet. Glint
answers version 3 askers as before, so nothing is broken; it is a follow-up for HearthTube.
