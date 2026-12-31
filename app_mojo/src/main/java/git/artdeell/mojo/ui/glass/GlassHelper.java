package git.artdeell.mojo.ui.glass;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;

import git.artdeell.mojo.R;

/**
 * MJ Liquid Glass: applies consistent glass behaviour across launcher screens without
 * touching the Minecraft runtime logic. It upgrades leftover flat backgrounds, adds smooth
 * press animations and keeps typography crisp.
 */
public final class GlassHelper {
    public static final String TAG_GLASS_SKIP = "mj_glass_skip";
    private static final String TAG_PRESS_ANIM = "mj_glass_press_anim";

    private GlassHelper() {}

    private static final DecelerateInterpolator PRESS_INTERPOLATOR = new DecelerateInterpolator(2f);

    public static void apply(@NonNull Activity activity) {
        // Refresh the device quality tier (follows Battery Saver / low-RAM) and ask for the
        // highest display refresh rate available at the current resolution so animations and
        // scrolling run at 90/120 Hz instead of being capped to 60 Hz.
        GlassQuality.refresh(activity);
        enableHighRefreshRate(activity);
        View root = activity.findViewById(android.R.id.content);
        if (root == null) return;
        applyTo(root, activity);
    }

    /**
     * Requests the highest supported display mode for this activity's window.
     * Best-effort: silently ignored on devices/ROMs that do not honour the hint.
     */
    @SuppressWarnings("deprecation")
    public static void enableHighRefreshRate(@NonNull Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        Window window = activity.getWindow();
        if (window == null) return;
        try {
            PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) return;

            Display display = window.getWindowManager().getDefaultDisplay();
            Display.Mode current = display.getMode();
            Display.Mode best = current;
            float bestRate = current.getRefreshRate();
            int w = current.getPhysicalWidth();
            int h = current.getPhysicalHeight();
            for (Display.Mode mode : display.getSupportedModes()) {
                if (mode.getPhysicalWidth() == w && mode.getPhysicalHeight() == h
                        && mode.getRefreshRate() > bestRate + 0.01f) {
                    best = mode;
                    bestRate = mode.getRefreshRate();
                }
            }
            WindowManager.LayoutParams lp = window.getAttributes();
            boolean changed = false;
            if (lp.preferredDisplayModeId != best.getModeId()) {
                lp.preferredDisplayModeId = best.getModeId();
                changed = true;
            }
            if (Math.abs(lp.preferredRefreshRate - bestRate) > 0.01f) {
                lp.preferredRefreshRate = bestRate;
                changed = true;
            }
            if (changed) window.setAttributes(lp);
        } catch (Throwable ignored) {
            // Keep the system default refresh rate if the device rejects the request.
        }
    }

    public static void applyTo(@NonNull View root) {
        applyTo(root, root.getContext());
    }

    public static void applyTo(@NonNull View root, @NonNull Context context) {
        if (root instanceof ViewGroup) {
            applyRecursive((ViewGroup) root, context);
        } else {
            styleView(root, context);
        }
    }

    private static void applyRecursive(ViewGroup parent, Context context) {
        int count = parent.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = parent.getChildAt(i);
            if (TAG_GLASS_SKIP.equals(child.getTag())) continue;
            styleView(child, context);
            if (child instanceof ViewGroup) {
                applyRecursive((ViewGroup) child, context);
            }
        }
    }

    private static void styleView(View view, Context context) {
        if (view.getTag(R.id.tag_glass_press_anim) == null) {
            if (view instanceof Button || view instanceof ImageButton) {
                attachPressAnimation(view);
                view.setTag(R.id.tag_glass_press_anim, Boolean.TRUE);
            }
        }

        // Upgrade leftover solid dark backgrounds to translucent glass tints.
        Drawable bg = view.getBackground();
        if (bg instanceof ColorDrawable) {
            int color = ((ColorDrawable) bg).getColor();
            if (isLegacySurfaceColor(color)) {
                if (view instanceof TextView && !(view instanceof Button)) {
                    // Keep editors/containers readable, just soften the flat fill.
                    view.setBackground(new GlassTintDrawable(context, 14f,
                            0xAA13213A, 0x960D1729, 0x2AFFFFFF, false));
                } else {
                    view.setBackground(GlassTintDrawable.createPanel(context));
                }
            }
        }
    }

    private static boolean isLegacySurfaceColor(int color) {
        switch (color) {
            case 0xFF181818:
            case 0xFF232323:
            case 0xFF242424:
            case 0xFF272727:
            case 0xFF131313:
            case 0xFF2A2A2A:
            case 0xFF464646:
                return true;
            default:
                return false;
        }
    }

    /** Smooth scale + sheen feedback on press; does not interfere with click handling. */
    public static void attachPressAnimation(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.animate().cancel();
                        v.animate().scaleX(0.97f).scaleY(0.97f).alpha(0.94f)
                                .setDuration(90)
                                .setInterpolator(PRESS_INTERPOLATOR)
                                .withLayer()
                                .start();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().cancel();
                        v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                                .setDuration(180)
                                .setInterpolator(PRESS_INTERPOLATOR)
                                .withLayer()
                                .start();
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
        view.setClickable(true);
    }

    /** Applies the same treatment to dialog content when a floating glass dialog is shown. */
    public static void applyToDialog(@NonNull Dialog dialog) {
        View decor = dialog.getWindow() != null ? dialog.getWindow().getDecorView() : null;
        if (decor != null) applyTo(decor, dialog.getContext());
    }

    /**
     * Gives an existing view a real frosted Liquid Glass background whose blur stays aligned
     * with the ambient backdrop as the view moves (sliding dialogs, scroll containers, ...).
     */
    public static GlassDrawable applyGlassBackground(@NonNull final View view,
                                                     @NonNull GlassDrawable.Variant variant,
                                                     float radiusDp) {
        final GlassDrawable glass = new GlassDrawable(view.getContext(), variant, radiusDp);
        view.setBackground(glass);
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                syncGlassPosition(v, glass);
            }
        });
        view.post(new Runnable() {
            @Override
            public void run() {
                syncGlassPosition(view, glass);
            }
        });
        return glass;
    }

    private static void syncGlassPosition(View view, GlassDrawable glass) {
        View root = view.getRootView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;
        int[] viewLoc = new int[2];
        int[] rootLoc = new int[2];
        view.getLocationInWindow(viewLoc);
        root.getLocationInWindow(rootLoc);
        glass.setScreenPosition(viewLoc[0] - rootLoc[0], viewLoc[1] - rootLoc[1],
                root.getWidth(), root.getHeight());
    }
}
