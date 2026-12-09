# Provider: Ottai

## Status and source

**Implemented from capture, awaiting on-device validation by a tester.** Nobody on the project
owns an Ottai sensor. Support was built from an opt-in capture (Settings → Help add a new sensor)
shared by a tester, then is validated by that same tester before release. The provider is
phone-only: the watch receives the same reading payload whichever source is selected.

Supported package: **`com.ottai.seas`** (Ottai, international build on Google Play). The Chinese
build is a separate app and is not supported.

Captured on **Ottai 1.53.2 (versionCode 264623)**, Android 16, en-US locale, **mg/dL**.
Not yet seen: mmol/L, other app languages, a 24-hour clock, warm-up, sensor errors, `LO`/`HI`.

Unit-test values and times are invented. Fixtures preserve only the captured resource ids and
formatting, never real glucose values.

## What the vendor exposes

Checked on the installed 1.53.2 APK (a Flutter app):

| Route | Finding |
| --- | --- |
| Receivers / providers / services | Nothing custom for glucose. Only WorkManager, FCM, BLE scan, its own home-screen widgets. |
| Health Connect | No `android.permission.health.*` permissions. |
| Broadcasts it sends | Strings `info.nightscout.androidaps.action.OTTAI_APP`, `com.eveningoutpost.dexdrip.action.OTTAI_APP`, `com.eveningoutpost.dexdrip.NS_EMULATOR` (AAPS / xDrip sharing, opt-in in the Ottai app). Package names appear beside them, so they are probably addressed to those apps. The tester's capture received none. |
| Notification | Ongoing foreground notification with the current value. **Used.** |

## Notification contract currently accepted

Foreground notification: channel `Noti_Channel_Foreground`, `FLAG_ONGOING_EVENT` and
`FLAG_FOREGROUND_SERVICE`, `DecoratedCustomViewStyle`, title `Ottai`.

- Custom layout `cgm_foreground_small_value` (heads-up: `cgm_foreground_small_value_headsup`):
  - `glucose`: the number, e.g. `110`
  - `glucoseUnit`: `mg/dL`
  - `time`: `Update time: 10:15 am`
  - `trend_up_large`, `trend_up`, `trend_up_little`, `trend_normal`, `trend_down_little`,
    `trend_down`, `trend_down_large`: ImageViews, exactly one visible. Not read; the app
    derives its own trend, as for the other sources.
- `EXTRA_TEXT`: `110 mg/dL → · Update time: 10:15 am`.

Rules:

- Only ongoing notifications are parsed. Alerts such as **Signal Loss** come as separate,
  non-ongoing notifications on `fcm_fallback_notification_channel` and are skipped silently, so
  they never overwrite the parse-failure diagnostic.
- Value and unit come from the layout fields and from the start of `EXTRA_TEXT`; every present
  representation must agree. Unit is read, never inferred. A non-numeric `glucose` field
  (`--`, `LO`, `HI`) is a no-current-reading failure.
- If the layout cannot be read, the plain text alone is accepted and flagged as fallback.

### Timestamp: a deliberate exception

The project rule is to stamp readings with `StatusBarNotification.postTime`. Ottai breaks that:
**after a signal loss it reposts its last value, with its old update time, as a new
notification** (captured: a value updated at 12:30 reposted about an hour later, without trend
arrow, seconds before the next real reading). Stamped with the posting time, that old value
would be shown as current on the watch.

So the parser reads the clock time from `Update time: …` and uses
`min(postTime, displayed time)`. The displayed time can only make a reading **older**, never
fresher, so a misread clock fails towards "stale". The time is resolved to the most recent
moment at or before posting (a time ahead by more than two minutes is taken as the previous day).
12-hour (`am`/`pm`, `a.m.`) and 24-hour formats are recognised. Without a readable time, the
posting time is used and the reading is flagged as fallback.

A side effect: readings carry exact five-minute timestamps instead of posting jitter, which keeps
the trend regression's ten-minute window stable.

Known limit: a 12-hour clock with a localised marker the parser does not know (e.g. `下午1:20`)
is read as morning, so the reading looks about twelve hours old: shown as stale, never as fresh.

## Setup

1. Install Ottai from Google Play and run the sensor as usual. Keep its notification enabled.
2. Enable the single **CGM Glance** entry in Android's notification access.
3. Set CGM Glance's battery usage to **Unrestricted**. On the tester's Red Magic (nubia) phone the
   capture stopped while the app was closed until restrictions were reset.
4. In CGM Glance Settings, select **Ottai** as the source and save.

## Breakage log

| Date | Ottai version | What changed | Fix |
| --- | --- | --- | --- |
| | | | |
