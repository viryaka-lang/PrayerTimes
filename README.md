# Rabat Prayer Times

Android app with the prayer times for Rabat, Morocco, from a bundled 2026–2027 table, always shown in Moroccan time. English and Arabic.

- Next prayer with a live countdown, and a count-up for 30 minutes after each adhan
- Home screen and lock screen widgets: "Now & next" and a large one with the whole day
- Prayer alerts (10 minutes before and at each prayer)
- Reminders: Duha (1 hour before Dhuhr), Friday's hour of response (1 hour before Maghrib) and Qiyam al-layl (1 hour before Fajr)
- Hijri dates following the Moroccan announcements, refreshed from [HijriCalendarMaghrib](https://github.com/viryaka-lang/HijriCalendarMaghrib) when a new month is announced
- Android Auto: one media app with two tabs, the radio and today's prayer times (next prayer marked, with its countdown)
- Radio Mohammed VI du Saint Coran (SNRT), live: a button on the main screen, and in Android Auto. It plays through SNRT's own web player at [snrtlive.ma](https://snrtlive.ma/fr/idaat-mohammed-assadiss), loaded off screen; only SNRT's site and its streaming provider are loaded (no analytics or ads), and nothing is downloaded while the radio is stopped

Plain Java, no third-party libraries besides androidx.media3 (media session for the radio). minSdk 26, targetSdk 36.

## Build

```
./gradlew assembleDebug
```

Release builds are signed with a key read from `keystore.properties` (not in the repo). Without that file, Gradle builds unsigned releases.

`tools/Update-HijriCalendar.ps1` refreshes the bundled Hijri table (`app/src/main/assets/morocco_hijri_months.csv`) from HijriCalendarMaghrib.
