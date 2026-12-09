package com.ptimes.rabat;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import java.util.function.Consumer;

/**
 * "Automatic" city: the nearest of the {@link Cities} to the phone's approximate location.
 *
 * Only runs while the app is open (no background location), with the coarse location
 * permission the user grants when turning it on. The location stays on the phone: only
 * the city it leads to is saved.
 */
final class AutoCity {

    /** A last known fix younger than this is good enough; otherwise ask for a fresh one. */
    private static final long FRESH_MS = 15 * 60 * 1000L;
    private static final long TIMEOUT_MS = 30 * 1000L;

    private AutoCity() {}

    static boolean hasPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Whether automatic mode is on and can run. */
    static boolean active(Context context) {
        return AppSettings.autoCity(context) && hasPermission(context);
    }

    /** The city nearest to a position, and how far it is. */
    static final class Match {
        final Cities.City city;
        final double km;

        Match(Cities.City city, double km) {
            this.city = city;
            this.km = km;
        }
    }

    static Match nearest(double lat, double lng) {
        Cities.City best = Cities.ALL[0];
        double bestKm = Double.MAX_VALUE;
        for (Cities.City city : Cities.ALL) {
            double km = distanceKm(lat, lng, city.latitude, city.longitude);
            if (km < bestKm) {
                best = city;
                bestKm = km;
            }
        }
        return new Match(best, bestKm);
    }

    /** Great-circle distance. */
    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /**
     * Finds the phone's location and switches to the nearest city if it changed: widgets,
     * alerts and reminders follow. Calls {@code done} on the main thread with the match, or
     * null when no location could be had (location off, no fix in time).
     */
    @SuppressWarnings("MissingPermission") // checked by hasPermission
    static void update(Context context, Consumer<Match> done) {
        Context app = context.getApplicationContext();
        if (!hasPermission(app)) {
            done.accept(null);
            return;
        }
        LocationManager manager = app.getSystemService(LocationManager.class);
        Location last = null;
        for (String provider : manager.getProviders(true)) {
            Location l;
            try {
                l = manager.getLastKnownLocation(provider);
            } catch (SecurityException | IllegalArgumentException e) {
                continue;
            }
            if (l != null && (last == null || l.getTime() > last.getTime())) last = l;
        }
        Location fallback = last;
        Consumer<Location> apply = location -> {
            Location use = location != null ? location : fallback;
            done.accept(use == null ? null : choose(app, use));
        };
        if (last != null && System.currentTimeMillis() - last.getTime() < FRESH_MS) {
            apply.accept(last);
            return;
        }
        String provider = Build.VERSION.SDK_INT >= 31 && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
                ? LocationManager.FUSED_PROVIDER
                : manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : null;
        if (provider == null) {
            apply.accept(null);
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        boolean[] finished = {false};
        Consumer<Location> once = location -> {
            if (finished[0]) return;
            finished[0] = true;
            apply.accept(location);
        };
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                CancellationSignal cancel = new CancellationSignal();
                manager.getCurrentLocation(provider, cancel, app.getMainExecutor(), once);
                main.postDelayed(() -> {
                    cancel.cancel();
                    once.accept(null);
                }, TIMEOUT_MS);
            } else {
                // Not a lambda: before Android 10 the other callbacks have no default body.
                LocationListener listener = new LocationListener() {
                    @Override
                    public void onLocationChanged(Location location) {
                        once.accept(location);
                    }

                    @Override
                    public void onStatusChanged(String provider, int status, Bundle extras) {}

                    @Override
                    public void onProviderEnabled(String provider) {}

                    @Override
                    public void onProviderDisabled(String provider) {}
                };
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper());
                main.postDelayed(() -> {
                    manager.removeUpdates(listener);
                    once.accept(null);
                }, TIMEOUT_MS);
            }
        } catch (SecurityException | IllegalArgumentException e) {
            once.accept(null);
        }
    }

    private static Match choose(Context context, Location location) {
        Match match = nearest(location.getLatitude(), location.getLongitude());
        AppSettings.setAutoDistanceKm(context, (float) match.km);
        if (AppSettings.autoCity(context) && match.city.code != AppSettings.cityCode(context)) {
            AppSettings.setCity(context, match.city.code);
            PrayerWidget.updateAll(context);
            PrayerAlerts.schedule(context);
            Reminders.schedule(context);
        }
        return match;
    }
}
