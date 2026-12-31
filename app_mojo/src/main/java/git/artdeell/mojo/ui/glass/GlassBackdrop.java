package git.artdeell.mojo.ui.glass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.DisplayMetrics;

import java.util.Random;

/**
 * MJ Liquid Glass ambient backdrop.
 *
 * <p>A deep near-black atmospheric scene with soft, desaturated light fields (silver, ice-blue,
 * pale lavender and a hint of teal). Two cached versions are generated:</p>
 * <ul>
 *     <li><b>sharp</b> — drawn by {@link GlassBackgroundView} behind the interface;</li>
 *     <li><b>blurred</b> — genuinely blurred (downsample + BlurMaskFilter + smooth upscale), sampled
 *     by every {@link GlassDrawable} at its on-screen position to create frosted refraction.</li>
 * </ul>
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
        float maxDim = Math.max(w, h);

        // Deep near-black base with a barely-there cool graphite lift.
        paint.setShader(new LinearGradient(0, 0, w * 0.22f, h,
                new int[]{0xFF0A0B10, 0xFF06070B, 0xFF030304, 0xFF07080C},
                new float[]{0f, 0.36f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // Soft, desaturated light fields: enough luminance for the glass to refract, never navy.
        drawGlow(canvas, w * 0.12f, h * 0.10f, maxDim * 0.64f, 0x70DCE8F4, 0x00DCE8F4);
        drawGlow(canvas, w * 0.88f, h * 0.18f, maxDim * 0.58f, 0x4F9FC2E6, 0x009FC2E6);
        drawGlow(canvas, w * 0.74f, h * 0.52f, maxDim * 0.50f, 0x3D9E92E0, 0x009E92E0);
        drawGlow(canvas, w * 0.10f, h * 0.80f, maxDim * 0.56f, 0x367FC7C8, 0x007FC7C8);
        drawGlow(canvas, w * 0.90f, h * 0.88f, maxDim * 0.50f, 0x2E9AA0D8, 0x009AA0D8);
        drawGlow(canvas, w * 0.60f, h * 0.70f, maxDim * 0.26f, 0x36F4F7FF, 0x00F4F7FF);
        drawGlow(canvas, w * 0.38f, h * 0.40f, maxDim * 0.22f, 0x22E8F2FF, 0x00E8F2FF);

        // Diagonal light ribbons: a wide soft wash plus a thin bright streak.
        paint.setShader(null);
        canvas.save();
        canvas.translate(w * 0.5f, h * 0.5f);
        canvas.rotate(-27f);
        paint.setShader(new LinearGradient(-w, -h * 0.28f, w, h * 0.28f,
                new int[]{0x00000000, 0x0FFFFFFF, 0x00000000, 0x12E8F2FF, 0x00000000},
                new float[]{0f, 0.22f, 0.44f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(-w, -h, w, h, paint);

        paint.setShader(new LinearGradient(-w * 0.7f, -h * 0.05f, w * 0.7f, h * 0.05f,
                new int[]{0x00000000, 0x1FFFFFFF, 0x00000000},
                new float[]{0.18f, 0.5f, 0.82f}, Shader.TileMode.CLAMP));
        canvas.drawRect(-w, -h * 0.075f, w, h * 0.075f, paint);
        canvas.restore();

        // Vignette so floating glass panels stand out against the dark edges.
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.42f, maxDim * 0.78f,
                0x00000000, 0xC2030306, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // Fine dither grain to prevent banding in the dark gradients.
        paint.setShader(null);
        Random random = new Random(20261231L);
        int grains = Math.min(4200, (w * h) / 120);
        paint.setColor(0x0CFFFFFF);
        for (int i = 0; i < grains; i++) {
            canvas.drawPoint(random.nextInt(w), random.nextInt(h), paint);
        }
        return bitmap;
    }

    private static void drawGlow(Canvas canvas, float cx, float cy, float radius, int center, int edge) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{center, center & 0x00FFFFFF, edge},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
    }

    private static Bitmap blur(Bitmap source) {
        // Downsample, apply a true Gaussian BlurMaskFilter, then upscale smoothly.
        // This yields a genuine frosted blur on every API level (21+) without RenderScript.
        int smallW = Math.max(1, source.getWidth() / 6);
        int smallH = Math.max(1, source.getHeight() / 6);
        Bitmap small = Bitmap.createScaledBitmap(source, smallW, smallH, true);
        Bitmap blurredSmall = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(blurredSmall);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setMaskFilter(new BlurMaskFilter(Math.max(3f, Math.min(smallW, smallH) * 0.05f),
                BlurMaskFilter.Blur.NORMAL));
        c.drawBitmap(small, 0, 0, p);

        Bitmap result = Bitmap.createScaledBitmap(blurredSmall, source.getWidth(), source.getHeight(), true);
        small.recycle();
        blurredSmall.recycle();
        return result;
    }
}
