package com.example.amdclient;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlayerGestureControllerTest {
    @Test
    public void leftHalfAdjustsBrightnessRightHalfVolume() {
        assertEquals(PlayerGestureController.SIDE_BRIGHTNESS, PlayerGestureController.sideOf(0, 1000));
        assertEquals(PlayerGestureController.SIDE_BRIGHTNESS, PlayerGestureController.sideOf(499, 1000));
        assertEquals(PlayerGestureController.SIDE_VOLUME, PlayerGestureController.sideOf(500, 1000));
        assertEquals(PlayerGestureController.SIDE_VOLUME, PlayerGestureController.sideOf(999, 1000));
        assertEquals(PlayerGestureController.SIDE_NONE, PlayerGestureController.sideOf(10, 0));
    }

    @Test
    public void horizontalSwipeRequiresSlopAndDominantDx() {
        assertFalse(PlayerGestureController.isHorizontal(4, 0, 8));
        assertTrue(PlayerGestureController.isHorizontal(12, 3, 8));
        assertFalse(PlayerGestureController.isHorizontal(12, 20, 8));
        assertTrue(PlayerGestureController.isHorizontal(-12, -3, 8));
    }

    @Test
    public void brightnessIsClampedToVisibleRange() {
        assertEquals(0.5f, PlayerGestureController.nextBrightness(0.5f, 0, 1000), 0.0001f);
        assertEquals(1f, PlayerGestureController.nextBrightness(0.9f, 500, 1000), 0.0001f);
        assertEquals(0.05f, PlayerGestureController.nextBrightness(0.1f, -500, 1000), 0.0001f);
        assertEquals(0.5f, PlayerGestureController.nextBrightness(0.5f, 100, 0), 0.0001f);
    }

    @Test
    public void volumeIsClampedToStreamRange() {
        assertEquals(10, PlayerGestureController.nextVolume(10, 15, 0, 1000));
        assertEquals(15, PlayerGestureController.nextVolume(12, 15, 500, 1000));
        assertEquals(0, PlayerGestureController.nextVolume(2, 15, -500, 1000));
        assertEquals(5, PlayerGestureController.nextVolume(5, 15, 500, 0));
        assertEquals(5, PlayerGestureController.nextVolume(5, 0, 500, 1000));
    }
}
