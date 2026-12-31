package com.kdt.mcgui;

import android.content.*;
import android.graphics.*;
import android.util.*;
import android.widget.EditText;

import git.artdeell.mojo.R;
import git.artdeell.mojo.ui.glass.GlassDrawable;
import git.artdeell.mojo.ui.glass.GlassHelper;

public class MineEditText extends androidx.appcompat.widget.AppCompatEditText {
	public MineEditText(Context ctx) {
		super(ctx);
		init();
	}

	public MineEditText(Context ctx, AttributeSet attrs) {
		super(ctx, attrs);
		init();
	}

	public void init() {
		// MJ Liquid Glass: frosted input field instead of a flat dark box.
		GlassDrawable glass = new GlassDrawable(getContext(), GlassDrawable.Variant.ROW, 16f);
		GlassHelper.bindGlass(this, glass);
		setTextColor(getResources().getColor(R.color.primary_text));
		setHintTextColor(getResources().getColor(R.color.tertiary_text));
		int padH = getResources().getDimensionPixelOffset(R.dimen._8sdp);
		int padV = getResources().getDimensionPixelOffset(R.dimen._4sdp);
		setPadding(padH, padV, padH, padV);
	}
}
