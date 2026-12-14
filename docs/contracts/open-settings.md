# Opening HearthTube's settings from another app

**Owner: HearthTube.** Used today by Hearth TV (its kids profiles settings).

- Action `com.thesiegs.hearthtube.action.OPEN_SETTINGS`, exported by the TV app (`smarttubetv/src/main/AndroidManifest.xml`,
  handled by `SettingsDeepLink`).
- Optional String extra `section`: `general`, `player`, `accounts`, `blocked_words` or `about`. Without one, or with an
  unknown one, the main settings menu opens.
- In a kids profile the parent PIN is asked first. No permission is needed to start it, since nothing opens past the
  PIN.

```sh
adb shell am start -a com.thesiegs.hearthtube.action.OPEN_SETTINGS --es section blocked_words
```

Change rules: a new `section` value may be added; removing or renaming the action or a value needs a task and a note
to Hearth TV, which starts it.
