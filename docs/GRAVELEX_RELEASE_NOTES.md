GravelEx 0.9.0 brings in the useful changes from Gravel and the Pebble app up to late December 2026.

**Before you update:** make a backup. This version upgrades the app database, and going back to an older version deletes it, health history included.

- Gives each watchapp its own random watch and account IDs and its own web session, so they no longer link a developer's apps together. An app may ask to be set up again; "Permanent watch ID" on the app's page gives it the previous ID back.
- Tightens which companion apps a watchapp can start or share data with, and which links GravelEx opens.
- Stops notifications from apps paused by Digital Wellbeing reaching the watch. Turn off "Ignore Paused Apps" to get them again.
- Improves notification titles and icons, replaces a notification when its image arrives, and keeps calls reaching the watch when phone call sounds are muted.
- Fixes health settings syncing in a loop and repeated resends of watch data, and skips corrupt or future-dated health records.
- Lets you hide watchapps from the watch's launcher.
- Sends the blood oxygen setting in the form Pebble Time 2 needs on firmware 4.42 and newer, with a choice of sampling interval.
- Gives plugins more web sign-in options, and says that signing in gives the app access to your session.
- Clears a removed app's settings page data.
