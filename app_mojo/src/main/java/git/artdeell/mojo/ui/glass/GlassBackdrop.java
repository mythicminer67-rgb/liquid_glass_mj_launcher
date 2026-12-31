package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.DisplayMetrics;

import java.util.Random;

/**
 * MJ Liquid Glass ambient backdrop.
 * Generates a cached, dark aurora mesh and its genuinely blurred counterpart, which glass
 * surfaces sample at their on-screen position to create frosted refraction.
 */
public final class GlassBackdrop {
    private static GlassBackdrop sInstance;

    private Bitmap mSharp;
    private Bitmap mBlurred;
    private int mWidth;
    private int mHeight;

    private GlassBackdrop() {}

    public static synchronized GlassBackdrop getInstance(Context context) {
        if (sInstance == null) sInstance = new GlassBackdrop();
        return sInstance;
    }

    public synchronized Bitmap getBlurred(Context context, int width, int height) {
        ensure(context, width, height);
        return mBlurred;
    }

    public synchronized Bitmap getSharp(Context context, int width, int height) {
        ensure(context, width, height);
        return mSharp;
    }

    private void ensure(Context context, int width, int height) {
        if (width <= 0 || height <= 0) return;
        // Cap resolution to keep memory and blur cost low on high-density screens.
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        float scale = Math.min(1f, 900f / Math.max(width, height));
        int targetW = Math.max(1, (int) (width * scale));
        int targetH = Math.max(1, (int) (height * scale));
        if (mBlurred != null && mWidth == targetW && mHeight == targetH) return;

        recycle();
        mWidth = targetW;
        mHeight = targetH;
        mSharp = renderSharp(targetW, targetH, metrics.density);
        mBlurred = blur(mSharp);
    }

    private void recycle() {
        if (mSharp != null) { mSharp.recycle(); mSharp = null; }
        if (mBlurred != null) { mBlurred.recycle(); mBlurred = null; }
    }

    private static Bitmap renderSharp(int w, int h, float density) {
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        // Base midnight gradient
        paint.setShader(new LinearGradient(0, 0, w * 0.35f, h,
                new int[]{0xFF0D1730, 0xFF0A1022, 0xFF060A15, 0xFF0B1226},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // Soft aurora light fields (additive-looking layered radial gradients)
        drawGlow(canvas, w * 0.16f, h * 0.12f, Math.max(w, h) * 0.58f, 0x6628B6E0, 0x000E1C38);
        drawGlow(canvas, w * 0.88f, h * 0.24f, Math.max(w, h) * 0.60f, 0x5C7C55E8, 0x0013263E);
        drawGlow(canvas, w * 0.50f, h * 0.72f, Math.max(w, h) * 0.68f, 0x4A3D7CE0, 0x000A1428);
        drawGlow(canvas, w * 0.06f, h * 0.86f, Math.max(w, h) * 0.48f, 0x441FB8A8, 0x000A1C26);
        drawGlow(canvas, w * 0.92f, h * 0.88f, Math.max(w, h) * 0.46f, 0x3E9A48C8, 0x00102030);
        drawGlow(canvas, w * 0.32f, h * 0.44f, Math.max(w, h) * 0.24f, 0x333AC6E8, 0x000B1C34);

        // Diagonal light ribbons for a subtle refractive feel
        paint.setShader(null);
        canvas.save();
        canvas.translate(w * 0.5f, h * 0.5f);
        canvas.rotate(-28f);
        paint.setShader(new LinearGradient(-w, -h * 0.3f, w, h * 0.3f,
                new int[]{0x00000000, 0x0AFFFFFF, 0x00000000, 0x0C8AE8FF, 0x00000000},
                new float[]{0f, 0.24f, 0.46f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(-w, -h, w, h, paint);
        canvas.restore();

        // Very subtle vignette so floating glass panels stand out
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.42f, Math.max(w, h) * 0.75f,
                0x00000000, 0x9902050E, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // Fine dither grain to prevent gradient banding
        paint.setShader(null);
        Random random = new Random(20261229L);
        int grains = Math.min(3500, (w * h) / 140);
        paint.setColor(0x0AFFFFFF);
        for (int i = 0; i < grains; i++) {
            canvas.drawPoint(random.nextInt(w), random.nextInt(h), paint);
        }
        return bitmap;
    }

    private static void drawGlow(Canvas canvas, float cx, float cy, float radius, int center, int edge) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{center, center & 0x00FFFFFF, edge},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
    }

    private static Bitmap blur(Bitmap source) {
        // Downsample then apply a true Gaussian BlurMaskFilter, then upscale smoothly.
        // This yields a genuine frosted blur on every API level (21+) without RenderScript.
        int smallW = Math.max(1, source.getWidth() / 7);
        int smallH = Math.max(1, source.getHeight() / 7);
        Bitmap small = Bitmap.createScaledBitmap(source, smallW, smallH, true);
        Bitmap blurredSmall = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(blurredSmall);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setMaskFilter(new BlurMaskFilter(Math.max(3f, Math.min(smallW, smallH) * 0.045f), BlurMaskFilter.Blur.NORMAL));
        c.drawBitmap(small, 0, 0, p);

        Bitmap result = Bitmap.createScaledBitmap(blurredSmall, source.getWidth(), source.getHeight(), true);
        small.recycle();
        blurredSmall.recycle();
        return result;
    }
}
