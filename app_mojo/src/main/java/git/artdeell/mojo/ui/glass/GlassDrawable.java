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
 * MJ Liquid Glass — clear, neutral Liquid Glass surface.
 *
 * <p>A glass surface samples the cached, genuinely blurred atmospheric backdrop at its exact
 * on-screen position (hardware AGSL lens refraction with chromatic dispersion on Android 13+,
 * frosted bitmap sampling on older versions) and layers on top of it:
 * <ul>
 *     <li>a low-alpha smoky neutral tint so the background stays visible through the glass,</li>
 *     <li>a soft top gloss and diagonal specular sweep,</li>
 *     <li>a bright reflective rim that fades toward the bottom, plus an inner bounce light,</li>
 *     <li>press / focus feedback driven by the view's drawable state,</li>
 *     <li>for the primary PLAY button: a translucent luminous cyan→violet glass body with a
 *     slowly travelling animated specular band.</li>
 * </ul>
 * All paints, paths and gradients are cached on bounds change; draw() performs no allocations.</p>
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
    private final RectF mLineRect = new RectF();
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
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(Math.max(1f, 1.15f * mMetrics.density));
        mGlowPaint.setStyle(Paint.Style.STROKE);
        mGlowPaint.setStrokeWidth(Math.max(2f, 2.4f * mMetrics.density));
        mGlowPaint.setColor(0x59A9EDFF);
        mTopLinePaint.setStyle(Paint.Style.STROKE);
        mTopLinePaint.setStrokeWidth(Math.max(1f, 1.35f * mMetrics.density));
        mBottomLinePaint.setStyle(Paint.Style.STROKE);
        mBottomLinePaint.setStrokeWidth(Math.max(1f, 0.9f * mMetrics.density));
        mPressedPaint.setColor(0x1FFFFFFF);
    }

    public static float defaultCornerDp(Variant variant) {
        switch (variant) {
            case PRIMARY: return 32f;
            case BUTTON: return 26f;
            case CARD: return 22f;
            case ROW: return 18f;
            case MENU_ITEM: return 22f;
            case ICON: return 24f;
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

        // Translucent smoky glass body: background remains clearly visible through it.
        mBasePaint.setShader(new LinearGradient(
                bounds.left, bounds.top,
                bounds.left + bounds.width() * 0.38f, bounds.bottom,
                new int[]{top, mid, bottom},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));

        // Soft top gloss: brightest along the upper edge, fading into the glass.
        int glossTop;
        int glossMid;
        switch (mVariant) {
            case PRIMARY:
                glossTop = 0x8CFFFFFF; glossMid = 0x24FFFFFF; break;
            case BUTTON:
            case MENU_ITEM:
                glossTop = 0x5EFFFFFF; glossMid = 0x14FFFFFF; break;
            default:
                glossTop = 0x4DFFFFFF; glossMid = 0x0FFFFFFF; break;
        }
        mGlossPaint.setShader(new LinearGradient(0, bounds.top, 0,
                bounds.top + bounds.height() * 0.58f,
                new int[]{glossTop, glossMid, 0x00FFFFFF},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));

        // Diagonal specular sweep across the glass face.
        mDiagonalPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0x2EFFFFFF, 0x0CFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x14E4D6FF},
                new float[]{0f, 0.26f, 0.52f, 0.78f, 1f}, Shader.TileMode.CLAMP));

        // Reflective rim: bright at the top, quieter at the bottom.
        int strokeTop;
        int strokeMid;
        int strokeBottom;
        if (mVariant == Variant.PRIMARY) {
            strokeTop = 0xF2FFFFFF; strokeMid = 0x70FFFFFF; strokeBottom = 0x45FFFFFF;
        } else if (mVariant == Variant.ICON) {
            strokeTop = 0xB3FFFFFF; strokeMid = 0x4DFFFFFF; strokeBottom = 0x2EFFFFFF;
        } else {
            strokeTop = 0xA6FFFFFF; strokeMid = 0x47FFFFFF; strokeBottom = 0x24FFFFFF;
        }
        mStrokePaint.setShader(new LinearGradient(0, bounds.top, 0, bounds.bottom,
                new int[]{strokeTop, strokeMid, strokeBottom},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));

        // Inner top light hairline (brightest slightly left of centre).
        mTopLinePaint.setShader(new LinearGradient(bounds.left, 0, bounds.right, 0,
                new int[]{0x00FFFFFF, 0xD9FFFFFF, 0x40FFFFFF, 0x00FFFFFF},
                new float[]{0.06f, 0.34f, 0.74f, 0.98f}, Shader.TileMode.CLAMP));

        // Inner bottom bounce light.
        mBottomLinePaint.setShader(new LinearGradient(bounds.left, 0, bounds.right, 0,
                new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF},
                new float[]{0.12f, 0.5f, 0.88f}, Shader.TileMode.CLAMP));

        if (mVariant == Variant.PRIMARY) {
            mBandWidthPx = Math.max(28f * mMetrics.density, bounds.width() * 0.30f);
            mBandShader = new LinearGradient(-mBandWidthPx * 0.5f, 0,
                    mBandWidthPx * 0.5f, 0,
                    new int[]{0x00FFFFFF, 0x52FFFFFF, 0x00FFFFFF},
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
            case PRIMARY: return dim(0x8C7DE6FF);
            case CARD: return dim(0x5E16191F);
            case BUTTON: return dim(0x66191D26);
            case MENU_ITEM: return dim(0x52181C24);
            case ROW: return dim(0x40171A21);
            case ICON: return dim(0x4D1B1F28);
            default: return dim(0x6B15181F);
        }
    }

    private int tintMid() {
        switch (mVariant) {
            case PRIMARY: return dim(0x7848B2EC);
            case CARD: return dim(0x4D101217);
            case BUTTON: return dim(0x4D11141A);
            case MENU_ITEM: return dim(0x3D111419);
            case ROW: return dim(0x300F1116);
            case ICON: return dim(0x33111419);
            default: return dim(0x57101217);
        }
    }

    private int tintBottom() {
        switch (mVariant) {
            case PRIMARY: return dim(0x7C9484FF);
            case CARD: return dim(0x420B0C10);
            case BUTTON: return dim(0x3D0C0E12);
            case MENU_ITEM: return dim(0x300C0E12);
            case ROW: return dim(0x260B0C10);
            case ICON: return dim(0x290C0E12);
            default: return dim(0x4A0B0C10);
        }
    }

    private int dim(int color) {
        if (mExtraDim <= 0f) return color;
        return mix(color, 0xFF07080B, Math.min(1f, mExtraDim));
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
                return true;
            default:
                // Rows and small circular icon buttons take the cheaper blur-sampling path.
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
                        float lensHeight = Math.min(15f * density, minDim * 0.32f);
                        float lensAmount = Math.min(19f * density, minDim * 0.42f);
                        drewBackdrop = lens.draw(canvas, bounds, backdrop,
                                mScreenX, mScreenY, sw, sh,
                                mRadiusPx, alpha,
                                lensHeight, lensAmount, true, true, 1.18f);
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

        // Smoky translucent body (background still shows through).
        mBasePaint.setAlpha(alpha);
        canvas.drawRect(bounds, mBasePaint);

        // Top gloss + diagonal specular sweep.
        mGlossPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mGlossPaint);
        mDiagonalPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mDiagonalPaint);

        // Animated travelling sheen on the primary PLAY button.
        if (mVariant == Variant.PRIMARY && mBandShader != null) {
            long elapsed = (SystemClock.uptimeMillis() - mStartTime) % 4600L;
            float cycle = elapsed / 4600f;
            if (cycle < 0.62f) {
                float p = cycle / 0.62f;
                float travel = bounds.left - mBandWidthPx
                        + p * (bounds.width() + mBandWidthPx * 2f);
                mBandMatrix.reset();
                mBandMatrix.setTranslate(travel, 0);
                mBandShader.setLocalMatrix(mBandMatrix);
                mBandPaint.setAlpha(alpha);
                canvas.save();
                canvas.rotate(22f, bounds.exactCenterX(), bounds.exactCenterY());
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
            mPressedPaint.setColor(mVariant == Variant.PRIMARY ? 0x26FFFFFF : 0x1FFFFFFF);
            mPressedPaint.setAlpha((int) (mPressedPaint.getAlpha() * (alpha / 255f)));
            canvas.drawRect(bounds, mPressedPaint);
        } else if (mFocused) {
            mPressedPaint.setColor(0x1FA9E8FF);
            mPressedPaint.setAlpha((int) (mPressedPaint.getAlpha() * (alpha / 255f)));
            canvas.drawRect(bounds, mPressedPaint);
        }

        // Inner top hairline + bottom bounce light.
        float inset = Math.min(mRadiusPx * 0.55f + 4f * density, bounds.width() * 0.28f);
        if (bounds.width() > inset * 2f) {
            float topY = bounds.top + 1.6f * density;
            mTopLinePaint.setAlpha(alpha);
            canvas.drawLine(bounds.left + inset, topY, bounds.right - inset, topY, mTopLinePaint);
            float bottomY = bounds.bottom - 1.2f * density;
            mBottomLinePaint.setAlpha(alpha);
            canvas.drawLine(bounds.left + inset, bottomY, bounds.right - inset, bottomY, mBottomLinePaint);
        }

        canvas.restore();

        if (!mEnabled) {
            mStrokePaint.setAlpha((int) (alpha * 0.45f));
            canvas.drawPath(mClipPath, mStrokePaint);
            if (mVariant == Variant.PRIMARY) {
                mGlowPaint.setAlpha((int) (alpha * 0.25f));
                canvas.drawPath(mClipPath, mGlowPaint);
            }
            return;
        }

        // Outer reflective rim.
        mStrokePaint.setAlpha(alpha);
        canvas.drawPath(mClipPath, mStrokePaint);

        if (mFocused) {
            Paint focusPaint = mGlowPaint;
            int oldColor = focusPaint.getColor();
            focusPaint.setColor(0x8CA9EDFF);
            focusPaint.setAlpha(alpha);
            canvas.drawPath(mClipPath, focusPaint);
            focusPaint.setColor(oldColor);
        }

        if (mVariant == Variant.PRIMARY) {
            // Luminous halo rim for the primary action.
            mGlowPaint.setColor(0x59A9EDFF);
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
