package git.artdeell.mojo.ui.glass;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;

import git.artdeell.mojo.R;

/**
 * MJ Liquid Glass: applies the real frosted glass treatment across launcher screens without
 * touching the Minecraft runtime logic.
 *
 * <p>Any view carrying an {@code mjglass:variant:radius} tag, any view whose XML background is
 * one of the legacy glass drawables, and standard buttons automatically receive a
 * {@link GlassDrawable} that samples the genuine blurred backdrop at the view's current
 * on-screen position (tracked every frame so scrolling and sliding panels stay aligned).
 * Buttons get a springy press animation, switches swell on release, and standard buttons and
 * icon buttons are upgraded to luminous glass.</p>
 */
public final class GlassHelper {
    public static final String TAG_GLASS_SKIP = "mj_glass_skip";
    private static final String GLASS_TAG_PREFIX = "mjglass:";

    private static final DecelerateInterpolator PRESS_INTERPOLATOR = new DecelerateInterpolator(2.6f);
    private static final OvershootInterpolator SPRING_INTERPOLATOR = new OvershootInterpolator(2.1f);

    private GlassHelper() {}

    private static final class GlassSpec {
        final GlassDrawable.Variant variant;
        final float radiusDp;

        GlassSpec(GlassDrawable.Variant variant, float radiusDp) {
            this.variant = variant;
            this.radiusDp = radiusDp;
        }
    }

    public static void apply(@NonNull Activity activity) {
        // Refresh the device quality tier (follows Battery Saver / low-RAM) and ask for the
        // highest display refresh rate available at the current resolution so animations and
        // scrolling run at 90/120 Hz instead of being capped to 60 Hz.
        GlassQuality.refresh(activity);
        enableHighRefreshRate(activity);
        View root = activity.findViewById(android.R.id.content);
        if (root == null) return;
        Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> xmlGlass = buildXmlGlassMap(activity);
        applyToInternal(root, activity, xmlGlass, true);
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
        Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> xmlGlass = buildXmlGlassMap(context);
        applyToInternal(root, context, xmlGlass, true);
    }

    /** Applies spring press animations only (used for dialog windows). */
    public static void applyToDialog(@NonNull Dialog dialog) {
        View decor = dialog.getWindow() != null ? dialog.getWindow().getDecorView() : null;
        if (decor != null) applyToInternal(decor, dialog.getContext(), null, false);
    }

    private static void applyToInternal(@NonNull View root, @NonNull Context context,
                                        @Nullable Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> xmlGlass,
                                        boolean allowRuntimeGlass) {
        if (root instanceof ViewGroup) {
            applyRecursive((ViewGroup) root, context, xmlGlass, allowRuntimeGlass);
        } else {
            styleView(root, context, xmlGlass, allowRuntimeGlass);
        }
    }

    private static void applyRecursive(ViewGroup parent, Context context,
                                       @Nullable Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> xmlGlass,
                                       boolean allowRuntimeGlass) {
        int count = parent.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = parent.getChildAt(i);
            if (TAG_GLASS_SKIP.equals(child.getTag())) continue;
            styleView(child, context, xmlGlass, allowRuntimeGlass);
            if (child instanceof ViewGroup) {
                applyRecursive((ViewGroup) child, context, xmlGlass, allowRuntimeGlass);
            }
        }
    }

    private static void styleView(View view, Context context,
                                  @Nullable Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> xmlGlass,
                                  boolean allowRuntimeGlass) {
        boolean bound = view.getTag(R.id.tag_glass_bound) != null;

        if (!bound && allowRuntimeGlass) {
            GlassSpec spec = parseTag(view.getTag());
            if (spec == null && xmlGlass != null) {
                Drawable bg = view.getBackground();
                if (bg != null) {
                    android.graphics.drawable.Drawable.ConstantState cs = bg.getConstantState();
                    if (cs != null) spec = xmlGlass.get(cs);
                }
            }
            if (spec == null && isStandardButton(view)) {
                spec = new GlassSpec(GlassDrawable.Variant.BUTTON, GlassDrawable.defaultCornerDp(GlassDrawable.Variant.BUTTON));
            }
            if (spec != null) {
                GlassDrawable glass = new GlassDrawable(context, spec.variant, spec.radiusDp);
                bindGlass(view, glass);
                bound = true;
            }
        }

        if (!bound && allowRuntimeGlass) {
            // Upgrade leftover solid dark backgrounds to translucent neutral glass tints.
            Drawable bg = view.getBackground();
            if (bg instanceof ColorDrawable) {
                int color = ((ColorDrawable) bg).getColor();
                if (isLegacySurfaceColor(color)) {
                    int pl = view.getPaddingLeft(), pt = view.getPaddingTop();
                    int pr = view.getPaddingRight(), pb = view.getPaddingBottom();
                    view.setBackground(GlassTintDrawable.createRow(context));
                    view.setPadding(pl, pt, pr, pb);
                }
            }
        }

        if ((view instanceof Button || view instanceof ImageButton || view instanceof CompoundButton
                || view instanceof SeekBar) && view.getTag(R.id.tag_glass_press_anim) == null) {
            attachPressAnimation(view);
        }
    }

    private static boolean isStandardButton(View view) {
        if (!(view instanceof Button)) return false;
        if (view instanceof CompoundButton) return false;
        String className = view.getClass().getName();
        // MineButton / LauncherMenuButton and third party custom buttons style themselves.
        if (className.startsWith("com.kdt.mcgui.MineButton")
                || className.startsWith("com.kdt.mcgui.LauncherMenuButton")) return false;
        if (!(className.equals("androidx.appcompat.widget.AppCompatButton")
                || className.equals("android.widget.Button"))) return false;
        Drawable bg = view.getBackground();
        if (bg == null || bg instanceof ColorDrawable || bg instanceof RippleDrawable) return false;
        return true;
    }

    private static Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> buildXmlGlassMap(Context context) {
        Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> map = new HashMap<>();
        Resources res = context.getResources();
        Resources.Theme theme = context.getTheme();
        Drawable.ConstantState bg = null;
        addSpec(map, res, theme, R.drawable.glass_panel, GlassDrawable.Variant.PANEL, 24f);
        addSpec(map, res, theme, R.drawable.glass_card, GlassDrawable.Variant.CARD, 22f);
        addSpec(map, res, theme, R.drawable.background_card, GlassDrawable.Variant.CARD, 24f);
        addSpec(map, res, theme, R.drawable.background_overlay, GlassDrawable.Variant.CARD, 22f);
        addSpec(map, res, theme, R.drawable.background_control_editor, GlassDrawable.Variant.PANEL, 24f);
        addSpec(map, res, theme, R.drawable.menu_background, GlassDrawable.Variant.PANEL, 24f);
        addSpec(map, res, theme, R.drawable.glass_button, GlassDrawable.Variant.BUTTON, 26f);
        addSpec(map, res, theme, R.drawable.glass_menu_item, GlassDrawable.Variant.MENU_ITEM, 22f);
        addSpec(map, res, theme, R.drawable.glass_preference, GlassDrawable.Variant.ROW, 18f);
        addSpec(map, res, theme, R.drawable.glass_icon_button, GlassDrawable.Variant.ICON, 24f);
        addSpec(map, res, theme, R.drawable.glass_spinner, GlassDrawable.Variant.ROW, 20f);
        addSpec(map, res, theme, R.drawable.background_line, GlassDrawable.Variant.ROW, 18f);
        addSpec(map, res, theme, R.drawable.mine_button_background, GlassDrawable.Variant.PRIMARY, 30f);
        addSpec(map, res, theme, R.drawable.background_icon_edit, GlassDrawable.Variant.ICON, 16f);
        return map;
    }

    private static void addSpec(Map<android.graphics.drawable.Drawable.ConstantState, GlassSpec> map,
                                Resources res, Resources.Theme theme, int resId,
                                GlassDrawable.Variant variant, float radiusDp) {
        try {
            Drawable d = res.getDrawable(resId, theme);
            Drawable.ConstantState cs = d != null ? d.getConstantState() : null;
            if (cs != null) map.put(cs, new GlassSpec(variant, radiusDp));
        } catch (Throwable ignored) {
            // Static XML fallback still renders translucent glass if a resource cannot load.
        }
    }

    @Nullable
    private static GlassSpec parseTag(Object tag) {
        if (!(tag instanceof String)) return null;
        String s = (String) tag;
        if (!s.startsWith(GLASS_TAG_PREFIX)) return null;
        String[] parts = s.substring(GLASS_TAG_PREFIX.length()).split(":");
        if (parts.length == 0) return null;
        GlassDrawable.Variant variant;
        switch (parts[0]) {
            case "panel": variant = GlassDrawable.Variant.PANEL; break;
            case "card": variant = GlassDrawable.Variant.CARD; break;
            case "button": variant = GlassDrawable.Variant.BUTTON; break;
            case "primary": variant = GlassDrawable.Variant.PRIMARY; break;
            case "menu": variant = GlassDrawable.Variant.MENU_ITEM; break;
            case "row": variant = GlassDrawable.Variant.ROW; break;
            case "icon": variant = GlassDrawable.Variant.ICON; break;
            default: variant = GlassDrawable.Variant.PANEL; break;
        }
        float radius = GlassDrawable.defaultCornerDp(variant);
        if (parts.length > 1) {
            try {
                radius = Float.parseFloat(parts[1]);
            } catch (NumberFormatException ignored) {
                // Keep default radius.
            }
        }
        return new GlassSpec(variant, radius);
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

    /**
     * Attaches a real glass background to {@code view}, preserves its current padding, lifts it
     * with elevation so the outline-based shadow can draw, and keeps the backdrop crop aligned
     * with the view every frame.
     */
    public static void bindGlass(@NonNull final View view, @NonNull final GlassDrawable glass) {
        if (view.getTag(R.id.tag_glass_bound) != null) return;
        view.setTag(R.id.tag_glass_bound, Boolean.TRUE);

        int pl = view.getPaddingLeft(), pt = view.getPaddingTop();
        int pr = view.getPaddingRight(), pb = view.getPaddingBottom();
        view.setBackground(glass);
        view.setPadding(pl, pt, pr, pb);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            float density = view.getResources().getDisplayMetrics().density;
            float elevationDp = elevationFor(glass.getVariant());
            if (elevationDp > 0f) {
                float target = elevationDp * density;
                if (view.getElevation() < target) view.setElevation(target);
            }
            if (view.getOutlineProvider() == ViewOutlineProvider.BACKGROUND) {
                view.setClipToOutline(false);
            }
        }

        GlassPositionTracker tracker = new GlassPositionTracker(view, glass);
        view.setTag(R.id.tag_glass_tracker, tracker);
        tracker.attach();
        if (view instanceof Button || view instanceof CompoundButton) {
            attachPressAnimation(view);
        }
    }

    private static float elevationFor(GlassDrawable.Variant variant) {
        switch (variant) {
            case PRIMARY: return 10f;
            case PANEL: return 8f;
            case CARD: return 6f;
            case BUTTON: return 4f;
            case MENU_ITEM: return 4f;
            case ICON: return 3f;
            default: return 2f;
        }
    }

    private static final class GlassPositionTracker implements ViewTreeObserver.OnPreDrawListener,
            View.OnAttachStateChangeListener {
        private final View mView;
        private final GlassDrawable mGlass;
        private final int[] mViewLoc = new int[2];
        private final int[] mRootLoc = new int[2];

        GlassPositionTracker(View view, GlassDrawable glass) {
            mView = view;
            mGlass = glass;
        }

        void attach() {
            mView.addOnAttachStateChangeListener(this);
            mView.getViewTreeObserver().addOnPreDrawListener(this);
            sync();
        }

        @Override
        public boolean onPreDraw() {
            sync();
            return true;
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            v.getViewTreeObserver().addOnPreDrawListener(this);
            sync();
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            v.getViewTreeObserver().removeOnPreDrawListener(this);
        }

        void sync() {
            View root = mView.getRootView();
            if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return;
            mView.getLocationInWindow(mViewLoc);
            root.getLocationInWindow(mRootLoc);
            mGlass.setScreenPosition(
                    mViewLoc[0] - mRootLoc[0],
                    mViewLoc[1] - mRootLoc[1],
                    root.getWidth(),
                    root.getHeight());
        }
    }

    /**
     * Gives an existing view a real frosted Liquid Glass background whose blur stays aligned
     * with the ambient backdrop as the view moves (sliding dialogs, scroll containers, ...).
     */
    public static GlassDrawable applyGlassBackground(@NonNull final View view,
                                                     @NonNull GlassDrawable.Variant variant,
                                                     float radiusDp) {
        final GlassDrawable glass = new GlassDrawable(view.getContext(), variant, radiusDp);
        bindGlass(view, glass);
        return glass;
    }

    /** Springy scale + sheen feedback on press; does not consume click or long-click events. */
    public static void attachPressAnimation(final View view) {
        if (view.getTag(R.id.tag_glass_press_anim) != null) return;
        view.setTag(R.id.tag_glass_press_anim, Boolean.TRUE);
        final boolean isToggle = view instanceof CompoundButton;
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.animate().cancel();
                        v.animate().scaleX(isToggle ? 0.93f : 0.955f)
                                .scaleY(isToggle ? 0.93f : 0.955f)
                                .alpha(0.92f)
                                .setDuration(110)
                                .setInterpolator(PRESS_INTERPOLATOR)
                                .withLayer()
                                .start();
                        break;
                    case MotionEvent.ACTION_UP:
                        v.animate().cancel();
                        if (isToggle) {
                            // Swelling switch: springs past 1.0 and settles smoothly.
                            v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                                    .setDuration(360)
                                    .setInterpolator(SPRING_INTERPOLATOR)
                                    .withLayer()
                                    .start();
                        } else {
                            v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                                    .setDuration(340)
                                    .setInterpolator(SPRING_INTERPOLATOR)
                                    .withLayer()
                                    .start();
                        }
                        break;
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
    }
}
