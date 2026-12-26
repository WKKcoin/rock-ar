package com.wkk.rockar;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

public class MainActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    static final int COLS = 6, ROWS = 10;
    int[][] score = new int[ROWS][COLS];
    Camera camera;
    View overlay;
    int fw, fh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        SurfaceView preview = new SurfaceView(this);
        preview.getHolder().addCallback(this);
        overlay = new Overlay(this);
        root.addView(preview);
        root.addView(overlay);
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
            camera.setPreviewDisplay(h);
            Camera.Size s = camera.getParameters().getPreviewSize();
            fw = s.width;
            fh = s.height;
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
        for (int r = 0; r < ROWS; r++) {
            for (int col = 0; col < COLS; col++) {
                int x0 = r * fw / ROWS, x1 = (r + 1) * fw / ROWS;
                int y0 = (COLS - 1 - col) * fh / COLS, y1 = (COLS - col) * fh / COLS;
                long sum = 0;
                int n = 0;
                for (int y = y0; y < y1; y += 8) {
                    for (int x = x0; x < x1 - 4; x += 8) {
                        sum += Math.abs((d[y * fw + x] & 255) - (d[y * fw + x + 4] & 255));
                        n++;
                    }
                }
                score[r][col] = n == 0 ? 0 : (int) (sum / n);
            }
        }
        overlay.invalidate();
    }

    class Overlay extends View {
        Paint p = new Paint();

        Overlay(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth() / (float) COLS, h = getHeight() / (float) ROWS;
            p.setTextSize(w / 6);
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    int s = score[r][c];
                    int color = s < 8 ? Color.CYAN : s < 18 ? Color.YELLOW : Color.RED;
                    String label = s < 8 ? "SMOOTH" : s < 18 ? "MEDIUM" : "ROUGH";
                    p.setColor(color);
                    p.setAlpha(60);
                    canvas.drawRect(c * w + 4, r * h + 4, (c + 1) * w - 4, (r + 1) * h - 4, p);
                    p.setAlpha(255);
                    canvas.drawText(label, c * w + 10, r * h + h / 2, p);
                }
            }
            p.setColor(Color.WHITE);
            p.setTextSize(w / 4);
            canvas.drawText("TEXTURE ONLY - NOT A SAFETY CHECK", 20, getHeight() - 40, p);
        }
    }
}
