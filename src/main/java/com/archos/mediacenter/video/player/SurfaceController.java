
// Copyright 2017 Archos SA
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediacenter.video.player;

import com.archos.mediacenter.video.R;

import com.archos.medialib.IMediaPlayer;

import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SurfaceController {

    private static final Logger log = LoggerFactory.getLogger(SurfaceController.class);

    private boolean mEffectEnable = false;

    public void setAlpha(float i) {
        mView.setAlpha(i);
    }

    public class VideoFormat {
        public static final int ORIGINAL = 0;
        // "Fullscreen": fills the screen keeping the aspect ratio, one axis cropped (no stretch).
        // Values are stored in the preferences and per-video entries: never renumber them.
        public static final int FILL = 1;
        // "Stretched": the picture is forced to the screen box, distorted.
        public static final int STRETCH = 2;
        public static final int FORCE43 = 3;
        public static final int FORCE169 = 4;
        public static final int FORCE185 = 5;
        public static final int FORCE239 = 6;
        public static final int AUTO = 7;

        public static final double VIDEO_FORMAT_AUTO_THRES = 0.7;

        private final int[] mode = {ORIGINAL, FILL, STRETCH, FORCE43, FORCE169, FORCE185, FORCE239, AUTO};
        private final int max;
        private int idx;
        public VideoFormat(int max) {
            this.max = max;
            this.idx = 0;
        }

        private int getFmt() {
            return mode[idx];
        }
        private void setFmt(int fmt) {
            for (int i = 0; i < max; ++i) {
                if (mode[i] == fmt) {
                    idx = i;
                    return;
                }
            }
            idx = 0;
        }
        private int switchFmt() {
            idx = (idx + 1) % max;
            return mode[idx];
        }

        private int getNextFmt() {
            return mode[(idx + 1) % max];
        }
        public int getMax(){
            return max;
        }
    }
    public interface Listener {
        void onSwitchVideoFormat(int fmt, int autoFmt);
        // Any zoom change (pinch, dialog, reset on a new video), not the silent reset done by a
        // format change, which onSwitchVideoFormat() already reports.
        void onZoomChanged(int zoomPercent);
    }

    private View mView;
    private SurfaceView mSurfaceView = null;
    private TextureView mEffectView = null;
    private TextureView mSubtitleView = null; // NEW: The OpenGL Subtitle Layer
    private IMediaPlayer mMediaPlayer = null;
    private SurfaceController.Listener mSurfaceListener;
    private int mLcdWidth = 0;
    private int mLcdHeight = 0;
    private boolean mHdmiPlugged = false;
    private int mHdmiWidth = 0;
    private int mHdmiHeight = 0;
    private int mVideoWidth = 0;
    private int mVideoHeight = 0;
    private double mVideoAspect = 1.0f;
    private VideoFormat mVideoFormat = new VideoFormat(7);
    private VideoFormat mAutoVideoFormat = new VideoFormat(8);
    public static final int ZOOM_MIN_PERCENT = 50;
    public static final int ZOOM_MAX_PERCENT = 200;
    public static final int ZOOM_DEFAULT_PERCENT = 100;
    private int mZoomPercent = ZOOM_DEFAULT_PERCENT;
    private int mStretchWidthPercent = ZOOM_DEFAULT_PERCENT;
    private int mStretchHeightPercent = ZOOM_DEFAULT_PERCENT;
    private int mSurfaceWidth = 0;
    private int mSurfaceHeight = 0;
    public boolean willStretchY;
    private int mEffectMode = VideoEffect.getDefaultMode();
    private int mEffectType = VideoEffect.getDefaultType();

    public static final int SUBTITLE_CATEGORY_PLAIN_TEXT = 0; // SRT/VTT
    public static final int SUBTITLE_CATEGORY_ASS = 1; // embedded/external ASS/SSA
    public static final int SUBTITLE_CATEGORY_GFX = 2; // VobSub .idx/.sub, PGS

    private int mSubtitleCategory = SUBTITLE_CATEGORY_PLAIN_TEXT;
    private boolean mUseSubMargins = true;

    private int mCutoutLeft = 0;
    private int mCutoutTop = 0;
    private int mCutoutRight = 0;
    private int mCutoutBottom = 0;
    private int mMarginLeft = 0;
    private int mMarginTop = 0;
    private int mVideoBoxTop = 0;
    private int mVideoBoxLeft = 0;
    private boolean mProjectorMode;
    private int mTopCropCanvasHeight;
    private boolean mOriginalFourThree;
    private boolean mCutoutBugToasted = false;
    public boolean mFullScreenWithCutout = false;
    public boolean mCutBothSidesX = false;

    public interface VideoBoxListener {
        void onVideoBoxChanged(int x, int y, int w, int h, int topCropCanvasHeight, boolean originalFourThree);
    }
    private VideoBoxListener mVideoBoxListener;
    public void setVideoBoxListener(VideoBoxListener listener) {
        mVideoBoxListener = listener;
        if (listener != null && mSurfaceWidth > 0) {
            listener.onVideoBoxChanged(getVideoBoxLeft(), getVideoBoxTop(), mSurfaceWidth, mSurfaceHeight, mTopCropCanvasHeight, mOriginalFourThree);
        }
    }

    public SurfaceController(View rootView) {
        ViewGroup mLp = (ViewGroup)rootView;

        mEffectView = (TextureView) mLp.findViewById(R.id.gl_surface_view);
        mSurfaceView = (SurfaceView) mLp.findViewById(R.id.surface_view);
        mSubtitleView = (TextureView) mLp.findViewById(R.id.gl_subtitle_view); // NEW
        if (mSubtitleView != null) {
            mSubtitleView.setOpaque(false);
        }
        if (mEffectEnable) {
            mView = mEffectView;
            mSurfaceView.setVisibility(View.GONE);
        } else {
            mView = mSurfaceView;
            mEffectView.setVisibility(View.GONE);
        }
    }

    public void setGLSupportEnabled(boolean enable){
        if (log.isDebugEnabled()) log.debug("setGLSupportEnabled: {}", enable);
        if (mEffectEnable == enable) return;
        mView.setVisibility(View.GONE);
        if (enable) {
            mView = mEffectView;
        } else {
            mView = mSurfaceView;
        }
        mView.setVisibility(View.VISIBLE);
        mEffectEnable = enable;
        updateSurface();
    }
    synchronized public void setMediaPlayer(IMediaPlayer player) {
        mMediaPlayer = player;
        updateSurface();
    }

    public void setSurfaceCallback(SurfaceHolder.Callback callback) {
        if (mSurfaceView != null) {
            SurfaceHolder holder = mSurfaceView.getHolder();
            holder.addCallback(callback);
            if (mView == mSurfaceView && holder.getSurface().isValid())
                callback.surfaceCreated(holder);
        }
    }

    public void clearCallbacks(SurfaceHolder.Callback surface, TextureView.SurfaceTextureListener texture) {
        if (mSurfaceView != null) mSurfaceView.getHolder().removeCallback(surface);
        if (mEffectView != null && mEffectView.getSurfaceTextureListener() == texture)
            mEffectView.setSurfaceTextureListener(null);
    }

    public boolean supportOpenGLVideoEffect() {
        if (log.isDebugEnabled()) log.debug("supportOpenGLVideoEffect: {}", (mEffectView == mView) && (VideoEffect.openGLRequested(mEffectType)));
        return (mEffectView == mView) && (VideoEffect.openGLRequested(mEffectType));
    }

    public void setTextureCallback(TextureView.SurfaceTextureListener callback) {
        if (mEffectView != null) {
            mEffectView.setSurfaceTextureListener(callback);
            if (mView == mEffectView && mEffectView.isAvailable())
                callback.onSurfaceTextureAvailable(mEffectView.getSurfaceTexture(),
                        mEffectView.getWidth(), mEffectView.getHeight());
        }
    }

    public void setSubtitleTextureCallback(TextureView.SurfaceTextureListener callback) {
        if (mSubtitleView != null) {
            mSubtitleView.setSurfaceTextureListener(callback);
            if (callback != null && mSubtitleView.isAvailable()) {
                callback.onSurfaceTextureAvailable(mSubtitleView.getSurfaceTexture(),
                    mSubtitleView.getWidth(), mSubtitleView.getHeight());
            }
        }
    }

    public int getSubtitleViewWidth() { return mSubtitleView != null ? mSubtitleView.getWidth() : 0; }
    public int getSubtitleViewHeight() { return mSubtitleView != null ? mSubtitleView.getHeight() : 0; }

    public void setHdmiPlugged(boolean plugged, int hdmiWidth, int hdmiHeight) {
        if (log.isDebugEnabled()) log.debug("setHdmiPlugged: plugged={}, hdmi=({},{})", plugged, hdmiWidth, hdmiHeight);
        if (plugged != mHdmiPlugged || (plugged && (mHdmiWidth != hdmiWidth || mHdmiHeight != hdmiHeight))) {
            mHdmiPlugged = plugged;
            mHdmiWidth = hdmiWidth;
            mHdmiHeight = hdmiHeight;
            updateSurface();
        }
    }

    public void setScreenSize(int lcdWidth, int lcdHeight) {
        mLcdWidth = lcdWidth;
        mLcdHeight = lcdHeight;
        updateSurface();
    }

    public void setCutoutMetrics(int cutoutLeft, int cutoutTop, int cutoutRight, int cutoutBottom) {
        if (mCutoutLeft != cutoutLeft || mCutoutTop != cutoutTop || mCutoutRight != cutoutRight || mCutoutBottom != cutoutBottom) {
            mCutoutLeft = cutoutLeft;
            mCutoutTop = cutoutTop;
            mCutoutRight = cutoutRight;
            mCutoutBottom = cutoutBottom;
            updateSurface();
        }
    }

    public void setVideoSize(int videoWidth, int videoHeight, double aspect) {
        if (mVideoWidth != videoWidth || mVideoHeight != videoHeight || mVideoAspect != aspect) {
            mVideoWidth = videoWidth;
            mVideoHeight = videoHeight;
            mVideoAspect = aspect;
            updateSurface();
        }
    }

    public void setListener(SurfaceController.Listener listener) {
        mSurfaceListener = listener;
    }

    public void setSubtitleLayoutMode(int category, boolean useMargins) {
        if (mSubtitleCategory == category && mUseSubMargins == useMargins) return;
        mSubtitleCategory = category;
        mUseSubMargins = useMargins;
        updateSurface();
    }

    public int getMax(){
        return getVideoFormat().getMax();
    }
    public int getCurrentFormat(){
        if (log.isDebugEnabled()) log.debug("getCurrentFormat: {}", getVideoFormat().getFmt());
        return getVideoFormat().getFmt();
    }
    private VideoFormat getVideoFormat() {
        if (!mHdmiPlugged && ((mVideoWidth / (double) mVideoHeight) - (mLcdWidth / (double) mLcdHeight) > VideoFormat.VIDEO_FORMAT_AUTO_THRES)) {
            if (log.isDebugEnabled()) log.debug("getVideoFormat: return mAutoVideoFormat");
            return mAutoVideoFormat;
        } else {
            if (log.isDebugEnabled()) log.debug("getVideoFormat: return mVideoFormat");
            return mVideoFormat;
        }
    }

    public void switchVideoFormat() {
        if (log.isDebugEnabled()) log.debug("switchVideoFormat");
        if (!isPictureAdjusted()) getVideoFormat().switchFmt();
        resetZoomOnFormatChange();
        updateSurface();
        if (mSurfaceListener != null) {
            mSurfaceListener.onSwitchVideoFormat(mVideoFormat.getFmt(), mAutoVideoFormat.getFmt());
        }
    }
    public void setVideoFormat(int fmt) {
        if (log.isDebugEnabled()) log.debug("setVideoFormat fmt={}", fmt);
        getVideoFormat().setFmt(fmt);
        resetZoomOnFormatChange();
        updateSurface();
        if (mSurfaceListener != null) {
            mSurfaceListener.onSwitchVideoFormat(mVideoFormat.getFmt(), mAutoVideoFormat.getFmt());
        }
    }
    public void setVideoFormat(int fmt, int autoFmt) {
        if (log.isDebugEnabled()) log.debug("setVideoFormat fmt={}, autoFmt={}", fmt, autoFmt);
        mVideoFormat.setFmt(fmt);
        mAutoVideoFormat.setFmt(autoFmt);
        updateSurface();
    }

    public int getNextVideoFormat() {
        return getVideoFormat().getNextFmt();
    }

    public int getCurrentVideoFormat() {
        return getVideoFormat().getFmt();
    }

    public void setZoomPercent(int zoom) {
        zoom = Math.max(ZOOM_MIN_PERCENT, Math.min(ZOOM_MAX_PERCENT, zoom));
        if (zoom == mZoomPercent) return;
        if (log.isDebugEnabled()) log.debug("setZoomPercent: {} -> {}", mZoomPercent, zoom);
        mZoomPercent = zoom;
        updateSurface();
        if (mSurfaceListener != null) mSurfaceListener.onZoomChanged(mZoomPercent);
    }

    public int getZoomPercent() { return mZoomPercent; }

    public static final int ZOOM_CENTER_CROP_239_PERCENT = 135;

    public boolean isCenterCrop239() {
        return mZoomPercent == ZOOM_CENTER_CROP_239_PERCENT
                && mStretchWidthPercent == ZOOM_DEFAULT_PERCENT
                && mStretchHeightPercent == ZOOM_DEFAULT_PERCENT;
    }

    public void toggleCenterCrop239() {
        if (isCenterCrop239()) {
            resetPictureSize();
            return;
        }
        setStretchPercent(ZOOM_DEFAULT_PERCENT, ZOOM_DEFAULT_PERCENT);
        setZoomPercent(ZOOM_CENTER_CROP_239_PERCENT);
    }

    private static int clampPercent(int percent) {
        return Math.max(ZOOM_MIN_PERCENT, Math.min(ZOOM_MAX_PERCENT, percent));
    }

    public void setStretchPercent(int widthPercent, int heightPercent) {
        widthPercent = clampPercent(widthPercent);
        heightPercent = clampPercent(heightPercent);
        if (widthPercent == mStretchWidthPercent && heightPercent == mStretchHeightPercent) return;
        if (log.isDebugEnabled()) log.debug("setStretchPercent: {}x{} -> {}x{}", mStretchWidthPercent, mStretchHeightPercent, widthPercent, heightPercent);
        mStretchWidthPercent = widthPercent;
        mStretchHeightPercent = heightPercent;
        updateSurface();
        if (mSurfaceListener != null) mSurfaceListener.onZoomChanged(mZoomPercent);
    }

    public int getStretchWidthPercent() { return mStretchWidthPercent; }
    public int getStretchHeightPercent() { return mStretchHeightPercent; }

    public boolean isPictureAdjusted() {
        return mZoomPercent != ZOOM_DEFAULT_PERCENT || mStretchWidthPercent != ZOOM_DEFAULT_PERCENT
                || mStretchHeightPercent != ZOOM_DEFAULT_PERCENT;
    }

    /** Zoom and both stretches back to 100% (dialog Reset, Alt+Backspace). */
    public void resetPictureSize() {
        if (!isPictureAdjusted()) return;
        resetZoomOnFormatChange();
        updateSurface();
        if (mSurfaceListener != null) mSurfaceListener.onZoomChanged(mZoomPercent);
    }

    public void restoreVideoState(int fmt, int zoom, int stretchWidth, int stretchHeight) {
        if (log.isDebugEnabled()) log.debug("restoreVideoState: fmt={} zoom={} stretch={}x{}", fmt, zoom, stretchWidth, stretchHeight);
        mVideoFormat.setFmt(fmt);
        mAutoVideoFormat.setFmt(fmt);
        mZoomPercent = clampPercent(zoom);
        mStretchWidthPercent = clampPercent(stretchWidth);
        mStretchHeightPercent = clampPercent(stretchHeight);
        updateSurface();
        if (mSurfaceListener != null) mSurfaceListener.onZoomChanged(mZoomPercent);
    }

    private void resetZoomOnFormatChange() {
        mZoomPercent = ZOOM_DEFAULT_PERCENT;
        mStretchWidthPercent = ZOOM_DEFAULT_PERCENT;
        mStretchHeightPercent = ZOOM_DEFAULT_PERCENT;
    }

    public void setEffectMode(int mode) {
        mEffectMode = mode;
        updateSurface();
    }

    public void setEffectType(int type) {
        mEffectType = type;
        updateSurface();
    }

    public void setProjectorMode(boolean projectorMode) {
        if (mProjectorMode == projectorMode) return;
        mProjectorMode = projectorMode;
        int gravity = projectorMode ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.CENTER;
        setSurfaceGravity(mSurfaceView, gravity);
        setSurfaceGravity(mEffectView, gravity);
        if (mSubtitleView != null) setSurfaceGravity(mSubtitleView, gravity);
        updateSurface();
    }

    private static void setSurfaceGravity(View view, int gravity) {
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
        params.gravity = gravity;
        view.setLayoutParams(params);
    }

    synchronized public void updateSurface() {
        if (log.isDebugEnabled()) log.debug("updateSurface");
        if (mMediaPlayer == null) {
            log.warn("updateSurface: mMediaPlayer is null!");
            return;
        }
        int fmt = getVideoFormat().getFmt();
        SurfaceGeometry.Display display = new SurfaceGeometry.Display(mLcdWidth, mLcdHeight,
                mCutoutLeft, mCutoutTop, mCutoutRight, mCutoutBottom, mFullScreenWithCutout,
                mCutBothSidesX, mHdmiPlugged, mHdmiWidth, mHdmiHeight);
        SurfaceGeometry.Picture picture = new SurfaceGeometry.Picture(mVideoWidth, mVideoHeight,
                mVideoAspect, fmt, mZoomPercent, mStretchWidthPercent, mStretchHeightPercent,
                (mEffectMode & VideoEffect.TB_MODE) != 0, (mEffectMode & VideoEffect.SBS_MODE) != 0);
        SurfaceGeometry layout = SurfaceGeometry.calculate(display, picture, mUseSubMargins, mProjectorMode);
        if (layout == null) return;

        if (layout.warnCutout() && !mCutoutBugToasted) {
            Toast.makeText(mView.getContext(), R.string.toast_cutout_aspect_ratio_fix, Toast.LENGTH_SHORT).show();
            mCutoutBugToasted = true;
        }
        willStretchY = layout.fillHeight();
        if (mSurfaceView != null) mSurfaceView.getHolder().setFixedSize(mVideoWidth, mVideoHeight);
        int dcw = layout.videoWidth(), dch = layout.videoHeight();
        mMarginLeft = layout.marginLeft();
        mMarginTop = layout.marginTop();

        ViewGroup.LayoutParams lp = mView.getLayoutParams();
        ViewGroup.LayoutParams subLp = mSubtitleView != null ? mSubtitleView.getLayoutParams() : null;
        if (lp instanceof ViewGroup.MarginLayoutParams marginParams) {
            if (log.isDebugEnabled()) log.debug("MARC works with MarginLayoutParams");
            lp.width = dcw;
            lp.height = dch;
            marginParams.setMargins(mMarginLeft, mMarginTop, 0, 0);
            mView.setLayoutParams(marginParams);
        } else {
            if (log.isDebugEnabled()) log.debug("MARC works with LayoutParams NO MARGIN");
            lp.width = dcw;
            lp.height = dch;
            mView.setLayoutParams(lp);
        }

        boolean extendVertically = layout.extendVertically();
        int subWidth = layout.subtitleWidth();
        mVideoBoxTop = layout.boxTop();
        mVideoBoxLeft = layout.boxLeft();
        mTopCropCanvasHeight = layout.topCropHeight();

        if (subLp instanceof ViewGroup.MarginLayoutParams subMarginParams) {
            subMarginParams.width = subWidth;
            if (extendVertically) {
                subMarginParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
                subMarginParams.setMargins(mMarginLeft, 0, 0, 0);
            } else {
                subMarginParams.height = layout.subtitleHeight();
                subMarginParams.setMargins(mMarginLeft, mMarginTop, 0, 0);
            }
            mSubtitleView.setLayoutParams(subMarginParams);
        } else if (subLp != null) {
                     subLp.width = subWidth;
         subLp.height = extendVertically ? ViewGroup.LayoutParams.MATCH_PARENT
                                         : layout.subtitleHeight();
         mSubtitleView.setLayoutParams(subLp);
     }

     mView.invalidate();
     if (mSubtitleView != null) mSubtitleView.invalidate();

     mOriginalFourThree = layout.originalFourThree();
     mSurfaceWidth = dcw;
     mSurfaceHeight = dch;

     if (mVideoBoxListener != null) mVideoBoxListener.onVideoBoxChanged(getVideoBoxLeft(), getVideoBoxTop(), dcw, dch, mTopCropCanvasHeight, mOriginalFourThree);

     if (log.isDebugEnabled()) log.debug("CONFIG updateSurface: format={} display={} picture={} layout={}",
             fmt, display, picture, layout);
 }

 public View getView() { return mView; }
 public int getViewWidth() { return mSurfaceWidth; }
 public int getViewHeight() { return mSurfaceHeight; }
 public int getMarginLeft() { return mMarginLeft; }
 public int getMarginTop() { return mMarginTop; }
 public int getVideoBoxTop() { return mVideoBoxTop; }
 public int getVideoBoxLeft() { return mVideoBoxLeft; }
    }

