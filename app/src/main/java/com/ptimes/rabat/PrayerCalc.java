package com.ptimes.rabat;

import java.time.LocalDate;

/**
 * Prayer times as the Ministry of Habous computes them, for any place in Morocco.
 *
 * Fitted to the ministry's published tables for all 190 of its cities (habous.gov.ma,
 * October to December 2026): Fajr at 19° and Isha at 17° below the horizon, Asr at one
 * shadow length, sunrise and sunset lowered for the city's altitude, and the ministry's
 * precautionary minutes after Dhuhr and Maghrib. Out of 104,880 published times, 98.8%
 * come out to the same minute and the rest one minute apart.
 *
 * Plain Java with no Android types, so it can be checked on a desktop JVM.
 */
public final class PrayerCalc {

    private PrayerCalc() {}

    /** Depression of the sun at Fajr and Isha, in degrees. */
    private static final double FAJR_ANGLE = 19, ISHA_ANGLE = 17;
    /** Refraction plus the sun's radius at sunrise and sunset, in degrees. */
    private static final double HORIZON = 0.833;
    /** Dip of the horizon per square root of a metre of altitude, in degrees. */
    private static final double DIP = 0.0321;
    /** Maghrib comes this much earlier per metre of altitude than the dip alone gives, in minutes. */
    private static final double MAGHRIB_PER_METRE = -0.00049;
    /**
     * Minutes added before truncating to the minute: Fajr, sunrise, Dhuhr, Asr, Maghrib, Isha.
     * Dhuhr's 5 and Maghrib's 2 or so are the ministry's precaution; the rest absorb rounding.
     */
    private static final double[] ADJUST = {0.011, -0.732, 5.505, 0.681, 2.716, 0.499};

    private static final double RAD = Math.PI / 180;

    /**
     * The six times (Fajr, sunrise, Dhuhr, Asr, Maghrib, Isha) on {@code date}, in whole
     * minutes after midnight UTC.
     */
    public static int[] minutesUtc(LocalDate date, double latitude, double longitude, int altitude) {
        double[] t = exact(date, latitude, longitude, altitude);
        int[] out = new int[6];
        for (int i = 0; i < 6; i++) out[i] = (int) Math.floor(t[i] + ADJUST[i]);
        return out;
    }

    /** Untruncated times in minutes after midnight UTC, before {@link #ADJUST}. */
    static double[] exact(LocalDate date, double lat, double lng, int altitude) {
        double jd = julianDay(date) - lng / (15 * 24);
        double horizon = HORIZON + DIP * Math.sqrt(altitude);
        // The ministry takes Asr's shadow length from the declination at noon.
        double noonDecl = sun(jd + noon(jd, 12) / 24)[0];
        double[] t = {5, 6, 12, 13, 18, 18};
        for (int i = 0; i < 3; i++) {
            t = new double[]{
                    hourAngleTime(jd, lat, FAJR_ANGLE, t[0], true),
                    hourAngleTime(jd, lat, horizon, t[1], true),
                    noon(jd, t[2]),
                    hourAngleTime(jd, lat, asrAngle(lat, noonDecl), t[3], false),
                    hourAngleTime(jd, lat, horizon, t[4], false),
                    hourAngleTime(jd, lat, ISHA_ANGLE, t[5], false)};
        }
        double[] minutes = new double[6];
        for (int i = 0; i < 6; i++) minutes[i] = (t[i] - lng / 15) * 60;
        minutes[4] += MAGHRIB_PER_METRE * altitude;
        return minutes;
    }

    /** Depression (negative: the sun is above the horizon) when shadows reach one length plus noon's. */
    private static double asrAngle(double lat, double decl) {
        return -Math.atan(1 / (1 + Math.tan(Math.abs(lat - decl) * RAD))) / RAD;
    }

    /** Local hour when the sun is {@code angle}° below the horizon, before or after noon. */
    private static double hourAngleTime(double jd, double lat, double angle, double guess, boolean beforeNoon) {
        double decl = sun(jd + guess / 24)[0];
        double cos = (-Math.sin(angle * RAD) - Math.sin(decl * RAD) * Math.sin(lat * RAD))
                / (Math.cos(decl * RAD) * Math.cos(lat * RAD));
        double h = Math.acos(Math.max(-1, Math.min(1, cos))) / RAD / 15;
        double noon = noon(jd, guess);
        return beforeNoon ? noon - h : noon + h;
    }

    private static double noon(double jd, double hour) {
        return 12 - sun(jd + hour / 24)[1];
    }

    /** Declination (degrees) and equation of time (hours), from the US Naval Observatory's approximation. */
    private static double[] sun(double jd) {
        double d = jd - 2451545.0;
        double g = (357.529 + 0.98560028 * d) % 360;
        double q = (280.459 + 0.98564736 * d) % 360;
        double l = (q + 1.915 * Math.sin(g * RAD) + 0.020 * Math.sin(2 * g * RAD)) % 360;
        double e = 23.439 - 0.00000036 * d;
        double ra = Math.atan2(Math.cos(e * RAD) * Math.sin(l * RAD), Math.cos(l * RAD)) / RAD / 15;
        double eqt = q / 15 - (((ra % 24) + 24) % 24);
        if (eqt > 12) eqt -= 24;
        if (eqt < -12) eqt += 24;
        return new double[]{Math.asin(Math.sin(e * RAD) * Math.sin(l * RAD)) / RAD, eqt};
    }

    private static double julianDay(LocalDate date) {
        int y = date.getYear(), m = date.getMonthValue(), d = date.getDayOfMonth();
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        int a = Math.floorDiv(y, 100);
        int b = 2 - a + Math.floorDiv(a, 4);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }
}
