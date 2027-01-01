package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * MJ Liquid Glass — true clear, refractive Liquid Glass surface.
 *
 * <p>Each surface samples the genuinely blurred atmospheric backdrop at its exact on-screen
 * position (hardware AGSL SDF lens refraction + chromatic dispersion on Android 13+, GPU
 * {@code RenderEffect} blurred sampling on Android 12+, frosted Gaussian fallback on older
 * devices) and layers on top of it:
 * <ul>
 *     <li>a low-alpha smoky crystal tint so the blurred depth &amp; colors visibly shine through,</li>
 *     <li>a delicate fresnel shimmer &amp; subtle cyan/blue/violet/white refraction sweep,</li>
 *     <li>an ultra-thin (~0.8dp) iridescent reflective rim instead of thick silver outlines,</li>
 *     <li>press / focus / disabled states driven by the view's drawable state,</li>
 *     <li>for {@link Variant#PRIMARY}: a translucent sapphire-cyan-violet glass pill with a
 *     soft travelling optical glint.</li>
 * </ul>
 * All shaders, paths, and paints are cached on bounds change; draw() performs zero allocations.</p>
 */
public class GlassDrawable extends Drawable {
    public enum Variant {
        PANEL, CARD, BUTTON, PRIMARY, MENU_ITEM, ROW, ICON
    }

    private final Context mContext;
    private final Variant mVariant;
    private final float mCornerDp;
    private final DisplayMetrics mMetrics;
    private final long mStartTime = SystemClock.uptimeMillis();

    private final Paint mBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mBasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDiagonalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTopLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBottomLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mClipPath = new Path();
    private final RectF mRectF = new RectF();
    private final Rect mSrc = new Rect();
    private final Rect mDst = new Rect();
    private final Matrix mBandMatrix = new Matrix();

    private int mScreenX;
    private int mScreenY;
    private int mScreenWidth;
    private int mScreenHeight;
    private float mExtraDim = 0f;
    private int mAlpha = 255;
    private float mRadiusPx = 0f;
    private float mBandWidthPx = 0f;

    private boolean mPressed;
    private boolean mFocused;
    private boolean mEnabled = true;

    private LinearGradient mBandShader;
    private GlassLensEffect mLensEffect;
    private boolean mLensChecked;

    private final Runnable mSheenRunnable = new Runnable() {
        @Override
        public void run() {
            invalidateSelf();
        }
    };

    public GlassDrawable(@NonNull Context context, @NonNull Variant variant) {
        this(context, variant, defaultCornerDp(variant));
    }

    public GlassDrawable(@NonNull Context context, @NonNull Variant variant, float cornerDp) {
        mContext = context.getApplicationContext();
        mVariant = variant;
        mCornerDp = cornerDp;
        mMetrics = mContext.getResources().getDisplayMetrics();

        // Thin optical hairline rim instead of thick silver borders.
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(Math.max(1f, 0.85f * mMetrics.density));

        mGlowPaint.setStyle(Paint.Style.STROKE);
        mGlowPaint.setStrokeWidth(Math.max(1.5f, 1.8f * mMetrics.density));
        mGlowPaint.setColor(0x3D7DD3FC);

        mTopLinePaint.setStyle(Paint.Style.STROKE);
        mTopLinePaint.setStrokeWidth(Math.max(0.8f, 0.7f * mMetrics.density));

        mBottomLinePaint.setStyle(Paint.Style.STROKE);
        mBottomLinePaint.setStrokeWidth(Math.max(0.8f, 0.6f * mMetrics.density));

        mPressedPaint.setColor(0x227DD3FC);
    }

    public static float defaultCornerDp(Variant variant) {
        switch (variant) {
            case PRIMARY: return 24f;
            case BUTTON: return 20f;
            case CARD: return 20f;
            case ROW: return 16f;
            case MENU_ITEM: return 18f;
            case ICON: return 22f;
            default: return 24f;
        }
    }

    public Variant getVariant() {
        return mVariant;
    }

    public void setScreenPosition(int x, int y, int screenWidth, int screenHeight) {
        if (mScreenX == x && mScreenY == y
                && mScreenWidth == screenWidth && mScreenHeight == screenHeight) {
            return;
        }
        mScreenX = x;
        mScreenY = y;
        mScreenWidth = screenWidth;
        mScreenHeight = screenHeight;
        invalidateSelf();
    }

    /** Optional extra darkening for nested surfaces (0..1). */
    public void setExtraDim(float dim) {
        if (mExtraDim == dim) return;
        mExtraDim = dim;
        invalidateSelf();
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean pressed = false;
        boolean focused = false;
        boolean enabled = false;
        for (int s : state) {
            if (s == android.R.attr.state_pressed || s == android.R.attr.state_checked) pressed = true;
            else if (s == android.R.attr.state_focused || s == android.R.attr.state_hovered) focused = true;
            else if (s == android.R.attr.state_enabled) enabled = true;
        }
        if (state.length == 0) enabled = true;
        if (pressed != mPressed || focused != mFocused || enabled != mEnabled) {
            mPressed = pressed;
            mFocused = focused;
            mEnabled = enabled;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        mRectF.set(bounds.left, bounds.top, bounds.right, bounds.bottom);
        float minDim = Math.min(bounds.width(), bounds.height());
        mRadiusPx = Math.min(mCornerDp * mMetrics.density, Math.max(0f, minDim * 0.5f));
        mClipPath.reset();
        mClipPath.addRoundRect(mRectF, mRadiusPx, mRadiusPx, Path.Direction.CW);

        if (bounds.width() <= 0 || bounds.height() <= 0) return;

        int top = tintTop();
        int mid = tintMid();
        int bottom = tintBottom();

        // Low-alpha clear crystal body so blurred depth & colors visibly shine through.
        mBasePaint.setShader(new LinearGradient(
                bounds.left, bounds.top,
                bounds.left + bounds.width() * 0.42f, bounds.bottom,
                new int[]{top, mid, bottom},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));

        // Delicate optical fresnel shimmer along top edge (never a plastic white slab).
        int glossTop = mVariant == Variant.PRIMARY ? 0x26FFFFFF : 0x16FFFFFF;
        int glossMid = mVariant == Variant.PRIMARY ? 0x0AFFFFFF : 0x04FFFFFF;
        mGlossPaint.setShader(new LinearGradient(0, bounds.top, 0,
                bounds.top + bounds.height() * 0.48f,
                new int[]{glossTop, glossMid, 0x00FFFFFF},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));

        // Subtle cyan -> white -> violet iridescent refraction across opposite corners.
        mDiagonalPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0x167DD3FC, 0x08FFFFFF, 0x00FFFFFF, 0x06C4B5FD, 0x14A78BFA},
                new float[]{0f, 0.24f, 0.54f, 0.80f, 1f}, Shader.TileMode.CLAMP));

        // Ultra-thin iridescent glass edge reflection.
        int strokeTL = mVariant == Variant.PRIMARY ? 0x80E0F7FF : 0x52FFFFFF;
        int strokeCyan = mVariant == Variant.PRIMARY ? 0x4D7DD3FC : 0x287DD3FC;
        int strokeMid = 0x12FFFFFF;
        int strokeViolet = mVariant == Variant.PRIMARY ? 0x4DA78BFA : 0x28A78BFA;
        int strokeBR = mVariant == Variant.PRIMARY ? 0x52C4B5FD : 0x33FFFFFF;
        mStrokePaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{strokeTL, strokeCyan, strokeMid, strokeViolet, strokeBR},
                new float[]{0f, 0.26f, 0.54f, 0.82f, 1f}, Shader.TileMode.CLAMP));

        // Delicate top inner specular edge.
        mTopLinePaint.setShader(new LinearGradient(bounds.left, 0, bounds.right, 0,
                new int[]{0x00FFFFFF, 0x40FFFFFF, 0x247DD3FC, 0x00FFFFFF},
                new float[]{0.08f, 0.36f, 0.72f, 0.94f}, Shader.TileMode.CLAMP));

        // Quiet bottom bounce glint.
        mBottomLinePaint.setShader(new LinearGradient(bounds.left, 0, bounds.right, 0,
                new int[]{0x00FFFFFF, 0x1FA78BFA, 0x00FFFFFF},
                new float[]{0.14f, 0.5f, 0.86f}, Shader.TileMode.CLAMP));

        if (mVariant == Variant.PRIMARY) {
            mBandWidthPx = Math.max(24f * mMetrics.density, bounds.width() * 0.28f);
            mBandShader = new LinearGradient(-mBandWidthPx * 0.5f, 0,
                    mBandWidthPx * 0.5f, 0,
                    new int[]{0x00FFFFFF, 0x28FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            mBandPaint.setShader(mBandShader);
        } else {
            mBandShader = null;
            mBandPaint.setShader(null);
        }
        invalidateSelf();
    }

    private int tintTop() {
        switch (mVariant) {
            case PRIMARY: return dim(0x4D257BE8);
            case CARD: return dim(0x20101624);
            case BUTTON: return dim(0x24141C2D);
            case MENU_ITEM: return dim(0x1E121A29);
            case ROW: return dim(0x16111724);
            case ICON: return dim(0x26162033);
            default: return dim(0x26101624);
        }
    }

    private int tintMid() {
        switch (mVariant) {
            case PRIMARY: return dim(0x3D2FA6F0);
            case CARD: return dim(0x140A0E18);
            case BUTTON: return dim(0x170D121F);
            case MENU_ITEM: return dim(0x140C101B);
            case ROW: return dim(0x0E0A0E17);
            case ICON: return dim(0x180D1320);
            default: return dim(0x180B0F1A);
        }
    }

    private int tintBottom() {
        switch (mVariant) {
            case PRIMARY: return dim(0x476366F1);
            case CARD: return dim(0x1C111624);
            case BUTTON: return dim(0x20141B2D);
            case MENU_ITEM: return dim(0x1B131A2A);
            case ROW: return dim(0x14101624);
            case ICON: return dim(0x20131B2A);
            default: return dim(0x22121828);
        }
    }

    private int dim(int color) {
        if (mExtraDim <= 0f) return color;
        return mix(color, 0xCC06080E, Math.min(1f, mExtraDim));
    }

    private static int mix(int a, int b, float ratio) {
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int al = (int) (aa + (ba - aa) * ratio);
        int r = (int) (ar + (br - ar) * ratio);
        int g = (int) (ag + (bg - ag) * ratio);
        int bl = (int) (ab + (bb - ab) * ratio);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    private GlassLensEffect getLensEffect() {
        if (!mLensChecked) {
            mLensChecked = true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    AgslLensEffect effect = new AgslLensEffect();
                    if (effect.isValid()) mLensEffect = effect;
                } catch (Throwable t) {
                    mLensEffect = null;
                }
            }
        }
        return mLensEffect;
    }

    private boolean usesLens() {
        switch (mVariant) {
            case PANEL:
            case CARD:
            case PRIMARY:
            case BUTTON:
            case MENU_ITEM:
            case ICON:
                return true;
            default:
                return false;
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;

        final int alpha = mAlpha;
        if (alpha <= 0) return;

        final GlassQuality quality = GlassQuality.get();
        final float density = mMetrics.density;
        boolean drewBackdrop = false;

        canvas.save();
        canvas.clipPath(mClipPath);

        if (quality != GlassQuality.LITE) {
            int sw = mScreenWidth > 0 ? mScreenWidth : bounds.width();
            int sh = mScreenHeight > 0 ? mScreenHeight : bounds.height();
            Bitmap backdrop = GlassBackdrop.getInstance(mContext).getBlurred(mContext, sw, sh);
            if (backdrop != null) {
                if (quality == GlassQuality.FULL && usesLens()) {
                    GlassLensEffect lens = getLensEffect();
                    if (lens != null) {
                        float minDim = Math.min(bounds.width(), bounds.height());
                        float lensHeight = Math.min(13f * density, minDim * 0.30f);
                        float lensAmount = Math.min(16f * density, minDim * 0.38f);
                        drewBackdrop = lens.draw(canvas, bounds, backdrop,
                                mScreenX, mScreenY, sw, sh,
                                mRadiusPx, alpha,
                                lensHeight, lensAmount, true, true, 1.24f);
                    }
                }
                if (!drewBackdrop) {
                    float sx = backdrop.getWidth() / (float) sw;
                    float sy = backdrop.getHeight() / (float) sh;
                    int left = clamp((int) (mScreenX * sx), 0, backdrop.getWidth() - 1);
                    int top = clamp((int) (mScreenY * sy), 0, backdrop.getHeight() - 1);
                    int right = clamp(left + Math.max(1, (int) (bounds.width() * sx)), left + 1, backdrop.getWidth());
                    int bottom = clamp(top + Math.max(1, (int) (bounds.height() * sy)), top + 1, backdrop.getHeight());
                    mSrc.set(left, top, right, bottom);
                    mDst.set(bounds);
                    mBitmapPaint.setAlpha(alpha);
                    canvas.drawBitmap(backdrop, mSrc, mDst, mBitmapPaint);
                }
            }
        }

        // Transparent smoked crystal tint.
        mBasePaint.setAlpha(alpha);
        canvas.drawRect(bounds, mBasePaint);

        // Subtle fresnel + corner refraction sweep.
        mGlossPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mGlossPaint);
        mDiagonalPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mDiagonalPaint);

        // Subtle animated prism glint on the primary action pill.
        if (mVariant == Variant.PRIMARY && mBandShader != null) {
            long elapsed = (SystemClock.uptimeMillis() - mStartTime) % 4800L;
            float cycle = elapsed / 4800f;
            if (cycle < 0.56f) {
                float p = cycle / 0.56f;
                float travel = bounds.left - mBandWidthPx
                        + p * (bounds.width() + mBandWidthPx * 2f);
                mBandMatrix.reset();
                mBandMatrix.setTranslate(travel, 0);
                mBandShader.setLocalMatrix(mBandMatrix);
                mBandPaint.setAlpha(alpha);
                canvas.save();
                canvas.rotate(20f, bounds.exactCenterX(), bounds.exactCenterY());
                canvas.drawRect(bounds.left - bounds.height(),
                        bounds.top - bounds.height(),
                        bounds.right + bounds.height(),
                        bounds.bottom + bounds.height(), mBandPaint);
                canvas.restore();
            }
            if (isVisible()) {
                scheduleSelf(mSheenRunnable, SystemClock.uptimeMillis() + 33L);
            }
        }

        // Press / focus feedback.
        if (mPressed) {
            mPressedPaint.setColor(mVariant == Variant.PRIMARY ? 0x2E7DD3FC : 0x227DD3FC);
            mPressedPaint.setAlpha((int) (mPressedPaint.getAlpha() * (alpha / 255f)));
            canvas.drawRect(bounds, mPressedPaint);
        } else if (mFocused) {
            mPressedPaint.setColor(0x1C7DD3FC);
            mPressedPaint.setAlpha((int) (mPressedPaint.getAlpha() * (alpha / 255f)));
            canvas.drawRect(bounds, mPressedPaint);
        }

        // Delicate top & bottom specular hairlines.
        float inset = Math.min(mRadiusPx * 0.55f + 4f * density, bounds.width() * 0.28f);
        if (bounds.width() > inset * 2f) {
            float topY = bounds.top + 1.1f * density;
            mTopLinePaint.setAlpha(alpha);
            canvas.drawLine(bounds.left + inset, topY, bounds.right - inset, topY, mTopLinePaint);
            float bottomY = bounds.bottom - 1.0f * density;
            mBottomLinePaint.setAlpha(alpha);
            canvas.drawLine(bounds.left + inset, bottomY, bounds.right - inset, bottomY, mBottomLinePaint);
        }

        canvas.restore();

        if (!mEnabled) {
            mStrokePaint.setAlpha((int) (alpha * 0.38f));
            canvas.drawPath(mClipPath, mStrokePaint);
            if (mVariant == Variant.PRIMARY) {
                mGlowPaint.setAlpha((int) (alpha * 0.20f));
                canvas.drawPath(mClipPath, mGlowPaint);
            }
            return;
        }

        // Thin reflective outer rim.
        mStrokePaint.setAlpha(alpha);
        canvas.drawPath(mClipPath, mStrokePaint);

        if (mFocused) {
            int oldColor = mGlowPaint.getColor();
            mGlowPaint.setColor(0x707DD3FC);
            mGlowPaint.setAlpha(alpha);
            canvas.drawPath(mClipPath, mGlowPaint);
            mGlowPaint.setColor(oldColor);
        }

        if (mVariant == Variant.PRIMARY) {
            mGlowPaint.setColor(0x3D7DD3FC);
            mGlowPaint.setAlpha(alpha);
            canvas.drawPath(mClipPath, mGlowPaint);
        }
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) {
            outline.setEmpty();
            return;
        }
        outline.setRoundRect(bounds, mRadiusPx > 0f ? mRadiusPx : mCornerDp * mMetrics.density);
    }

    @Override
    public void setAlpha(int alpha) {
        if (mAlpha != alpha) {
            mAlpha = alpha;
            invalidateSelf();
        }
    }

    @Override
    public int getAlpha() {
        return mAlpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        if (mBasePaint.getColorFilter() == colorFilter) return;
        mBasePaint.setColorFilter(colorFilter);
        mGlossPaint.setColorFilter(colorFilter);
        mDiagonalPaint.setColorFilter(colorFilter);
        mStrokePaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
