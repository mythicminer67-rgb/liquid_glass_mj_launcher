package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * MJ Liquid Glass frosted surface.
 * Samples the blurred ambient backdrop at the exact on-screen position of its host view,
 * then layers a translucent tint, refraction gradient, inner top highlight and edge light.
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

    public GlassDrawable(@NonNull Context context, @NonNull Variant variant) {
        this(context, variant, defaultCornerDp(variant));
    }

    public GlassDrawable(@NonNull Context context, @NonNull Variant variant, float cornerDp) {
        mContext = context.getApplicationContext();
        mVariant = variant;
        mCornerDp = cornerDp;
        mMetrics = mContext.getResources().getDisplayMetrics();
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
        mScreenX = x;
        mScreenY = y;
        mScreenWidth = screenWidth;
        mScreenHeight = screenHeight;
        invalidateSelf();
    }

    /** Optional extra darkening for nested surfaces (0..1). */
    public void setExtraDim(float dim) {
        mExtraDim = dim;
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        float radius = mCornerDp * mMetrics.density;
        mRectF.set(bounds.left, bounds.top, bounds.right, bounds.bottom);
        mClipPath.reset();
        mClipPath.addRoundRect(mRectF, radius, radius, Path.Direction.CW);

        float w = bounds.width();
        float h = bounds.height();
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
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(Math.max(1f, mMetrics.density));

        // Keep dimensions referenced for clarity of gradient geometry
        if (w <= 0 || h <= 0) return;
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

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;

        int alpha = getAlpha();
        if (alpha <= 0) return;

        canvas.save();
        canvas.clipPath(mClipPath);

        // 1. Real blurred backdrop sampled at this view's screen position
        int sw = mScreenWidth > 0 ? mScreenWidth : bounds.width();
        int sh = mScreenHeight > 0 ? mScreenHeight : bounds.height();
        Bitmap backdrop = GlassBackdrop.getInstance(mContext).getBlurred(mContext, sw, sh);
        if (backdrop != null) {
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
        // Translucent dark glass tint layered over the blurred backdrop
        mBasePaint.setAlpha(alpha);
        canvas.drawRect(bounds, mBasePaint);

        // 2. Inner highlight & refraction sheen
        mOverlayPaint.setAlpha(alpha);
        canvas.drawRect(bounds, mOverlayPaint);

        // 3. Soft top edge light line
        Paint topLight = new Paint(Paint.ANTI_ALIAS_FLAG);
        topLight.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.top,
                new int[]{0x00000000, 0x45FFFFFF, 0x14FFFFFF, 0x00000000},
                new float[]{0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        topLight.setAlpha(alpha);
        canvas.drawRect(bounds.left, bounds.top + 1, bounds.right, bounds.top + 2 * mMetrics.density, topLight);

        canvas.restore();

        // 4. Outer edge stroke
        mStrokePaint.setAlpha(alpha);
        canvas.drawPath(mClipPath, mStrokePaint);

        if (mVariant == Variant.PRIMARY) {
            // Subtle luminous rim for the primary action
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.STROKE);
            glow.setColor(0x3B8AE8FF);
            glow.setStrokeWidth(2f * mMetrics.density);
            glow.setAlpha(alpha);
            canvas.drawPath(mClipPath, glow);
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
        mBasePaint.setColorFilter(colorFilter);
        mOverlayPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
