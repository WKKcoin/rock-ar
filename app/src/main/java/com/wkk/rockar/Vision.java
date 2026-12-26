package com.wkk.rockar;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.Detection;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector;
import java.util.*;

class Vision extends View {
    static final int W = 240, H = 426;
    ObjectDetector det;
    volatile boolean busy;
    List<Detection> found = new ArrayList<>();
    RectF person;
    float vx, vy;
    long seen;
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Vision(Context c) {
        super(c);
        det = ObjectDetector.createFromOptions(c, ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("model.tflite").build())
                .setMaxResults(5).setScoreThreshold(0.4f).build());
    }

    void frame(byte[] d, int fw, int fh) {
        if (busy) return;
        busy = true;
        int[] px = new int[W * H];
        for (int v = 0; v < H; v++)
            for (int u = 0; u < W; u++) {
                int x = v * fw / H, y = (W - 1 - u) * fh / W;
                int uv = fw * fh + (y / 2) * fw + (x & ~1);
                int l = d[y * fw + x] & 255, cr = (d[uv] & 255) - 128, cb = (d[uv + 1] & 255) - 128;
                px[v * W + u] = Color.rgb(clamp(l + 1.4f * cr), clamp(l - 0.34f * cb - 0.71f * cr), clamp(l + 1.77f * cb));
            }
        new Thread(() -> {
            Bitmap b = Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888);
            List<Detection> r = det.detect(new BitmapImageBuilder(b).build()).detections();
            post(() -> {
                update(r);
                busy = false;
            });
        }).start();
    }

    static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : (int) v;
    }

    void update(List<Detection> r) {
        found = r;
        for (Detection d : r) {
            if (!d.categories().get(0).categoryName().equals("person")) continue;
            RectF box = d.boundingBox();
            long now = SystemClock.uptimeMillis();
            float dt = (now - seen) / 1000f;
            if (person != null && dt > 0 && dt < 1) {
                vx = vx * 0.5f + (box.centerX() - person.centerX()) / dt * 0.5f;
                vy = vy * 0.5f + (box.centerY() - person.centerY()) / dt * 0.5f;
            } else {
                vx = 0;
                vy = 0;
            }
            person = new RectF(box);
            seen = now;
            break;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float sx = getWidth() / (float) W, sy = getHeight() / (float) H, u = getWidth() / 100f;
        p.setTextSize(4 * u);
        boolean hasPerson = false;
        for (Detection d : found) {
            String name = d.categories().get(0).categoryName();
            boolean isPerson = name.equals("person");
            hasPerson |= isPerson;
            RectF b = d.boundingBox();
            RectF s = new RectF(b.left * sx, b.top * sy, b.right * sx, b.bottom * sy);
            p.setColor(isPerson ? 0xffff3355 : 0xff35c8ff);
            if (isPerson) {
                p.setStyle(Paint.Style.FILL);
                p.setAlpha(60);
                cv.drawRect(s, p);
                p.setAlpha(255);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.7f);
            cv.drawRect(s, p);
            p.setStyle(Paint.Style.FILL);
            cv.drawText(name, s.left, s.top - u, p);
        }
        float age = (SystemClock.uptimeMillis() - seen) / 1000f;
        if (hasPerson || person == null || age > 4) return;
        float t = Math.min(age, 1.5f);
        float cx = (person.centerX() + vx * t) * sx, cy = (person.centerY() + vy * t) * sy;
        cx = Math.max(0, Math.min(getWidth(), cx));
        cy = Math.max(0, Math.min(getHeight(), cy));
        float hw = person.width() * sx / 2, hh = person.height() * sy / 2;
        p.setColor(0xffffc400);
        p.setAlpha((int) (255 * (1 - age / 4)));
        p.setStyle(Paint.Style.STROKE);
        p.setPathEffect(new DashPathEffect(new float[]{3 * u, 2 * u}, 0));
        cv.drawRect(cx - hw, cy - hh, cx + hw, cy + hh, p);
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
        cv.drawText("PREDICTED (guess)", cx - hw, cy - hh - u, p);
    }
}
