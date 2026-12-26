package com.limelight.utils;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;

import com.limelight.Game;
import com.limelight.preferences.PreferenceConfiguration;

public class PanZoomHandler {
    static private final float MAX_SCALE = 10.0f;

    private final Game game;
    private final View streamView;
    private final boolean isTopMode;
    private final ScaleGestureDetector scaleGestureDetector;
    private final GestureDetector gestureDetector;
    private final View parent;
    private float scaleFactor = 1.0f;
    private float childX, childY = 0;
    private float parentWidth, parentHeight, originX, originY;
    private float childWidth, childHeight = 0;

    public PanZoomHandler(Context context, Game game, View streamView, PreferenceConfiguration prefConfig) {
        this.game = game;
        this.streamView = streamView;
        this.parent = (View) streamView.getParent();
        this.isTopMode = prefConfig.alignDisplayTopCenter;
        scaleGestureDetector = new ScaleGestureDetector(context, new ScaleListener());
        gestureDetector = new GestureDetector(context, new GestureListener());

        // Everything gets easier with 0,0 as the pivot point
        streamView.setPivotX(0);
        streamView.setPivotY(0);

        // Letterboxing can change without resizing the decoder surface.
        View.OnLayoutChangeListener listener = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> updateLayout();
        streamView.addOnLayoutChangeListener(listener);
        parent.addOnLayoutChangeListener(listener);
        updateLayout();
    }

    public void handleTouchEvent(MotionEvent motionEvent) {
        scaleGestureDetector.onTouchEvent(motionEvent);
        gestureDetector.onTouchEvent(motionEvent);
    }

    private void updateLayout() {
        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) streamView.getLayoutParams();
        int width = parent.getWidth() - margins.leftMargin - margins.rightMargin;
        int height = parent.getHeight() - margins.topMargin - margins.bottomMargin;
        if (width <= 0 || height <= 0 || streamView.getWidth() == 0 || streamView.getHeight() == 0) {
            return;
        }
        float newChildWidth = streamView.getWidth() * scaleFactor;
        float newChildHeight = streamView.getHeight() * scaleFactor;
        if (width == parentWidth && height == parentHeight && originX == margins.leftMargin &&
                originY == margins.topMargin && newChildWidth == childWidth && newChildHeight == childHeight) {
            // Parent and child can both dispatch a layout for the same resize.
            return;
        }
        if (isZoomed() && childWidth > 0 && childHeight > 0) {
            // Keep the same point of the remote desktop under the viewport center.
            childX = margins.leftMargin + width / 2f +
                    (childX - originX - parentWidth / 2f) * (newChildWidth / childWidth);
            childY = margins.topMargin + height / 2f +
                    (childY - originY - parentHeight / 2f) * (newChildHeight / childHeight);
        }
        originX = margins.leftMargin;
        originY = margins.topMargin;
        parentWidth = width;
        parentHeight = height;
        constrainToBounds(!isZoomed());
    }

    private void constrainToBounds(boolean reset) {
        if (parentWidth <= 0 || parentHeight <= 0) {
            return;
        }
        childWidth = streamView.getWidth() * scaleFactor;
        childHeight = streamView.getHeight() * scaleFactor;
        float freeX = parentWidth - childWidth;
        float freeY = parentHeight - childHeight;
        childX = reset || freeX >= 0 ? originX + (int) (freeX / 2)
                : Math.max(originX + freeX, Math.min(childX, originX));
        childY = reset || freeY >= 0 ? originY + (isTopMode ? 0 : (int) (freeY / 2))
                : Math.max(originY + freeY, Math.min(childY, originY));
        streamView.setX(childX);
        streamView.setY(childY);
    }

    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            float newScaleFactor = scaleFactor * detector.getScaleFactor();
            newScaleFactor = Math.max(1, Math.min(newScaleFactor, MAX_SCALE)); // Apply minimum scale

            // Calculate pivot point
            float focusX = detector.getFocusX();
            float focusY = detector.getFocusY();

            float dPivotX = (childX - focusX) / scaleFactor * newScaleFactor;
            float dPivotY = (childY - focusY) / scaleFactor * newScaleFactor;

            childX = focusX + dPivotX;
            childY = focusY + dPivotY;

            scaleFactor = newScaleFactor;

            streamView.setScaleX(scaleFactor);
            streamView.setScaleY(scaleFactor);

            constrainToBounds(!isZoomed());
            return true;
        }

        @Override
        public void onScaleEnd(ScaleGestureDetector detector) {
            game.updatePipAutoEnter();
        }
    }

    private class GestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
            childX = streamView.getX() - distanceX;
            childY = streamView.getY() - distanceY;

            constrainToBounds(false);
            return true;
        }
    }

    private float pinchStartScale, pinchStartSpan;
    private float pinchContentX, pinchContentY;

    // Starts a pinch that zooms around and pans with the focus of the fingers
    public void beginPinch(float focusX, float focusY, float span) {
        childX = streamView.getX();
        childY = streamView.getY();
        pinchStartScale = scaleFactor;
        pinchStartSpan = Math.max(span, 1);

        // The point of the unscaled stream under the focus, which stays under the focus
        pinchContentX = QuickBarMath.toUnscaledCoordinate(focusX, childX, scaleFactor);
        pinchContentY = QuickBarMath.toUnscaledCoordinate(focusY, childY, scaleFactor);
    }

    public void updatePinch(float focusX, float focusY, float span) {
        scaleFactor = Math.max(1, Math.min(pinchStartScale * span / pinchStartSpan, MAX_SCALE));

        childX = focusX - pinchContentX * scaleFactor;
        childY = focusY - pinchContentY * scaleFactor;

        streamView.setScaleX(scaleFactor);
        streamView.setScaleY(scaleFactor);

        constrainToBounds(!isZoomed());
    }

    public void endPinch() {
        game.updatePipAutoEnter();
    }

    public void setInitialZoomAndPan(float scale, float offsetX, float offsetY) {
        scaleFactor = Float.isNaN(scale) ? 1f : Math.max(1f, Math.min(scale, MAX_SCALE));
        streamView.setScaleX(scaleFactor);
        streamView.setScaleY(scaleFactor);
        childX = Float.isNaN(offsetX) ? 0f : offsetX;
        childY = Float.isNaN(offsetY) ? 0f : offsetY;
        constrainToBounds(!isZoomed());
    }

    // Returns to the unzoomed, fitted view
    public void resetZoomAndPan() {
        setInitialZoomAndPan(1f, 0f, 0f);
        game.updatePipAutoEnter();
    }

    public boolean isZoomed() { return scaleFactor > 1.0f; }

    public float getScaleFactor() { return scaleFactor; }
    public float getChildX() { return childX; }
    public float getChildY() { return childY; }
}
