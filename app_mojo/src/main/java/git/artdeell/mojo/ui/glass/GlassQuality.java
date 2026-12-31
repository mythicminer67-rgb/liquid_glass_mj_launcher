package git.artdeell.mojo.ui.glass;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;

/**
 * MJ Liquid Glass device tiers, following the reference liquid-glass 0.3.0 quality rules:
 * <ul>
 *     <li>{@link #FULL}: Android 13+ (API 33+, AGSL RuntimeShader lens refraction available).</li>
 *     <li>{@link #BLUR}: Android 6.0+ (API 23+) without AGSL: blurred backdrop sampling + sheen.</li>
 *     <li>{@link #LITE}: Android 5.x, low-RAM devices or Battery Saver: frosted gradients only,
 *     never samples the backdrop bitmap.</li>
 * </ul>
 * The value is refreshed when a glass activity is created or resumed so toggling Battery Saver
 * is picked up live.
 */
public enum GlassQuality {
    FULL,
    BLUR,
    LITE;

    private static volatile GlassQuality sCurrent = FULL;

    public static GlassQuality get() {
        return sCurrent;
    }

    public static GlassQuality refresh(Context context) {
        GlassQuality quality = compute(context.getApplicationContext());
        sCurrent = quality;
        return quality;
    }

    private static GlassQuality compute(Context appContext) {
        if (appContext == null) return FULL;
        try {
            ActivityManager am = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH && am != null && am.isLowRamDevice()) {
                return LITE;
            }
            PowerManager pm = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) {
                return LITE;
            }
        } catch (Throwable ignored) {
            // Fall through to the API-based tier.
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return FULL;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) return BLUR;
        return LITE;
    }
}
