package com.kdt.mcgui;

import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.util.*;

import androidx.core.content.res.ResourcesCompat;

import git.artdeell.mojo.R;

public class MineButton extends androidx.appcompat.widget.AppCompatButton {
	
	public MineButton(Context ctx) {
		this(ctx, null);
	}
	
	public MineButton(Context ctx, AttributeSet attrs) {
		super(ctx, attrs);
		init();
	}

	public void init() {
		// MJ Liquid Glass: glossy pill button with luminous typography
		setTypeface(ResourcesCompat.getFont(getContext(), R.font.noto_sans_bold));
		setBackground(ResourcesCompat.getDrawable(getResources(), R.drawable.mine_button_background, null));
		setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimensionPixelSize(R.dimen._13ssp));
		setTextColor(getResources().getColor(R.color.primary_text));
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			setLetterSpacing(0.06f);
			setStateListAnimator(null);
		}
		setShadowLayer(10f, 0f, 2f, 0x55CFF6FF);
	}

}
