package com.korazol.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** One short, entirely local, launcher-only reveal over the already loading WebView. */
final class LaunchIntroView extends View {
    private static final int NAVY = 0xff261c06;
    private static final int ICE = 0xffffd983;
    private static final int LAVENDER = 0xfff8dda2;
    private static final long DURATION_MS = 960L;
    private static final Typeface LABEL_TYPE = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path pitch = new Path();
    private final Path circle = new Path();
    private final Path trace = new Path();
    private final PathMeasure circleMeasure = new PathMeasure();
    private final RectF logoBounds = new RectF();
    private final float[] head = new float[2];
    private final Bitmap logo;
    private final Runnable start = this::animateIntro;
    private final Runnable fallback = this::dismiss;
    private Runnable onDismiss;
    private ValueAnimator animator;
    private Shader background;
    private boolean posted;
    private boolean dismissed;
    private float frame;
    private float centerX;
    private float centerY;
    private float size;

    LaunchIntroView(Context context, Runnable onDismiss) {
        super(context);
        this.onDismiss = onDismiss;
        logo = BitmapFactory.decodeResource(getResources(), R.drawable.korazol_icon);
        setClickable(true);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    static boolean motionEnabled(Context context) {
        if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) return false;
        return Settings.Global.getFloat(context.getContentResolver(),
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w == 0 || h == 0) return;
        centerX = w * .5f;
        centerY = h * .49f;
        size = Math.min(dp(208), Math.min(w * .62f, h * .50f));
        float left = centerX - size * .44f;
        float top = centerY - size * .69f;
        float right = centerX + size * .44f;
        float bottom = centerY + size * .69f;
        float boxHalf = size * .23f;
        float boxDepth = size * .18f;
        pitch.reset();
        pitch.addRect(left, top, right, bottom, Path.Direction.CW);
        pitch.moveTo(left, centerY);
        pitch.lineTo(right, centerY);
        pitch.moveTo(centerX - boxHalf, top);
        pitch.rLineTo(0, boxDepth);
        pitch.rLineTo(2 * boxHalf, 0);
        pitch.rLineTo(0, -boxDepth);
        pitch.moveTo(centerX - boxHalf, bottom);
        pitch.rLineTo(0, -boxDepth);
        pitch.rLineTo(2 * boxHalf, 0);
        pitch.rLineTo(0, boxDepth);
        pitch.addArc(centerX - size * .12f, top + boxDepth - size * .111f,
            centerX + size * .12f, top + boxDepth + size * .111f, 0, 180);
        pitch.addArc(centerX - size * .12f, bottom - boxDepth - size * .111f,
            centerX + size * .12f, bottom - boxDepth + size * .111f, 180, 180);
        circle.reset();
        circle.addArc(centerX - size * .305f, centerY - size * .305f,
            centerX + size * .305f, centerY + size * .305f, 200, 359.99f);
        circleMeasure.setPath(circle, false);
        background = new RadialGradient(centerX, centerY,
            Math.max(dp(1), Math.min(w * .82f, h * .74f)),
            new int[]{0xff473919, 0xff35280c, NAVY}, new float[]{0, .58f, 1f},
            Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!posted) {
            posted = true;
            post(start);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setShader(background);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        paint.setShader(null);

        float lineReveal = ease(clamp(frame / .36f));
        stroke(0xffbda369, (int)(54 * lineReveal), dp(1));
        canvas.drawPath(pitch, paint);
        stroke(LAVENDER, (int)(46 * lineReveal), dp(1));
        canvas.drawCircle(centerX, centerY, size * .355f, paint);
        stroke(ICE, (int)(70 * lineReveal), dp(1));
        canvas.drawPath(circle, paint);

        float draw = ease(clamp(frame / .70f));
        float length = circleMeasure.getLength();
        float distance = length * draw;
        if (distance > 0) {
            trace.reset();
            if (circleMeasure.getSegment(0, distance, trace, true)) {
                stroke(ICE, 183, dp(1.25f));
                canvas.drawPath(trace, paint);
            }
            trace.reset();
            if (circleMeasure.getSegment(Math.max(0, distance - length * .23f), distance, trace, true)) {
                stroke(ICE, 42, dp(5));
                canvas.drawPath(trace, paint);
                stroke(ICE, 255, dp(2));
                canvas.drawPath(trace, paint);
            }
            if (draw < .999f && circleMeasure.getPosTan(distance, head, null)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(ICE);
                paint.setAlpha(99);
                canvas.drawCircle(head[0], head[1], dp(4), paint);
                paint.setAlpha(255);
                canvas.drawCircle(head[0], head[1], dp(1.9f), paint);
            }
        }

        float logoProgress = ease(clamp(frame / .32f));
        float edge = size * (.39f + .125f * logoProgress);
        logoBounds.set(centerX - edge / 2, centerY - edge / 2,
            centerX + edge / 2, centerY + edge / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setAlpha((int)(218 + 37 * logoProgress));
        if (logo != null) canvas.drawBitmap(logo, null, logoBounds, paint);

        float textReveal = ease(clamp((frame - .12f) / .37f));
        paint.setColor(0xffffd983);
        paint.setAlpha((int)(235 * textReveal));
        paint.setTextSize(dp(10));
        paint.setTypeface(LABEL_TYPE);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("9 0 +   S C O R E", centerX, centerY + size * .48f, paint);
        stroke(LAVENDER, (int)(200 * textReveal), dp(1.3f));
        canvas.drawLine(centerX - dp(8), centerY + size * .55f,
                centerX + dp(8), centerY + size * .55f, paint);
    }

    private void animateIntro() {
        if (dismissed) return;
        if (!motionEnabled(getContext())) { dismiss(); return; }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(value -> {
            frame = (float)value.getAnimatedValue();
            setAlpha(1f - ease(clamp((frame - .72f) / .28f)));
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator value) {
                animator = null;
                dismiss();
            }
        });
        // Even an unusual global animation scale should not cover the app for long.
        postDelayed(fallback, 1250L);
        animator.start();
    }

    void dismiss() {
        if (dismissed) return;
        dismissed = true;
        removeCallbacks(start);
        removeCallbacks(fallback);
        if (animator != null) {
            animator.removeAllListeners();
            animator.removeAllUpdateListeners();
            animator.cancel();
            animator = null;
        }
        Runnable callback = onDismiss;
        onDismiss = null;
        if (callback != null) callback.run();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(start);
        removeCallbacks(fallback);
    }

    private void stroke(int color, int alpha, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        paint.setAlpha(alpha);
    }

    private float dp(float unit) {return unit * getResources().getDisplayMetrics().density;}
    private static float clamp(float x) {return Math.max(0f, Math.min(1f, x));}
    private static float ease(float x) {return x * x * (3f - 2f * x);}
}
