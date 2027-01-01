package com.kdt.mcgui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.ProgressBar;

import androidx.annotation.StringRes;
import androidx.core.content.res.ResourcesCompat;

import git.artdeell.mojo.R;

public class TextProgressBar extends ProgressBar {

    private int mTextPadding = 0;

    public TextProgressBar(Context context) {
        super(context, null, android.R.attr.progressBarStyleHorizontal);
        init();
    }

    public TextProgressBar(Context context, AttributeSet attrs) {
        super(context, attrs, android.R.attr.progressBarStyleHorizontal);
        init();
    }

    public TextProgressBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, android.R.attr.progressBarStyleHorizontal);
        init();
    }

    public TextProgressBar(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, android.R.attr.progressBarStyleHorizontal, defStyleRes);
        init();
    }

    private Paint mTextPaint;
    private String mText = "";

    private void init() {
        setProgressDrawable(ResourcesCompat.getDrawable(getResources(), R.drawable.view_text_progressbar, null));
        setProgress(0);
        mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTextPaint.setColor(getResources().getColor(R.color.primary_text));
        mTextPaint.setTypeface(ResourcesCompat.getFont(getContext(), R.font.noto_sans_bold));
        mTextPaint.setShadowLayer(4f, 0f, 1f, 0x9902040A);
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float innerH = Math.max(1f, getHeight() - getPaddingBottom() - getPaddingTop());
        mTextPaint.setTextSize(innerH * 0.52f);
        float pad = Math.max(mTextPadding, innerH * 0.45f);
        float xPos = pad;
        float yPos = (getHeight() / 2f) - ((mTextPaint.descent() + mTextPaint.ascent()) / 2f);
        canvas.drawText(mText, xPos, yPos, mTextPaint);
    }

    public final void setText(@StringRes int resid) {
        setText(getContext().getResources().getText(resid).toString());
    }

    public final void setText(String text) {
        mText = text != null ? text : "";
        invalidate();
    }

    public final void setTextPadding(int padding) {
        mTextPadding = padding;
    }
}
