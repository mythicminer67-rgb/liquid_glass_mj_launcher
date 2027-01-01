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
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.PopupWindow;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.ToggleButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;

import git.artdeell.mojo.R;

/**
 * MJ Liquid Glass: applies genuine frosted &amp; refractive Liquid Glass across all launcher
 * screens, menus, dialogs, popups, inputs, switches, sliders, checkboxes, and buttons without
 * touching the Minecraft launching or runtime logic.
 */
public final class GlassHelper {
    public static final String TAG_GLASS_SKIP = "mj_glass_skip";
    private static final String GLASS_TAG_PREFIX = "mjglass:";

    private static final DecelerateInterpolator PRESS_INTERPOLATOR = new DecelerateInterpolator(2.6f);
    private static final OvershootInterpolator SPRING_INTERPOLATOR = new OvershootInterpolator(2.1f);
    private static final OvershootInterpolator POUR_INTERPOLATOR = new OvershootInterpolator(1.35f);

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
        GlassQuality.refresh(activity);
        enableHighRefreshRate(activity);
        View root = activity.findViewById(android.R.id.content);
        if (root == null) return;
        Map<Drawable.ConstantState, GlassSpec> xmlGlass = buildXmlGlassMap(activity);
        applyToInternal(root, activity, xmlGlass, true);
    }

    /**
     * Requests the highest supported display mode for this activity's window.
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
            // Keep system default refresh rate.
        }
    }

    public static void applyTo(@NonNull View root) {
        applyTo(root, root.getContext());
    }

    public static void applyTo(@NonNull View root, @NonNull Context context) {
        Map<Drawable.ConstantState, GlassSpec> xmlGlass = buildXmlGlassMap(context);
        applyToInternal(root, context, xmlGlass, true);
    }

    /**
     * Applies Android 12+ real window background blur, translucent Liquid Glass window chrome,
     * spring entry animation, and glass control styling to any Dialog / AlertDialog.
     */
    @NonNull
    public static <T extends Dialog> T applyToDialog(@NonNull T dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            styleDialogWindow(window, dialog.getContext());
            View decor = window.getDecorView();
            if (decor != null) {
                applyToInternal(decor, dialog.getContext(), null, false);
                animatePourIn(decor);
            }
        }
        return dialog;
    }

    /**
     * Applies Liquid Glass background blur (API 31+) and translucent dialog framing to a Window.
     */
    public static void styleDialogWindow(@Nullable Window window, @NonNull Context context) {
        if (window == null) return;
        try {
            boolean crossWindowBlur = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                WindowManager wm = window.getWindowManager();
                crossWindowBlur = wm != null && wm.isCrossWindowBlurEnabled();
            }
            if (crossWindowBlur) {
                window.setBackgroundDrawableResource(R.drawable.glass_dialog);
                float density = context.getResources().getDisplayMetrics().density;
                styleWindowBlur(window, Math.round(48f * density), Math.round(24f * density));
                window.setDimAmount(0.32f);
            } else {
                android.graphics.drawable.InsetDrawable fallback = new android.graphics.drawable.InsetDrawable(
                        GlassTintDrawable.createDialogFallback(context),
                        Math.round(12f * context.getResources().getDisplayMetrics().density));
                window.setBackgroundDrawable(fallback);
                window.setDimAmount(0.45f);
            }
        } catch (Throwable ignored) {
            // Keep fallback drawable.
        }
    }

    /**
     * Enables real hardware background blur on Android 12+ (API 31+) for floating windows.
     */
    public static void styleWindowBlur(@Nullable Window window, int bgBlurRadiusPx, int behindBlurRadiusPx) {
        if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        try {
            if (bgBlurRadiusPx > 0) {
                window.setBackgroundBlurRadius(bgBlurRadiusPx);
            }
            if (behindBlurRadiusPx > 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                WindowManager.LayoutParams lp = window.getAttributes();
                lp.setBlurBehindRadius(behindBlurRadiusPx);
                window.setAttributes(lp);
            }
        } catch (Throwable ignored) {
            // Ignore on devices that disable cross-window blur.
        }
    }

    /**
     * Applies Liquid Glass popup framing and a springy "pour out" animation to a PopupWindow.
     */
    public static void applyToPopupWindow(@NonNull PopupWindow popupWindow, @NonNull Context context) {
        popupWindow.setBackgroundDrawable(context.getResources().getDrawable(R.drawable.glass_popup_panel, context.getTheme()));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popupWindow.setElevation(12f * context.getResources().getDisplayMetrics().density);
        }
        View content = popupWindow.getContentView();
        if (content != null) {
            applyTo(content, context);
            animatePourIn(content);
        }
    }

    private static void animatePourIn(@NonNull final View view) {
        view.setAlpha(0f);
        view.setScaleX(0.94f);
        view.setScaleY(0.94f);
        view.animate().cancel();
        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(260)
                .setInterpolator(POUR_INTERPOLATOR)
                .start();
    }

    private static void applyToInternal(@NonNull View root, @NonNull Context context,
                                        @Nullable Map<Drawable.ConstantState, GlassSpec> xmlGlass,
                                        boolean allowRuntimeGlass) {
        if (root instanceof ViewGroup) {
            styleView(root, context, xmlGlass, allowRuntimeGlass);
            applyRecursive((ViewGroup) root, context, xmlGlass, allowRuntimeGlass);
        } else {
            styleView(root, context, xmlGlass, allowRuntimeGlass);
        }
    }

    private static void applyRecursive(ViewGroup parent, Context context,
                                       @Nullable Map<Drawable.ConstantState, GlassSpec> xmlGlass,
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
                                  @Nullable Map<Drawable.ConstantState, GlassSpec> xmlGlass,
                                  boolean allowRuntimeGlass) {
        boolean bound = view.getTag(R.id.tag_glass_bound) != null;

        if (!bound && allowRuntimeGlass) {
            GlassSpec spec = parseTag(view.getTag());
            if (spec == null && xmlGlass != null) {
                Drawable bg = view.getBackground();
                if (bg != null) {
                    Drawable.ConstantState cs = bg.getConstantState();
                    if (cs != null) spec = xmlGlass.get(cs);
                }
            }
            if (spec == null && isStandardButton(view)) {
                spec = new GlassSpec(GlassDrawable.Variant.BUTTON, GlassDrawable.defaultCornerDp(GlassDrawable.Variant.BUTTON));
            }
            if (spec == null && isPlainEditTextOrSpinner(view)) {
                spec = new GlassSpec(GlassDrawable.Variant.ROW, 16f);
            }
            if (spec != null) {
                GlassDrawable glass = new GlassDrawable(context, spec.variant, spec.radiusDp);
                bindGlass(view, glass);
                bound = true;
            }
        }

        if (!bound) {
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

        if (!allowRuntimeGlass && (view instanceof Button || view instanceof ToggleButton)
                && !(view instanceof CompoundButton)) {
            if (view.getTag(R.id.tag_glass_dialog_btn) == null && isDialogActionOrStandardButton(view)) {
                view.setTag(R.id.tag_glass_dialog_btn, Boolean.TRUE);
                int pl = view.getPaddingLeft(), pt = view.getPaddingTop();
                int pr = view.getPaddingRight(), pb = view.getPaddingBottom();
                view.setBackgroundResource(R.drawable.glass_button);
                view.setPadding(pl, pt, pr, pb);
            }
        }

        if ((view instanceof Button || view instanceof ImageButton || view instanceof CompoundButton
                || view instanceof SeekBar) && view.getTag(R.id.tag_glass_press_anim) == null) {
            attachPressAnimation(view);
        }
    }

    private static boolean isStandardButton(View view) {
        if (!(view instanceof Button)) return false;
        if (view instanceof CheckBox) return false;
        if (view instanceof CompoundButton && !(view instanceof ToggleButton)) return false;
        String className = view.getClass().getName();
        if (className.startsWith("com.kdt.mcgui.MineButton")
                || className.startsWith("com.kdt.mcgui.LauncherMenuButton")) return false;
        if (!(className.equals("androidx.appcompat.widget.AppCompatButton")
                || className.equals("android.widget.Button")
                || className.equals("android.widget.ToggleButton")
                || className.equals("androidx.appcompat.widget.AppCompatToggleButton"))) return false;
        Drawable bg = view.getBackground();
        if (bg instanceof ColorDrawable || bg instanceof RippleDrawable) return false;
        return true;
    }

    private static boolean isDialogActionOrStandardButton(View view) {
        Drawable bg = view.getBackground();
        return bg == null || bg instanceof RippleDrawable;
    }

    private static boolean isPlainEditTextOrSpinner(View view) {
        if (view instanceof EditText) {
            String className = view.getClass().getName();
            if (className.startsWith("com.kdt.mcgui.MineEditText")) return false;
            Drawable bg = view.getBackground();
            return bg != null && !(bg instanceof ColorDrawable) && !(bg instanceof GlassDrawable);
        }
        if (view instanceof Spinner) {
            String className = view.getClass().getName();
            if (className.startsWith("com.kdt.mcgui.AccountSpinner")) return false;
            Drawable bg = view.getBackground();
            return bg != null && !(bg instanceof ColorDrawable) && !(bg instanceof GlassDrawable);
        }
        return false;
    }

    private static Map<Drawable.ConstantState, GlassSpec> buildXmlGlassMap(Context context) {
        Map<Drawable.ConstantState, GlassSpec> map = new HashMap<>();
        Resources res = context.getResources();
        Resources.Theme theme = context.getTheme();
        addSpec(map, res, theme, R.drawable.glass_panel, GlassDrawable.Variant.PANEL, 24f);
        addSpec(map, res, theme, R.drawable.glass_card, GlassDrawable.Variant.CARD, 20f);
        addSpec(map, res, theme, R.drawable.background_card, GlassDrawable.Variant.CARD, 22f);
        addSpec(map, res, theme, R.drawable.background_overlay, GlassDrawable.Variant.CARD, 20f);
        addSpec(map, res, theme, R.drawable.background_control_editor, GlassDrawable.Variant.PANEL, 24f);
        addSpec(map, res, theme, R.drawable.menu_background, GlassDrawable.Variant.PANEL, 24f);
        addSpec(map, res, theme, R.drawable.glass_button, GlassDrawable.Variant.BUTTON, 20f);
        addSpec(map, res, theme, R.drawable.button_flat, GlassDrawable.Variant.BUTTON, 20f);
        addSpec(map, res, theme, R.drawable.button_flat_toggle, GlassDrawable.Variant.BUTTON, 20f);
        addSpec(map, res, theme, R.drawable.glass_menu_item, GlassDrawable.Variant.MENU_ITEM, 18f);
        addSpec(map, res, theme, R.drawable.glass_preference, GlassDrawable.Variant.ROW, 16f);
        addSpec(map, res, theme, R.drawable.glass_icon_button, GlassDrawable.Variant.ICON, 22f);
        addSpec(map, res, theme, R.drawable.glass_spinner, GlassDrawable.Variant.ROW, 16f);
        addSpec(map, res, theme, R.drawable.background_line, GlassDrawable.Variant.ROW, 16f);
        addSpec(map, res, theme, R.drawable.mine_button_background, GlassDrawable.Variant.PRIMARY, 24f);
        addSpec(map, res, theme, R.drawable.background_icon_edit, GlassDrawable.Variant.ICON, 14f);
        return map;
    }

    private static void addSpec(Map<Drawable.ConstantState, GlassSpec> map,
                                Resources res, Resources.Theme theme, int resId,
                                GlassDrawable.Variant variant, float radiusDp) {
        try {
            Drawable d = res.getDrawable(resId, theme);
            Drawable.ConstantState cs = d != null ? d.getConstantState() : null;
            if (cs != null) map.put(cs, new GlassSpec(variant, radiusDp));
        } catch (Throwable ignored) {
            // Static XML fallback renders translucent glass if a resource cannot load.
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
            case 0xFF555555:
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
            case PRIMARY: return 8f;
            case PANEL: return 7f;
            case CARD: return 5f;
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
                        v.animate().scaleX(isToggle ? 0.93f : 0.96f)
                                .scaleY(isToggle ? 0.93f : 0.96f)
                                .alpha(0.92f)
                                .setDuration(105)
                                .setInterpolator(PRESS_INTERPOLATOR)
                                .withLayer()
                                .start();
                        break;
                    case MotionEvent.ACTION_UP:
                        v.animate().cancel();
                        v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                                .setDuration(isToggle ? 360 : 320)
                                .setInterpolator(SPRING_INTERPOLATOR)
                                .withLayer()
                                .start();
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
