package com.rajul.equalizer;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;

/**
 * Holds the system-wide (audio session 0 / global output mix) audio effects
 * and the current EQ state coming from the WebView UI.
 *
 * Honest limitation: session-0 effects are device-dependent. On many phones
 * they colour most media apps, but some apps (DRM-protected playback, some
 * games / VoIP, apps with their own effects) bypass them, and some OEMs
 * ignore session 0 entirely. Every effect creation is wrapped so a device
 * without support degrades gracefully instead of crashing.
 */
public final class EqController {

    private static final String PREFS = "eq_system";
    private static final int[] WEB_FREQS = {31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};

    private static final EqController INSTANCE = new EqController();

    public static EqController get() {
        return INSTANCE;
    }

    private EqController() {
    }

    // ---- state from the web UI ----
    private boolean enabled = false;
    private boolean powerOn = true;
    private final float[] gainsDb = new float[10];
    private float preampDb = 0f;
    private boolean bassOn = false;
    private float bassPct = 65f;
    private float clarityDb = 0f;
    private float reverbPct = 0f;

    // ---- native effects (session 0) ----
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private Virtualizer virtualizer;
    private LoudnessEnhancer loudness;
    private boolean eqOk, bassOk, virtOk, loudOk;
    private int deviceBands = 0;
    private String lastError = "";

    public synchronized boolean isEnabled() {
        return enabled;
    }

    public synchronized void load(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        enabled = p.getBoolean("enabled", false);
        powerOn = p.getBoolean("power", true);
        preampDb = p.getFloat("preamp", 0f);
        bassOn = p.getBoolean("bass", false);
        bassPct = p.getFloat("bassPct", 65f);
        clarityDb = p.getFloat("clarity", 0f);
        reverbPct = p.getFloat("reverb", 0f);
        String csv = p.getString("gains", "");
        if (csv != null && csv.length() > 0) {
            String[] parts = csv.split(",");
            for (int i = 0; i < gainsDb.length && i < parts.length; i++) {
                try {
                    gainsDb[i] = Float.parseFloat(parts[i]);
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private synchronized void save(Context ctx) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < gainsDb.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(gainsDb[i]);
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("enabled", enabled)
                .putBoolean("power", powerOn)
                .putFloat("preamp", preampDb)
                .putBoolean("bass", bassOn)
                .putFloat("bassPct", bassPct)
                .putFloat("clarity", clarityDb)
                .putFloat("reverb", reverbPct)
                .putString("gains", sb.toString())
                .apply();
    }

    public synchronized void setEnabled(Context ctx, boolean on) {
        enabled = on;
        save(ctx);
        if (on) {
            ensureEffects();
            applyLocked();
        } else {
            releaseEffects();
        }
    }

    public synchronized void updateState(Context ctx, float[] gains, float preamp,
                                         boolean bass, float bassPct, float clarity, float reverb,
                                         boolean power) {
        if (gains != null) {
            for (int i = 0; i < gainsDb.length && i < gains.length; i++) {
                gainsDb[i] = clamp(gains[i], -12f, 12f);
            }
        }
        preampDb = clamp(preamp, -12f, 12f);
        bassOn = bass;
        this.bassPct = clamp(bassPct, 0f, 100f);
        clarityDb = clamp(clarity, -8f, 8f);
        reverbPct = clamp(reverb, 0f, 60f);
        powerOn = power;
        save(ctx);
        if (enabled) {
            ensureEffects();
            applyLocked();
        }
    }

    /** Create session-0 effects if needed. Safe to call repeatedly. */
    public synchronized void ensureEffects() {
        if (equalizer == null) {
            try {
                equalizer = new Equalizer(0, 0);
                deviceBands = equalizer.getNumberOfBands();
                eqOk = deviceBands > 0;
            } catch (Throwable t) {
                equalizer = null;
                eqOk = false;
                lastError = "Equalizer sistem tidak tersedia di HP ini";
            }
        }
        if (bassBoost == null) {
            try {
                bassBoost = new BassBoost(0, 0);
                bassOk = bassBoost.getStrengthSupported();
            } catch (Throwable t) {
                bassBoost = null;
                bassOk = false;
            }
        }
        if (virtualizer == null) {
            try {
                virtualizer = new Virtualizer(0, 0);
                virtOk = virtualizer.getStrengthSupported();
            } catch (Throwable t) {
                virtualizer = null;
                virtOk = false;
            }
        }
        if (loudness == null) {
            try {
                loudness = new LoudnessEnhancer(0);
                loudOk = true;
            } catch (Throwable t) {
                loudness = null;
                loudOk = false;
            }
        }
    }

    public synchronized void releaseEffects() {
        try { if (equalizer != null) { equalizer.setEnabled(false); equalizer.release(); } } catch (Throwable ignored) {}
        try { if (bassBoost != null) { bassBoost.setEnabled(false); bassBoost.release(); } } catch (Throwable ignored) {}
        try { if (virtualizer != null) { virtualizer.setEnabled(false); virtualizer.release(); } } catch (Throwable ignored) {}
        try { if (loudness != null) { loudness.setEnabled(false); loudness.release(); } } catch (Throwable ignored) {}
        equalizer = null;
        bassBoost = null;
        virtualizer = null;
        loudness = null;
        eqOk = bassOk = virtOk = loudOk = false;
        deviceBands = 0;
    }

    /** Push current state into the native effects. Caller holds the lock. */
    private void applyLocked() {
        boolean active = enabled && powerOn;

        if (equalizer != null && eqOk) {
            try {
                short[] range = equalizer.getBandLevelRange(); // millibels
                for (short band = 0; band < deviceBands; band++) {
                    int centerMilliHz = equalizer.getCenterFreq(band);
                    float freq = Math.max(20f, centerMilliHz / 1000f);
                    float db = interpolateDb(freq);
                    // Clarity slider = extra high-shelf-ish lift above ~6 kHz.
                    if (freq >= 6000f) {
                        db += clarityDb * Math.min(1f, (freq - 6000f) / 6000f + 0.4f);
                    }
                    if (!active) db = 0f;
                    short mb = (short) Math.round(clamp(db * 100f, range[0], range[1]));
                    equalizer.setBandLevel(band, mb);
                }
                equalizer.setEnabled(active);
            } catch (Throwable t) {
                eqOk = false;
                lastError = "Equalizer sistem ditolak HP ini";
            }
        }

        if (bassBoost != null) {
            try {
                // v3.3 Bass Dalam knob % maps to BassBoost strength (0-1000).
                short strength = (active && bassOn) ? (short) Math.round(bassPct * 10f) : (short) 0;
                if (bassOk) bassBoost.setStrength(strength);
                bassBoost.setEnabled(active && bassOn);
            } catch (Throwable t) {
                bassOk = false;
            }
        }

        if (virtualizer != null) {
            try {
                // No true global reverb exists; map the reverb slider to
                // virtualizer strength as the closest spatial effect.
                short strength = active ? (short) Math.round(reverbPct / 60f * 500f) : (short) 0;
                if (virtOk) virtualizer.setStrength(strength);
                virtualizer.setEnabled(active && strength > 0);
            } catch (Throwable t) {
                virtOk = false;
            }
        }

        if (loudness != null) {
            try {
                int mb = active ? Math.round(clamp(preampDb, -12f, 12f) * 100f) : 0;
                loudness.setTargetGain(mb);
                loudness.setEnabled(active && mb != 0);
            } catch (Throwable t) {
                loudOk = false;
            }
        }
    }

    /** Log-frequency interpolation of the 10 web gains at an arbitrary freq. */
    private float interpolateDb(float freq) {
        if (freq <= WEB_FREQS[0]) return gainsDb[0];
        if (freq >= WEB_FREQS[WEB_FREQS.length - 1]) return gainsDb[gainsDb.length - 1];
        for (int i = 1; i < WEB_FREQS.length; i++) {
            if (freq <= WEB_FREQS[i]) {
                double lo = Math.log(WEB_FREQS[i - 1]);
                double hi = Math.log(WEB_FREQS[i]);
                double t = (Math.log(freq) - lo) / (hi - lo);
                return (float) (gainsDb[i - 1] + t * (gainsDb[i] - gainsDb[i - 1]));
            }
        }
        return 0f;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    public synchronized String statusJson(boolean serviceRunning) {
        String msg;
        if (!enabled) {
            msg = "Mode sistem mati";
        } else if (eqOk) {
            msg = "Mode sistem aktif (" + deviceBands + " band HP) — jalan di latar belakang";
        } else if (lastError.length() > 0) {
            msg = lastError + ", efek lain tetap dicoba";
        } else {
            msg = "Mode sistem aktif, menunggu efek audio HP";
        }
        return "{"
                + "\"enabled\":" + enabled
                + ",\"running\":" + serviceRunning
                + ",\"equalizer\":" + eqOk
                + ",\"bassBoost\":" + bassOk
                + ",\"virtualizer\":" + virtOk
                + ",\"loudness\":" + loudOk
                + ",\"bands\":" + deviceBands
                + ",\"message\":\"" + msg.replace("\"", "'") + "\""
                + "}";
    }

    public synchronized String statusText() {
        if (!enabled) return "Mode sistem mati";
        if (eqOk) return "EQ sistem aktif • " + deviceBands + " band • latar belakang";
        return "EQ sistem aktif • latar belakang";
    }
}
