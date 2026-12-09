# Morocco Prayer Times

Android app with the prayer times for any of the 190 cities in the Ministry of Habous timetable (Rabat until you pick another), always shown in Moroccan time. English and Arabic.

- Pick your city from the list (search in Latin or Arabic letters); the app, widgets, alerts and Android Auto all follow it. Or turn on *Automatic* to use the nearest city to the phone, checked each time the app opens
- Next prayer with a live countdown, and a count-up for 30 minutes after each adhan
- Home screen and lock screen widgets: "Now & next" and a large one with the whole day
- Prayer alerts (10 minutes before and at each prayer), also as banners in Android Auto
- Reminders: Duha (1 hour before Dhuhr), Friday's hour of response (1 hour before Maghrib) and Qiyam al-layl (1 hour before Fajr)
- Hijri dates following the Moroccan announcements, refreshed from [HijriCalendarMaghrib](https://github.com/viryaka-lang/HijriCalendarMaghrib) when a new month is announced
- Android Auto screen

Plain Java, no third-party libraries besides androidx.car.app. minSdk 26, targetSdk 36.

## Build

```
./gradlew assembleDebug
```

Release builds are signed with a key read from `keystore.properties` (not in the repo). Without that file, Gradle builds unsigned releases.

`tools/Update-HijriCalendar.ps1` refreshes the bundled Hijri table (`app/src/main/assets/morocco_hijri_months.csv`) from HijriCalendarMaghrib.

## How the times are computed

`PrayerCalc` reproduces the method behind the Ministry of Habous and Islamic Affairs timetable on habous.gov.ma: Fajr at 19° and Isha at 17° below the horizon, Asr at one shadow length, sunrise and sunset lowered for each city's altitude, and the ministry's precautionary minutes after Dhuhr and Maghrib. `Cities` lists the ministry's 190 cities with its city codes and the coordinates and altitudes its times fit.

Checked against the ministry's published tables for all 190 cities from October to December 2026: 98.8% of the 104,880 times are identical and the rest are one minute apart, never more. Times work for any date from 2026 on; Morocco's UTC offsets are listed in `PrayerData`.
