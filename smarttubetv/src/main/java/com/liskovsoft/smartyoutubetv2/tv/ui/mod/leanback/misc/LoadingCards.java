package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Draw the placeholders together to avoid individual view animations. */
final class LoadingCards extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator pulse = ValueAnimator.ofInt(110, 210);

    LoadingCards(Context context) {
        super(context);
        paint.setColor(0xff424249);
        pulse.setDuration(800);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(a -> {
            paint.setAlpha((Integer) a.getAnimatedValue());
            invalidate();
        });
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) pulse.start();
    }

    @Override protected void onDetachedFromWindow() {
        pulse.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        float gap = 16 * getResources().getDisplayMetrics().density;
        int count = Math.max(1, Math.round(getWidth() / (gap * 14)));
        float width = (getWidth() - gap) / count - gap;
        if (width <= 0) return;
        float height = width * 9 / 16;
        for (float y = gap; y < getHeight(); y += height + gap * 4) {
            for (int i = 0; i < count; i++) {
                float x = gap + i * (width + gap);
                canvas.drawRoundRect(x, y, x + width, y + height, gap / 2, gap / 2, paint);
                float top = y + height + gap * .6f;
                canvas.drawRoundRect(x, top, x + width * .82f, top + gap * .65f, gap, gap, paint);
                canvas.drawRoundRect(x, top + gap, x + width * .48f, top + gap * 1.5f, gap, gap, paint);
            }
        }
    }
}
