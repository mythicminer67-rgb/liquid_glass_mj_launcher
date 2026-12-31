package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import git.artdeell.mojo.R;

/**
 * A floating Liquid Glass container. It renders a real frosted blur of the ambient backdrop
 * sampled at the container's exact position, so the blur stays consistent while the panel
 * floats over the atmospheric background.
 */
public class GlassSurface extends FrameLayout {
    private GlassDrawable mGlassDrawable;
    private final int[] mViewLocation = new int[2];
    private final int[] mRootLocation = new int[2];

    public GlassSurface(@NonNull Context context) {
        this(context, null);
    }

    public GlassSurface(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassSurface(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(Context context, AttributeSet attrs) {
        GlassDrawable.Variant variant = GlassDrawable.Variant.PANEL;
        float radiusDp = -1f;
        float dim = 0f;

        if (attrs != null) {
            TypedArray ta = context.obtainStyledAttributes(attrs, R.styleable.GlassSurface);
            int variantIndex = ta.getInt(R.styleable.GlassSurface_glassVariant, 0);
            switch (variantIndex) {
                case 1: variant = GlassDrawable.Variant.CARD; break;
                case 2: variant = GlassDrawable.Variant.BUTTON; break;
                case 3: variant = GlassDrawable.Variant.PRIMARY; break;
                case 4: variant = GlassDrawable.Variant.MENU_ITEM; break;
                case 5: variant = GlassDrawable.Variant.ROW; break;
                default: variant = GlassDrawable.Variant.PANEL; break;
            }
            if (ta.hasValue(R.styleable.GlassSurface_glassRadius)) {
                radiusDp = ta.getDimensionPixelSize(R.styleable.GlassSurface_glassRadius, 0)
                        / context.getResources().getDisplayMetrics().density;
            }
            dim = ta.getFloat(R.styleable.GlassSurface_glassDim, 0f);
            ta.recycle();
        }

        mGlassDrawable = radiusDp > 0f
                ? new GlassDrawable(context, variant, radiusDp)
                : new GlassDrawable(context, variant);
        if (dim > 0f) mGlassDrawable.setExtraDim(dim);
        setBackground(mGlassDrawable);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            float density = context.getResources().getDisplayMetrics().density;
            setElevation((variant == GlassDrawable.Variant.PRIMARY ? 10f : 8f) * density);
            setClipToOutline(false);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        updateBackdropWindow();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(new Runnable() {
            @Override
            public void run() {
                updateBackdropWindow();
            }
        });
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (visibility == VISIBLE) updateBackdropWindow();
    }

    /** Re-sync the backdrop crop if the panel moves (e.g. inside a scrolling container). */
    public void refreshBackdrop() {
        updateBackdropWindow();
    }

    private void updateBackdropWindow() {
        if (mGlassDrawable == null) return;
        View root = getRootView();
        if (root == null) return;
        int rootWidth = root.getWidth();
        int rootHeight = root.getHeight();
        if (rootWidth <= 0 || rootHeight <= 0) return;

        getLocationInWindow(mViewLocation);
        root.getLocationInWindow(mRootLocation);
        mGlassDrawable.setScreenPosition(
                mViewLocation[0] - mRootLocation[0],
                mViewLocation[1] - mRootLocation[1],
                rootWidth,
                rootHeight);
    }
}
