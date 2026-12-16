package it.gabriele.mazdalauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Slider verticale trascinabile: 0 in basso, max in alto. */
public class VerticalSlider extends View {
    public interface Listener { void onChanged(int progress, boolean fromUser); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float d;
    private int max = 100, progress;
    private Listener listener;

    public VerticalSlider(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
    }

    public void setListener(Listener l) { listener = l; }
    public int getMax() { return max; }
    public int getProgress() { return progress; }
    public void setMax(int m) { max = Math.max(1, m); progress = Math.min(progress, max); invalidate(); }
    public void setProgress(int p) { progress = Math.max(0, Math.min(max, p)); invalidate(); }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        float thumb = 15 * d;                 // raggio del cursore
        float top = thumb, bottom = h - thumb;
        float cx = w / 2f, tw = 7 * d;        // metà larghezza barra
        float y = bottom - (bottom - top) * progress / max;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Themes.color(getContext(), R.attr.tTrack));
        rect.set(cx - tw / 2, top, cx + tw / 2, bottom);
        cv.drawRoundRect(rect, tw, tw, paint);
        paint.setColor(Themes.color(getContext(), R.attr.tAccent));
        rect.set(cx - tw / 2, y, cx + tw / 2, bottom);
        cv.drawRoundRect(rect, tw, tw, paint);
        paint.setColor(Themes.color(getContext(), R.attr.tText));
        cv.drawCircle(cx, y, thumb, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3 * d);
        paint.setColor(Themes.color(getContext(), R.attr.tAccent));
        cv.drawCircle(cx, y, thumb - 1.5f * d, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                float thumb = 15 * d;
                float top = thumb, bottom = getHeight() - thumb;
                float f = 1f - (e.getY() - top) / Math.max(1f, bottom - top);
                int p = Math.round(Math.max(0f, Math.min(1f, f)) * max);
                if (p != progress) {
                    progress = p;
                    invalidate();
                    if (listener != null) listener.onChanged(p, true);
                } else if (e.getActionMasked() == MotionEvent.ACTION_DOWN && listener != null) {
                    listener.onChanged(p, true);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                return true;
        }
        return super.onTouchEvent(e);
    }
}
