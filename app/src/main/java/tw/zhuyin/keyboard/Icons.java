package tw.zhuyin.keyboard;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Vector icons drawn with Canvas so no image assets are needed. */
final class Icons {
    private Icons() {}

    private static final Path path = new Path();
    private static final RectF rect = new RectF();

    /**
     * Draws icon centred at (cx, cy) inside a square of side s.
     * @param state for shift: 0 off, 1 on, 2 caps lock
     */
    static void draw(Canvas c, int icon, float cx, float cy, float s, int color, int bg, int state,
                     Paint p) {
        float l = cx - s / 2, t = cy - s / 2;
        p.setColor(color);
        p.setStrokeWidth(Math.max(2f, s * 0.075f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        switch (icon) {
            case Key.I_SHIFT: {
                path.moveTo(l + s * 0.50f, t + s * 0.10f);
                path.lineTo(l + s * 0.92f, t + s * 0.52f);
                path.lineTo(l + s * 0.70f, t + s * 0.52f);
                path.lineTo(l + s * 0.70f, t + s * (state == 2 ? 0.72f : 0.86f));
                path.lineTo(l + s * 0.30f, t + s * (state == 2 ? 0.72f : 0.86f));
                path.lineTo(l + s * 0.30f, t + s * 0.52f);
                path.lineTo(l + s * 0.08f, t + s * 0.52f);
                path.close();
                p.setStyle(state > 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
                c.drawPath(path, p);
                if (state == 2) {
                    p.setStyle(Paint.Style.FILL_AND_STROKE);
                    c.drawRect(l + s * 0.30f, t + s * 0.82f, l + s * 0.70f, t + s * 0.90f, p);
                }
                break;
            }
            case Key.I_DELETE: {
                path.moveTo(l + s * 0.04f, t + s * 0.50f);
                path.lineTo(l + s * 0.30f, t + s * 0.18f);
                path.lineTo(l + s * 0.94f, t + s * 0.18f);
                path.lineTo(l + s * 0.94f, t + s * 0.82f);
                path.lineTo(l + s * 0.30f, t + s * 0.82f);
                path.close();
                p.setStyle(Paint.Style.STROKE);
                c.drawPath(path, p);
                c.drawLine(l + s * 0.46f, t + s * 0.35f, l + s * 0.74f, t + s * 0.65f, p);
                c.drawLine(l + s * 0.74f, t + s * 0.35f, l + s * 0.46f, t + s * 0.65f, p);
                break;
            }
            case Key.I_EMOJI: {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, s * 0.45f, p);
                p.setColor(bg);
                c.drawCircle(cx - s * 0.15f, cy - s * 0.12f, s * 0.06f, p);
                c.drawCircle(cx + s * 0.15f, cy - s * 0.12f, s * 0.06f, p);
                rect.set(cx - s * 0.26f, cy - s * 0.08f, cx + s * 0.26f, cy + s * 0.30f);
                path.arcTo(rect, 0, 180);
                path.close();
                c.drawPath(path, p);
                break;
            }
            case Key.I_GLOBE: {
                p.setStyle(Paint.Style.STROKE);
                float r = s * 0.44f;
                c.drawCircle(cx, cy, r, p);
                rect.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r);
                c.drawOval(rect, p);
                c.drawLine(cx, cy - r, cx, cy + r, p);
                c.drawLine(cx - r, cy, cx + r, cy, p);
                c.drawLine(cx - r * 0.86f, cy - r * 0.5f, cx + r * 0.86f, cy - r * 0.5f, p);
                c.drawLine(cx - r * 0.86f, cy + r * 0.5f, cx + r * 0.86f, cy + r * 0.5f, p);
                break;
            }
            case Key.I_MIC: {
                p.setStyle(Paint.Style.STROKE);
                rect.set(l + s * 0.36f, t + s * 0.04f, l + s * 0.64f, t + s * 0.58f);
                c.drawRoundRect(rect, s * 0.14f, s * 0.14f, p);
                rect.set(l + s * 0.22f, t + s * 0.22f, l + s * 0.78f, t + s * 0.74f);
                c.drawArc(rect, 0, 180, false, p);
                c.drawLine(cx, t + s * 0.74f, cx, t + s * 0.92f, p);
                c.drawLine(l + s * 0.32f, t + s * 0.94f, l + s * 0.68f, t + s * 0.94f, p);
                break;
            }
            case Key.I_RETURN: {
                p.setStyle(Paint.Style.STROKE);
                path.moveTo(l + s * 0.84f, t + s * 0.20f);
                path.lineTo(l + s * 0.84f, t + s * 0.62f);
                path.lineTo(l + s * 0.16f, t + s * 0.62f);
                c.drawPath(path, p);
                c.drawLine(l + s * 0.16f, t + s * 0.62f, l + s * 0.36f, t + s * 0.42f, p);
                c.drawLine(l + s * 0.16f, t + s * 0.62f, l + s * 0.36f, t + s * 0.82f, p);
                break;
            }
            case Key.I_SEARCH: {
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(l + s * 0.43f, t + s * 0.43f, s * 0.28f, p);
                c.drawLine(l + s * 0.64f, t + s * 0.64f, l + s * 0.88f, t + s * 0.88f, p);
                break;
            }
            default:
                break;
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Small chevron used by the candidate bar's expand button. */
    static void chevron(Canvas c, float cx, float cy, float s, boolean up, int color, Paint p) {
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, s * 0.1f));
        p.setStrokeCap(Paint.Cap.ROUND);
        float d = up ? -1 : 1;
        c.drawLine(cx - s * 0.4f, cy - d * s * 0.2f, cx, cy + d * s * 0.2f, p);
        c.drawLine(cx, cy + d * s * 0.2f, cx + s * 0.4f, cy - d * s * 0.2f, p);
        p.setStyle(Paint.Style.FILL);
    }
}
