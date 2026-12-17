package com.mygallery.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Shows the picture being edited, with the crop box or finger drawing on top. */
class EditView extends View {
    static class Stroke {
        final Path path = new Path();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    static class Label {
        String text;
        float x, y; // centre, in picture pixels
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        android.graphics.RectF bounds() {
            String[] lines = text.split("\n");
            float w = 0, h = paint.getTextSize() * 1.2f * lines.length;
            for (String s : lines) w = Math.max(w, paint.measureText(s));
            return new android.graphics.RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
        }

        void draw(Canvas c) {
            float size = paint.getTextSize(), line = bounds().top + size;
            paint.setShadowLayer(size / 12, 0, size / 24, 0x99000000);
            for (String s : text.split("\n")) {
                c.drawText(s, x, line, paint);
                line += size * 1.2f;
            }
        }
    }

    final List<Label> texts = new ArrayList<Label>();
    Label selected;
    boolean typing;
    private Label dragging;

    void addText(String s) {
        Label l = new Label();
        l.text = s;
        l.x = picture.getWidth() / 2f;
        l.y = picture.getHeight() / 2f;
        l.paint.setTextAlign(Paint.Align.CENTER);
        l.paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        l.paint.setTextSize(Math.max(12, Math.min(picture.getWidth(), picture.getHeight()) / 12f));
        l.paint.setColor(penColor);
        texts.add(l);
        selected = l;
        invalidate();
    }

    Bitmap picture;
    final Paint picturePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    final List<Stroke> strokes = new ArrayList<Stroke>();
    float[] crop; // null when not cropping
    float ratio;
    boolean drawing;
    int penColor = 0xFFFF3B30;
    float penDp = 6;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float scale = 1, left, top, lastX, lastY;
    private int handle;
    private Stroke current;

    EditView(Context c) { super(c); }

    void setColors(android.graphics.ColorMatrix m) {
        picturePaint.setColorFilter(new ColorMatrixColorFilter(m));
        invalidate();
    }

    private void layoutPicture() {
        float pad = Ui.dp(getContext(), 20);
        scale = Math.min((getWidth() - 2 * pad) / picture.getWidth(), (getHeight() - 2 * pad) / picture.getHeight());
        left = (getWidth() - picture.getWidth() * scale) / 2;
        top = (getHeight() - picture.getHeight() * scale) / 2;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (picture == null) return;
        layoutPicture();
        canvas.save();
        canvas.translate(left, top);
        canvas.scale(scale, scale);
        canvas.drawBitmap(picture, 0, 0, picturePaint);
        canvas.clipRect(0, 0, picture.getWidth(), picture.getHeight());
        for (Stroke s : strokes) {
            // Preview strokes with the same colours they will have once saved.
            s.paint.setColorFilter(picturePaint.getColorFilter());
            canvas.drawPath(s.path, s.paint);
            s.paint.setColorFilter(null);
        }
        for (Label l : texts) {
            l.paint.setColorFilter(picturePaint.getColorFilter());
            l.draw(canvas);
            l.paint.setColorFilter(null);
        }
        if (typing && selected != null) {
            line.setStyle(Paint.Style.STROKE);
            line.setColor(Color.WHITE);
            line.setStrokeWidth(Ui.dp(getContext(), 1) / scale);
            canvas.drawRect(selected.bounds(), line);
        }
        canvas.restore();
        if (crop == null) return;

        float l = left + crop[0] * scale, t = top + crop[1] * scale;
        float r = left + crop[2] * scale, b = top + crop[3] * scale;
        float right = left + picture.getWidth() * scale, bottom = top + picture.getHeight() * scale;
        line.setStyle(Paint.Style.FILL);
        line.setColor(0xAA000000);
        canvas.drawRect(left, top, right, t, line);
        canvas.drawRect(left, b, right, bottom, line);
        canvas.drawRect(left, t, l, b, line);
        canvas.drawRect(r, t, right, b, line);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(Color.WHITE);
        line.setStrokeWidth(Ui.dp(getContext(), 1));
        canvas.drawRect(l, t, r, b, line);
        for (int i = 1; i < 3; i++) {
            float x = l + (r - l) * i / 3, y = t + (b - t) * i / 3;
            canvas.drawLine(x, t, x, b, line);
            canvas.drawLine(l, y, r, y, line);
        }
        line.setStyle(Paint.Style.FILL);
        float dot = Ui.dp(getContext(), 8);
        canvas.drawCircle(l, t, dot, line);
        canvas.drawCircle(r, t, dot, line);
        canvas.drawCircle(l, b, dot, line);
        canvas.drawCircle(r, b, dot, line);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (picture == null) return false;
        layoutPicture();
        float x = (e.getX() - left) / scale, y = (e.getY() - top) / scale;
        int action = e.getActionMasked();
        if (crop != null) {
            if (action == MotionEvent.ACTION_DOWN) handle = hit(x, y);
            else if (action == MotionEvent.ACTION_MOVE && handle != 0) {
                CropMath.drag(crop, handle, x - lastX, y - lastY, picture.getWidth(), picture.getHeight(),
                        ratio, Math.min(Ui.dp(getContext(), 48) / scale,
                                Math.min(picture.getWidth(), picture.getHeight()) / 2f));
                invalidate();
            }
            lastX = x;
            lastY = y;
        } else if (typing) {
            if (action == MotionEvent.ACTION_DOWN) {
                dragging = null;
                for (Label l : texts) if (l.bounds().contains(x, y)) dragging = l;
                if (dragging != null) selected = dragging;
            } else if (action == MotionEvent.ACTION_MOVE && dragging != null) {
                dragging.x = Math.max(0, Math.min(picture.getWidth(), dragging.x + x - lastX));
                dragging.y = Math.max(0, Math.min(picture.getHeight(), dragging.y + y - lastY));
            }
            lastX = x;
            lastY = y;
            invalidate();
        } else if (drawing) {
            if (action == MotionEvent.ACTION_DOWN) {
                current = new Stroke();
                current.paint.setStyle(Paint.Style.STROKE);
                current.paint.setStrokeCap(Paint.Cap.ROUND);
                current.paint.setStrokeJoin(Paint.Join.ROUND);
                current.paint.setColor(penColor);
                current.paint.setStrokeWidth(Ui.dp(getContext(), 1) * penDp / scale);
                current.path.moveTo(x, y);
                current.path.lineTo(x + 0.1f, y); // so a single tap leaves a dot
                strokes.add(current);
            } else if (action == MotionEvent.ACTION_MOVE && current != null) {
                current.path.lineTo(x, y);
            }
            invalidate();
        }
        return true;
    }

    private int hit(float x, float y) {
        float near = Ui.dp(getContext(), 32) / scale;
        int h = 0;
        if (y > crop[1] - near && y < crop[3] + near) {
            float dl = Math.abs(x - crop[0]), dr = Math.abs(x - crop[2]);
            if (dl < near && dl <= dr) h |= CropMath.LEFT;
            else if (dr < near) h |= CropMath.RIGHT;
        }
        if (x > crop[0] - near && x < crop[2] + near) {
            float dt = Math.abs(y - crop[1]), db = Math.abs(y - crop[3]);
            if (dt < near && dt <= db) h |= CropMath.TOP;
            else if (db < near) h |= CropMath.BOTTOM;
        }
        if (h == 0 && x > crop[0] && x < crop[2] && y > crop[1] && y < crop[3]) h = CropMath.MOVE;
        return h;
    }
}
