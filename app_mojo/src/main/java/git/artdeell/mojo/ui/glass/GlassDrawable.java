package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * MJ Liquid Glass frosted surface.
 *
 * <p>Quality tiers (see {@link GlassQuality}):
 * <ul>
 *     <li>FULL (Android 13+): AGSL lens refraction with chromatic dispersion over the cached
 *     blurred backdrop, then tint, specular sheen, top light and edge stroke.</li>
 *     <li>BLUR: direct blurred backdrop sampling + tint/sheen/stroke.</li>
 *     <li>LITE (low-RAM, Battery Saver, old API): gradients only, zero backdrop sampling.</li>
 * </ul>
 * All paints, gradients and paths are cached on bounds change; draw() performs no allocations,
 * which keeps glass surfaces cheap at 90/120 Hz.</p>
 */
public class GlassDrawable extends Drawable {
    public enum Variant {
        PANEL, CARD, BUTTON, PRIMARY, MENU_ITEM, ROW
    }

    private final Context mContext;
    private final Variant mVariant;
    private final float mCornerDp;
    private final DisplayMetrics mMetrics;

    private final Paint mBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mBasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mOverlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTopLightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mClipPath = new Path();
    private final RectF mRectF = new RectF();
    private final Rect mSrc = new Rect();
    private final Rect mDst = new Rect();

    private int mScreenX;
    private int mScreenY;
    private int mScreenWidth;
    private int mScreenHeight;
    private float mExtraDim = 0f;
    private int mAlpha = 255;

    private GlassLensEffect mLensEffect;
    private boolean mLensChecked;

    public GlassDrawable(@NonNull Context context, @NonNull Variant variant) {
        this(context, variant, defaultCornerDp(variant));
    }

    public GlassDrawable(@NonNull Context context, @NonNull Variant variant, float cornerDp) {
        mContext = context.getApplicationContext();
        mVariant = variant;
        mCornerDp = cornerDp;
        mMetrics = mContext.getResources().getDisplayMetrics();
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(Math.max(1f, mMetrics.density));
        mGlowPaint.setStyle(Paint.Style.STROKE);
        mGlowPaint.setStrokeWidth(2f * mMetrics.density);
        mGlowPaint.setColor(0x3B8AE8FF);
    }

    private static float defaultCornerDp(Variant variant) {
        switch (variant) {
            case BUTTON: return 26f;
            case PRIMARY: return 30f;
            case CARD: return 18f;
            case ROW: return 16f;
            default: return 22f;
        }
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
    protected void onBoundsChange(@NonNull Rect bounds) {
        float radius = mCornerDp * mMetrics.density;
        mRectF.set(bounds.left, bounds.top, bounds.right, bounds.bottom);
        mClipPath.reset();
        mClipPath.addRoundRect(mRectF, radius, radius, Path.Direction.CW);

        int tint = tintColor();

        // Frosted body: dark translucent glass with subtle diagonal refraction
        mBasePaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{
                        mix(tint, 0x26FFFFFF, 0.10f),
                        tint,
                        mix(tint, 0x00000000, 0.18f)
                },
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));

        // Top inner edge highlight + diagonal specular streak
        mOverlayPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0x24FFFFFF, 0x00FFFFFF, 0x04FFFFFF, 0x16B8A6FF},
                new float[]{0f, 0.32f, 0.72f, 1f}, Shader.TileMode.CLAMP));

        mStrokePaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.left, bounds.bottom,
                new int[]{0x5AFFFFFF, 0x2CFFFFFF, 0x1EFFFFFF},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));

        // Soft top edge light line — cached with the bounds instead of recreated per frame
        mTopLightPaint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.top,
                new int[]{0x00000000, 0x45FFFFFF, 0x14FFFFFF, 0x00000000},
                new float[]{0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));

        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        invalidateSelf();
    }

    private int tintColor() {
        int base;
        switch (mVariant) {
            case PRIMARY: base = 0xC02669A8; break;
            case BUTTON: base = 0xB01B2E4C; break;
            case MENU_ITEM: base = 0xAA15243C; break;
            case ROW: base = 0x9E111D32; break;
            case CARD: base = 0xAC17263F; break;
            default: base = 0xB0142036; break;
        }
        if (mExtraDim > 0f) {
            base = mix(base, 0xFF060B16, Math.min(1f, mExtraDim));
        }
        return base;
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
                if (quality == GlassQuality.FULL) {
                    GlassLensEffect lens = getLensEffect();
                    if (lens != null) {
                        float minDim = Math.min(bounds.width(), bounds.height());
                        float lensHeight = Math.min(14f * density, minDim * 0.30f);
                        float lensAmount = Math.min(18f * density, minDim * 0.38f);
                        boolean rim = mVariant == Variant.PANEL || mVariant == Variant.CARD
                                || mVariant == Variant.PRIMARY;
                        drewBackdrop = lens.draw(canvas, bounds, backdrop,
                                mScreenX, mScreenY, sw, sh,
                                mCornerDp * density, alpha,
                                lensHeight, lensAmount, rim, rim, 1.15f);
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

        // Translucent dark glass tint layered over the (refracted) backdrop
        mBasePaint.setAlpha(alpha);
        canvas.drawRect(bounds, mBasePaint);

        // Inner highlight & refraction sheen
        mOverlayPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mOverlayPaint);

        // Soft top edge light line
        mTopLightPaint.setAlpha(alpha);
        canvas.drawRect(bounds.left, bounds.top + 1,
                bounds.right, bounds.top + 2 * density, mTopLightPaint);

        canvas.restore();

        // Outer edge stroke
        mStrokePaint.setAlpha(alpha);
        canvas.drawPath(mClipPath, mStrokePaint);

        if (mVariant == Variant.PRIMARY) {
            // Subtle luminous rim for the primary action
            mGlowPaint.setAlpha(alpha);
            canvas.drawPath(mClipPath, mGlowPaint);
        }
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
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
        mOverlayPaint.setColorFilter(colorFilter);
        mTopLightPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
