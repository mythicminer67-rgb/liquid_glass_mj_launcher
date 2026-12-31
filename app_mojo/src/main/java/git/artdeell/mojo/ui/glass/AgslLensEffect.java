package git.artdeell.mojo.ui.glass;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

import androidx.annotation.RequiresApi;

/**
 * Android 13+ AGSL lens refraction for MJ Liquid Glass.
 * The rounded-rect edge bends the already-cached blurred backdrop like a thick glass lens,
 * with optional chromatic dispersion and depth. Interior pixels take the fast single-sample path;
 * only the rim band evaluates the lens math, keeping per-frame cost low for 120 Hz displays.
 *
 * Shader math adapted from liquid-glass 0.3.0 / AndroidLiquidGlass (Apache-2.0, see NOTICE in the
 * reference project): RoundedRectRefractionWithDispersionShaderString.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class AgslLensEffect implements GlassLensEffect {
    private static final String SDF = ""
            + "float radiusAt(float2 coord, float4 radii) {\n"
            + "    if (coord.x >= 0.0) {\n"
            + "        if (coord.y <= 0.0) return radii.y;\n"
            + "        else return radii.z;\n"
            + "    } else {\n"
            + "        if (coord.y <= 0.0) return radii.x;\n"
            + "        else return radii.w;\n"
            + "    }\n"
            + "}\n"
            + "float sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    float outside = length(max(cornerCoord, 0.0)) - radius;\n"
            + "    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n"
            + "    return outside + inside;\n"
            + "}\n"
            + "float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n"
            + "        return sign(coord) * normalize(max(cornerCoord, 0.0));\n"
            + "    } else {\n"
            + "        float gradX = step(cornerCoord.y, cornerCoord.x);\n"
            + "        return sign(coord) * float2(gradX, 1.0 - gradX);\n"
            + "    }\n"
            + "}\n";

    private static final String SHADER = ""
            + "uniform shader content;\n"
            + "uniform float2 size;\n"
            + "uniform float4 cornerRadii;\n"
            + "uniform float refractionHeight;\n"
            + "uniform float refractionAmount;\n"
            + "uniform float depthEffect;\n"
            + "uniform float chromaticAberration;\n"
            + "uniform float saturation;\n"
            + SDF
            + "half4 vibrant(half4 c) {\n"
            + "    if (c.a <= 0.0) return c;\n"
            + "    half3 rgb = c.rgb / c.a;\n"
            + "    half l = dot(rgb, half3(0.213, 0.715, 0.072));\n"
            + "    return half4(clamp(mix(half3(l), rgb, half(saturation)), 0.0, 1.0) * c.a, c.a);\n"
            + "}\n"
            + "float circleMap(float x) {\n"
            + "    return 1.0 - sqrt(1.0 - x * x);\n"
            + "}\n"
            + "half4 main(float2 coord) {\n"
            + "    float2 halfSize = size * 0.5;\n"
            + "    float2 centeredCoord = coord - halfSize;\n"
            + "    float radius = cornerRadii.x;\n"
            + "    float sd = sdRoundedRect(centeredCoord, halfSize, radius);\n"
            + "    if (-sd >= refractionHeight) {\n"
            + "        return vibrant(content.eval(coord));\n"
            + "    }\n"
            + "    sd = min(sd, 0.0);\n"
            + "    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;\n"
            + "    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));\n"
            + "    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius)\n"
            + "            + depthEffect * normalize(centeredCoord + float2(0.0001, 0.0001)));\n"
            + "    float2 refractedCoord = coord + d * grad;\n"
            + "    if (chromaticAberration <= 0.001) {\n"
            + "        return vibrant(content.eval(refractedCoord));\n"
            + "    }\n"
            + "    float dispersionIntensity = chromaticAberration\n"
            + "            * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));\n"
            + "    float2 dispersedCoord = d * grad * dispersionIntensity;\n"
            + "    half4 color = half4(0.0);\n"
            + "    half4 red = vibrant(content.eval(refractedCoord + dispersedCoord));\n"
            + "    color.r += red.r / 3.5; color.a += red.a / 7.0;\n"
            + "    half4 orange = vibrant(content.eval(refractedCoord + dispersedCoord * 0.6667));\n"
            + "    color.r += orange.r / 3.5; color.g += orange.g / 7.0; color.a += orange.a / 7.0;\n"
            + "    half4 yellow = vibrant(content.eval(refractedCoord + dispersedCoord * 0.3333));\n"
            + "    color.r += yellow.r / 3.5; color.g += yellow.g / 3.5; color.a += yellow.a / 7.0;\n"
            + "    half4 green = vibrant(content.eval(refractedCoord));\n"
            + "    color.g += green.g / 3.5; color.a += green.a / 7.0;\n"
            + "    half4 cyan = vibrant(content.eval(refractedCoord - dispersedCoord * 0.3333));\n"
            + "    color.g += cyan.g / 3.5; color.b += cyan.b / 3.0; color.a += cyan.a / 7.0;\n"
            + "    half4 blue = vibrant(content.eval(refractedCoord - dispersedCoord * 0.6667));\n"
            + "    color.b += blue.b / 3.0; color.a += blue.a / 7.0;\n"
            + "    half4 purple = vibrant(content.eval(refractedCoord - dispersedCoord));\n"
            + "    color.r += purple.r / 7.0; color.b += purple.b / 3.0; color.a += purple.a / 7.0;\n"
            + "    return color;\n"
            + "}\n";

    private final RuntimeShader mShader;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix mLocalMatrix = new Matrix();
    private BitmapShader mContentShader;
    private Bitmap mBoundBitmap;
    private int mLastScreenX = Integer.MIN_VALUE;
    private int mLastScreenY = Integer.MIN_VALUE;
    private int mLastScreenW = -1;
    private int mLastScreenH = -1;

    AgslLensEffect() {
        RuntimeShader shader;
        try {
            shader = new RuntimeShader(SHADER);
        } catch (Throwable t) {
            shader = null;
        }
        mShader = shader;
        if (mShader != null) {
            mPaint.setShader(mShader);
        }
    }

    boolean isValid() {
        return mShader != null;
    }

    @Override
    public boolean draw(Canvas canvas, Rect bounds, Bitmap backdrop,
                        int screenX, int screenY, int screenWidth, int screenHeight,
                        float radiusPx, float alpha,
                        float refractionHeight, float refractionAmount,
                        boolean chromaticAberration, boolean depthEffect, float saturation) {
        if (mShader == null || backdrop == null || screenWidth <= 0 || screenHeight <= 0) {
            return false;
        }
        if (bounds.width() <= 0 || bounds.height() <= 0) return false;
        try {
            if (backdrop != mBoundBitmap) {
                mBoundBitmap = backdrop;
                mContentShader = new BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                mLastScreenX = Integer.MIN_VALUE;
            }
            float sx = backdrop.getWidth() / (float) screenWidth;
            float sy = backdrop.getHeight() / (float) screenHeight;
            if (mLastScreenX != screenX || mLastScreenY != screenY
                    || mLastScreenW != screenWidth || mLastScreenH != screenHeight) {
                mLocalMatrix.reset();
                mLocalMatrix.setScale(sx, sy);
                mLocalMatrix.postTranslate(screenX * sx, screenY * sy);
                mContentShader.setLocalMatrix(mLocalMatrix);
                mLastScreenX = screenX;
                mLastScreenY = screenY;
                mLastScreenW = screenWidth;
                mLastScreenH = screenHeight;
            }
            float w = bounds.width();
            float h = bounds.height();
            mShader.setInputShader("content", mContentShader);
            mShader.setFloatUniform("size", w, h);
            mShader.setFloatUniform("cornerRadii", radiusPx, radiusPx, radiusPx, radiusPx);
            mShader.setFloatUniform("refractionHeight", Math.max(1f, refractionHeight));
            mShader.setFloatUniform("refractionAmount", -refractionAmount);
            mShader.setFloatUniform("depthEffect", depthEffect ? 1f : 0f);
            mShader.setFloatUniform("chromaticAberration", chromaticAberration ? 1f : 0f);
            mShader.setFloatUniform("saturation", saturation);
            mPaint.setAlpha(alpha);

            int save = canvas.save();
            try {
                canvas.translate(bounds.left, bounds.top);
                canvas.drawRect(0, 0, w, h, mPaint);
            } finally {
                canvas.restoreToCount(save);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
