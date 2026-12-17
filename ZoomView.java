package com.mygallery.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** Image with pinch and double-tap zoom, panning, and swipe to the next item. */
class ZoomView extends ImageView {
    interface Listener {
        void onSwipe(int direction);
        void onTap();
    }

    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector scaler;
    private final GestureDetector gestures;
    private float zoom = 1;
    private boolean pinched;

    ZoomView(Context c, final Listener listener) {
        super(c);
        setScaleType(ScaleType.MATRIX);
        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                scale(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { listener.onTap(); return true; }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (zoom > 1.01f) reset(); else scale(2.5f, e.getX(), e.getY());
                return true;
            }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (zoom > 1.01f) { matrix.postTranslate(-dx, -dy); clamp(); }
                return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || b == null || zoom > 1.01f || pinched) return false;
                float dx = b.getX() - a.getX();
                if (Math.abs(dx) > getWidth() / 8 && Math.abs(dx) > Math.abs(b.getY() - a.getY())) {
                    listener.onSwipe(dx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
    }

    @Override public void setImageBitmap(Bitmap b) {
        super.setImageBitmap(b);
        reset();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        reset();
    }

    private void reset() {
        zoom = 1;
        matrix.reset();
        if (getDrawable() != null && getWidth() > 0) {
            float w = getDrawable().getIntrinsicWidth(), h = getDrawable().getIntrinsicHeight();
            float s = Math.min(getWidth() / w, getHeight() / h);
            matrix.postScale(s, s);
            matrix.postTranslate((getWidth() - w * s) / 2, (getHeight() - h * s) / 2);
        }
        setImageMatrix(matrix);
    }

    private void scale(float factor, float x, float y) {
        float next = Math.max(1, Math.min(6, zoom * factor));
        matrix.postScale(next / zoom, next / zoom, x, y);
        zoom = next;
        clamp();
    }

    private void clamp() {
        if (getDrawable() == null) return;
        android.graphics.RectF r = new android.graphics.RectF(0, 0,
                getDrawable().getIntrinsicWidth(), getDrawable().getIntrinsicHeight());
        matrix.mapRect(r);
        float dx = r.width() <= getWidth() ? getWidth() / 2f - r.centerX()
                : r.left > 0 ? -r.left : r.right < getWidth() ? getWidth() - r.right : 0;
        float dy = r.height() <= getHeight() ? getHeight() / 2f - r.centerY()
                : r.top > 0 ? -r.top : r.bottom < getHeight() ? getHeight() - r.bottom : 0;
        matrix.postTranslate(dx, dy);
        setImageMatrix(matrix);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) pinched = false;
        if (e.getPointerCount() > 1) pinched = true;
        scaler.onTouchEvent(e);
        gestures.onTouchEvent(e);
        return true;
    }
}
