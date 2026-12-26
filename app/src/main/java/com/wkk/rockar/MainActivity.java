package com.wkk.rockar;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.FrameLayout;

public class MainActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    static final int W = 90, H = 160, N = 5;
    static final String[] NAME = {"L STEP", "R STEP", "SLOPE", "GRIP", "SLIP ?"};
    static final int[] COLOR = {0xff39ff6a, 0xff39ff6a, 0xff35c8ff, 0xff35c8ff, 0xffff3355};
    static final int[][] ZONE = {{10, 95, 45, 140}, {45, 95, 80, 140}, {10, 30, 45, 65}, {45, 30, 80, 65}, {15, 65, 75, 95}};
    int[] cur = new int[W * H], prev = new int[W * H];
    int[] tx = {-1, -1, -1, -1, -1}, ty = new int[N], tex = new int[N];
    boolean[][] mask = new boolean[N][W * H];
    Camera camera;
    View overlay;
    Vision vision;
    int fw, fh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        SurfaceView preview = new SurfaceView(this);
        preview.getHolder().addCallback(this);
        overlay = new Overlay(this);
        root.addView(preview);
        root.addView(overlay);
        vision = new Vision(this);
        root.addView(vision);
        setContentView(root);
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) recreate();
    }

    public void surfaceCreated(SurfaceHolder h) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            camera = Camera.open();
            camera.setDisplayOrientation(90);
            Camera.Parameters cp = camera.getParameters();
            if (cp.getSupportedFocusModes().contains("continuous-video")) {
                cp.setFocusMode("continuous-video");
                camera.setParameters(cp);
            }
            Camera.Size s = camera.getParameters().getPreviewSize();
            fw = s.width;
            fh = s.height;
            camera.setPreviewDisplay(h);
            camera.setPreviewCallback(this);
            camera.startPreview();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) {}

    public void surfaceDestroyed(SurfaceHolder h) {
        if (camera == null) return;
        camera.setPreviewCallback(null);
        camera.stopPreview();
        camera.release();
        camera = null;
    }

    public void onPreviewFrame(byte[] d, Camera c) {
        for (int v = 0; v < H; v++)
            for (int u = 0; u < W; u++)
                cur[v * W + u] = d[((W - 1 - u) * fh / W) * fw + v * fw / H] & 255;
        for (int i = 0; i < N; i++) {
            if (tx[i] >= 0) track(i);
            if (tx[i] < 0) acquire(i);
            if (tx[i] >= 0) {
                tex[i] = contrast(tx[i], ty[i]);
                fill(i);
            }
        }
        System.arraycopy(cur, 0, prev, 0, cur.length);
        overlay.invalidate();
    }

    void track(int i) {
        int best = Integer.MAX_VALUE, bx = 0, by = 0;
        for (int dy = -7; dy <= 7; dy++)
            for (int dx = -7; dx <= 7; dx++) {
                int x = tx[i] + dx, y = ty[i] + dy;
                if (x < 8 || y < 8 || x >= W - 8 || y >= H - 8) continue;
                int sum = 0;
                for (int j = -5; j <= 5; j++)
                    for (int k = -5; k <= 5; k++)
                        sum += Math.abs(cur[(y + j) * W + x + k] - prev[(ty[i] + j) * W + tx[i] + k]);
                if (sum < best) {
                    best = sum;
                    bx = x;
                    by = y;
                }
            }
        if (best > 121 * 25 || bx < 9 || bx > W - 10 || by < 14 || by > H - 14) {
            tx[i] = -1;
        } else {
            tx[i] = bx;
            ty[i] = by;
        }
    }

    void acquire(int i) {
        int best = 3;
        for (int y = ZONE[i][1]; y < ZONE[i][3]; y += 3)
            for (int x = ZONE[i][0]; x < ZONE[i][2]; x += 3) {
                int s = contrast(x, y);
                if (s > best) {
                    best = s;
                    tx[i] = x;
                    ty[i] = y;
                }
            }
    }

    int contrast(int x, int y) {
        int sum = 0;
        for (int j = -5; j <= 5; j++)
            for (int k = -5; k <= 5; k++)
                sum += Math.abs(cur[(y + j) * W + x + k] - cur[(y + j) * W + x + k + 1]);
        return sum / 121;
    }

    void fill(int i) {
        boolean[] m = mask[i];
        java.util.Arrays.fill(m, false);
        int[] stack = new int[W * H];
        int top = 0, start = ty[i] * W + tx[i], seed = cur[start];
        stack[top++] = start;
        m[start] = true;
        while (top > 0) {
            int p = stack[--top];
            int[] next = {p - 1, p + 1, p - W, p + W};
            for (int q : next) {
                if (q < 0 || q >= W * H || m[q]) continue;
                if (Math.abs(q % W - tx[i]) > 8 || Math.abs(q / W - ty[i]) > 10) continue;
                if (Math.abs(cur[q] - seed) > 28) continue;
                m[q] = true;
                stack[top++] = q;
            }
        }
    }

    class Overlay extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Overlay(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float sx = getWidth() / (float) W, sy = getHeight() / (float) H;
            float u = getWidth() / 100f;
            p.setTypeface(Typeface.MONOSPACE);
            for (int i = 0; i < N; i++) {
                if (tx[i] < 0) continue;
                boolean[] m = mask[i];
                p.setStyle(Paint.Style.FILL);
                p.setColor(COLOR[i]);
                for (int q = W; q < W * H - W; q++) {
                    if (!m[q]) continue;
                    boolean edge = !m[q - 1] || !m[q + 1] || !m[q - W] || !m[q + W];
                    p.setAlpha(edge ? 220 : 70);
                    float x = (q % W) * sx, y = (q / W) * sy;
                    cv.drawRect(x, y, x + sx, y + sy, p);
                }
                p.setAlpha(255);
                float x = tx[i] * sx, y = ty[i] * sy;
                if (i < 2) {
                    RectF foot = new RectF(x - 7 * u, y - 11 * u, x + 7 * u, y + 11 * u);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(u * 0.8f);
                    cv.drawRoundRect(foot, 4 * u, 4 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    p.setTextSize(9 * u);
                    cv.drawText(i == 0 ? "L" : "R", x - 2.7f * u, y + 3 * u, p);
                } else {
                    float left = i == 3 ? x + 4 * u : x - 30 * u;
                    left = Math.max(u, Math.min(left, getWidth() - 29 * u));
                    float top = y - 20 * u;
                    p.setStrokeWidth(u * 0.4f);
                    cv.drawLine(x, y, left + 14 * u, top + 11 * u, p);
                    cv.drawCircle(x, y, u, p);
                    p.setColor(0xcc06121c);
                    cv.drawRect(left, top, left + 28 * u, top + 11 * u, p);
                    p.setColor(COLOR[i]);
                    p.setStyle(Paint.Style.STROKE);
                    cv.drawRect(left, top, left + 28 * u, top + 11 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    p.setTextSize(4 * u);
                    cv.drawText(NAME[i], left + 2 * u, top + 4.5f * u, p);
                    p.setTextSize(3 * u);
                    cv.drawText("TEXTURE " + tex[i], left + 2 * u, top + 9 * u, p);
                }
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            p.setTextSize(3.5f * u);
            cv.drawText("DEMO EFFECT - NOT A SAFETY CHECK", 3 * u, getHeight() - 5 * u, p);
        }
    }
}
