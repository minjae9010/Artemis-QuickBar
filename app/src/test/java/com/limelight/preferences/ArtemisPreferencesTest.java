package com.limelight.preferences;

import android.content.Context;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = com.limelight.shadows.ShadowMoonBridge.class)
public class ArtemisPreferencesTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void defaultStreamUsesDirectRenderingAndImmersiveMode() {
        PreferenceConfiguration prefs = PreferenceConfiguration.readPreferences(context);
        assertEquals(0, prefs.renderMode);
        assertTrue(prefs.fullScreen);
        assertTrue(prefs.enableRumble);
        assertFalse(prefs.preventPacketLoss);
        assertFalse(prefs.preferLowerDelays);
        assertFalse(prefs.forceTightThresholds);
        assertEquals(PreferenceConfiguration.FRAME_PACING_MIN_LATENCY, prefs.framePacing);
    }

    @Test
    public void movieAndInputSettingsSurviveReload() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString("render_mode_list", "2")
                .putInt("convergence_ratio", 75)
                .putBoolean("checkbox_full_screen", false)
                .putBoolean("checkbox_enable_rumble", false)
                .putBoolean("checkbox_right_alt_as_meta", true)
                .putBoolean("checkbox_prevent_packet_loss", true)
                .putBoolean("checkbox_forceTightThresholds", true)
                .putBoolean("pref_low_latency_frame_balance", true)
                .apply();
        PreferenceConfiguration prefs = PreferenceConfiguration.readPreferences(context);
        assertEquals(2, prefs.renderMode);
        assertEquals(0.75f, prefs.convergenceRatio, 0f);
        assertFalse(prefs.fullScreen);
        assertFalse(prefs.enableRumble);
        assertTrue(prefs.rightAltAsMeta);
        assertTrue(prefs.preventPacketLoss);
        assertTrue(prefs.forceTightThresholds);
        assertTrue(prefs.preferLowerDelays);
        assertEquals(PreferenceConfiguration.FRAME_PACING_BALANCED, prefs.framePacing);
    }

    @Test
    public void invalidProfileCannotSelectAnUnknownRenderer() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString("render_mode_list", "unsupported")
                .putInt("parallax_depth", -200)
                .putInt("balance_shift", 150)
                .apply();
        PreferenceConfiguration prefs = PreferenceConfiguration.readPreferences(context);
        assertEquals(0, prefs.renderMode);
        assertEquals(0.01f, prefs.parallaxDepth, 0f);
        assertEquals(1f, prefs.balanceShift, 0f);
    }
}
