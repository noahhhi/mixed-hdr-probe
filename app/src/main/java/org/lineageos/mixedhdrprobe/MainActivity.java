/*
 * Copyright 2026 Mixed HDR Probe contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.mixedhdrprobe;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.pm.ActivityInfo;
import android.content.res.AssetFileDescriptor;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Gainmap;
import android.graphics.ImageDecoder;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.util.Rational;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;

/**
 * Reproducible mixed SDR/HDR test surface for Pixel display bring-up.
 *
 * <p>The white labels and checker patches are SDR. The JPEG/R ImageView and HDR10 video surface
 * are HDR. Logcat tag {@value #TAG} records decoder and PiP state for automated verification.</p>
 */
public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static final String TAG = "MixedHdrProbe";
    private static final Rational VIDEO_ASPECT = new Rational(16, 9);

    private TextView mStatus;
    private ImageView mImage;
    private FrameLayout mVideoFrame;
    private SurfaceView mVideoSurface;
    private TextView mVideoLabel;
    private LinearLayout mControls;
    private Button mVisualAbToggle;
    private MediaPlayer mPlayer;
    private Bitmap mUltraHdrBitmap;
    private boolean mSurfaceReady;
    private boolean mAutoPip;
    private boolean mVisualAbMode;
    private boolean mVisualAbHdr;
    private boolean mHeadroomPulseMode;
    private boolean mOpticalPatternMode;
    private boolean mOpticalPatchMode;
    private int mOpticalExitDelayMs;
    private String mMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mAutoPip = getIntent().getBooleanExtra("auto_pip", false);
        mMode = getIntent().getStringExtra("mode");
        mVisualAbMode = "visual_ab".equals(mMode);
        mHeadroomPulseMode = "headroom_pulse".equals(mMode);
        mOpticalPatternMode = mMode != null && mMode.startsWith("optical_");
        mOpticalPatchMode = "optical_patch".equals(mMode);
        mOpticalExitDelayMs = Math.max(0,
                getIntent().getIntExtra("optical_exit_ms", 0));

        // Ultra HDR gain maps are expanded by the UI renderer only when the window requests
        // HDR. Wide-color-gamut mode alone keeps the ImageView surface in Display P3 SDR.
        getWindow().setColorMode(mVisualAbMode || mOpticalPatternMode || mOpticalPatchMode
                ? ActivityInfo.COLOR_MODE_DEFAULT : ActivityInfo.COLOR_MODE_HDR);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Log.i(TAG, "WINDOW requestedColorMode=" + getWindow().getColorMode());

        if (mOpticalPatchMode) {
            setContentView(createOpticalPatchView());
            return;
        } else if (mOpticalPatternMode) {
            setContentView(createOpticalPatternView());
            return;
        }

        setContentView(createContentView());
        loadUltraHdrImage();

        applyNormalModeVisibility();
        if (mHeadroomPulseMode) {
            scheduleHeadroomPulse();
        }
    }

    private View createOpticalPatternView() {
        View pattern = new View(this);
        int color;
        if ("optical_white".equals(mMode)) {
            color = Color.WHITE;
        } else if ("optical_gray".equals(mMode)) {
            color = Color.rgb(128, 128, 128);
        } else {
            color = Color.BLACK;
        }
        pattern.setBackgroundColor(color);
        Log.i(TAG, "OPTICAL_PATTERN mode=" + mMode + " color=" + color);
        return pattern;
    }

    /**
     * Builds a burn-in-conscious external optical target. The small video surface is the only
     * HDR layer; the centered gray square remains an SDR layer before and after the video exits.
     */
    private View createOpticalPatchView() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        mVideoSurface = new SurfaceView(this);
        mVideoSurface.getHolder().addCallback(this);
        FrameLayout.LayoutParams videoParams = new FrameLayout.LayoutParams(
                dp(144), dp(81), Gravity.TOP | Gravity.START);
        videoParams.setMargins(dp(12), dp(12), 0, 0);
        root.addView(mVideoSurface, videoParams);

        View sdrPatch = new View(this);
        sdrPatch.setBackgroundColor(Color.rgb(96, 96, 96));
        root.addView(sdrPatch, new FrameLayout.LayoutParams(
                dp(96), dp(96), Gravity.CENTER));

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        Log.i(TAG, "OPTICAL_PATCH ready video=144x81dp sdr=96x96dp"
                + " autoExitMs=" + mOpticalExitDelayMs);
        return root;
    }

    private View createContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(24, 24, 24));

        mStatus = new TextView(this);
        mStatus.setText("Loading JPEG/R and HDR10 probes…");
        mStatus.setTextColor(Color.BLACK);
        mStatus.setTextSize(15);
        mStatus.setGravity(Gravity.CENTER_VERTICAL);
        mStatus.setPadding(dp(16), dp(10), dp(16), dp(10));
        mStatus.setBackgroundColor(Color.WHITE);
        root.addView(mStatus, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mImage = new ImageView(this);
        mImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(mImage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        mVideoFrame = new FrameLayout(this);
        mVideoSurface = new SurfaceView(this);
        mVideoSurface.getHolder().addCallback(this);
        mVideoFrame.addView(mVideoSurface, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mVideoLabel = new TextView(this);
        mVideoLabel.setText("SDR WHITE PATCH · HDR10 VIDEO BELOW/BEHIND");
        mVideoLabel.setTextColor(Color.BLACK);
        mVideoLabel.setBackgroundColor(Color.WHITE);
        mVideoLabel.setPadding(dp(8), dp(4), dp(8), dp(4));
        FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        labelParams.setMargins(dp(8), dp(8), dp(8), dp(8));
        mVideoFrame.addView(mVideoLabel, labelParams);

        LinearLayout.LayoutParams videoParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.72f);
        root.addView(mVideoFrame, videoParams);

        mControls = new LinearLayout(this);
        mControls.setOrientation(LinearLayout.HORIZONTAL);
        mControls.setGravity(Gravity.CENTER);

        if (mVisualAbMode) {
            mVisualAbToggle = new Button(this);
            mVisualAbToggle.setOnClickListener(v -> applyVisualAbState(!mVisualAbHdr));
            mControls.addView(mVisualAbToggle);
        } else {
            Button pip = new Button(this);
            pip.setText("Enter HDR PiP");
            pip.setOnClickListener(v -> enterHdrPip());
            mControls.addView(pip);

            Button restart = new Button(this);
            restart.setText("Restart video");
            restart.setOnClickListener(v -> startVideo());
            mControls.addView(restart);
        }
        root.addView(mControls, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return root;
    }

    private void loadUltraHdrImage() {
        try {
            Bitmap bitmap = ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(getResources(), R.raw.ultrahdr_sample));
            mUltraHdrBitmap = bitmap;
            mImage.setImageBitmap(bitmap);
            String colorSpace = bitmap.getColorSpace() == null
                    ? "null" : bitmap.getColorSpace().getName();
            String gainmapRange = "";
            if (bitmap.hasGainmap()) {
                Gainmap gainmap = bitmap.getGainmap();
                gainmapRange = " · hdrTransition="
                        + gainmap.getMinDisplayRatioForHdrTransition()
                        + " · fullHdr=" + gainmap.getDisplayRatioForFullHdr();
            }
            String result = "JPEG/R hasGainmap=" + bitmap.hasGainmap()
                    + " · " + bitmap.getWidth() + "×" + bitmap.getHeight()
                    + " · " + colorSpace + gainmapRange;
            setStatus(result);
            Log.i(TAG, "ULTRAHDR " + result);
            if (!bitmap.hasGainmap()) {
                Log.e(TAG, "FAIL: bundled JPEG/R decoded without a gain map");
            }
        } catch (IOException | RuntimeException e) {
            setStatus("JPEG/R decode FAILED: " + e);
            Log.e(TAG, "FAIL: JPEG/R decode", e);
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        mSurfaceReady = true;
        startVideo();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        Log.i(TAG, "VIDEO surface=" + width + "x" + height + " format=" + format);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        mSurfaceReady = false;
        releasePlayer();
    }

    private void startVideo() {
        if (!mSurfaceReady) return;
        releasePlayer();
        try {
            AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.hdr10_sample);
            MediaPlayer player = new MediaPlayer();
            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            player.setSurface(mVideoSurface.getHolder().getSurface());
            player.setLooping(true);
            player.setOnVideoSizeChangedListener((mp, width, height) ->
                    Log.i(TAG, "VIDEO size=" + width + "x" + height));
            player.setOnInfoListener((mp, what, extra) -> {
                Log.i(TAG, "VIDEO info=" + what + " extra=" + extra);
                return false;
            });
            player.setOnErrorListener((mp, what, extra) -> {
                Log.e(TAG, "FAIL: VIDEO error=" + what + " extra=" + extra);
                return false;
            });
            player.setOnPreparedListener(mp -> {
                mp.start();
                Log.i(TAG, "VIDEO prepared durationMs=" + mp.getDuration());
                if (mOpticalPatchMode) {
                    Log.i(TAG, "OPTICAL_PATCH state=HDR");
                    if (mOpticalExitDelayMs > 0) {
                        mVideoSurface.postDelayed(
                                this::exitHdrForOpticalPatch, mOpticalExitDelayMs);
                    }
                } else if (mAutoPip) {
                    mVideoSurface.postDelayed(this::enterHdrPip, 1000);
                }
            });
            mPlayer = player;
            player.prepareAsync();
        } catch (IOException | RuntimeException e) {
            setStatus("HDR10 playback FAILED: " + e);
            Log.e(TAG, "FAIL: HDR10 playback setup", e);
        }
    }

    private void enterHdrPip() {
        PictureInPictureParams params = new PictureInPictureParams.Builder()
                .setAspectRatio(VIDEO_ASPECT)
                .setSeamlessResizeEnabled(true)
                .build();
        boolean accepted = enterPictureInPictureMode(params);
        Log.i(TAG, "PIP requested accepted=" + accepted);
    }

    private void exitHdrForOpticalPatch() {
        if (!mOpticalPatchMode) return;
        releasePlayer();
        mVideoSurface.setVisibility(View.GONE);
        getWindow().setColorMode(ActivityInfo.COLOR_MODE_DEFAULT);
        Log.i(TAG, "OPTICAL_PATCH state=SDR requestedColorMode="
                + getWindow().getColorMode());
    }

    @Override
    public void onPictureInPictureModeChanged(
            boolean inPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig);
        if (inPictureInPictureMode) {
            // Keep the PiP surface purely HDR; the launcher behind it supplies the SDR content.
            mStatus.setVisibility(View.GONE);
            mImage.setVisibility(View.GONE);
            mVideoLabel.setVisibility(View.GONE);
            mControls.setVisibility(View.GONE);
            mVideoFrame.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            mVideoLabel.setVisibility(View.VISIBLE);
            mControls.setVisibility(View.VISIBLE);
            mVideoFrame.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.72f));
            applyNormalModeVisibility();
        }
        Log.i(TAG, "PIP changed active=" + inPictureInPictureMode);
    }

    private void applyNormalModeVisibility() {
        mStatus.setVisibility(View.VISIBLE);
        if (mVisualAbMode) {
            mImage.setVisibility(View.VISIBLE);
            mVideoFrame.setVisibility(View.GONE);
            mControls.setVisibility(View.VISIBLE);
            applyVisualAbState(false);
            return;
        }
        mImage.setVisibility("video".equals(mMode) ? View.GONE : View.VISIBLE);
        mVideoFrame.setVisibility(
                "image".equals(mMode) || mHeadroomPulseMode ? View.GONE : View.VISIBLE);
    }

    private void scheduleHeadroomPulse() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Log.w(TAG, "HEADROOM unsupported below API 35");
            return;
        }
        getWindow().setDesiredHdrHeadroom(5.0f);
        Log.i(TAG, "HEADROOM baseline=5.0");
        mImage.postDelayed(() -> {
            getWindow().setDesiredHdrHeadroom(1.0f);
            Log.i(TAG, "HEADROOM pulse=1.0");
            mImage.postDelayed(() -> {
                getWindow().setDesiredHdrHeadroom(5.0f);
                Log.i(TAG, "HEADROOM restored=5.0");
            }, 220);
        }, 3000);
    }

    private void applyVisualAbState(boolean hdr) {
        mVisualAbHdr = hdr;
        if (hdr) {
            getWindow().setColorMode(ActivityInfo.COLOR_MODE_HDR);
            mImage.setBackgroundColor(Color.BLACK);
            mImage.setImageBitmap(mUltraHdrBitmap);
            setStatus("ULTRA HDR · gain-map expansion enabled");
            mVisualAbToggle.setText("Show SDR reference");
        } else {
            getWindow().setColorMode(ActivityInfo.COLOR_MODE_DEFAULT);
            mImage.setImageDrawable(null);
            mImage.setBackgroundColor(Color.rgb(128, 128, 128));
            setStatus("SDR REFERENCE · uniform 50% gray");
            mVisualAbToggle.setText("Show Ultra HDR");
        }
        Log.i(TAG, "VISUAL_AB state=" + (hdr ? "HDR" : "SDR")
                + " requestedColorMode=" + getWindow().getColorMode());
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    private void releasePlayer() {
        MediaPlayer player = mPlayer;
        mPlayer = null;
        if (player != null) {
            player.reset();
            player.release();
        }
    }

    private void setStatus(String message) {
        if (mStatus != null) {
            mStatus.setText(message);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
