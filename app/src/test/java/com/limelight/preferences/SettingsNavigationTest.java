package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.CheckBoxPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.EditProfileActivity;
import com.limelight.R;
import com.limelight.TestLogSuppressor;
import com.limelight.shadows.ShadowGameManager;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class, ShadowGameManager.class})
public class SettingsNavigationTest {
    private static final String QUICKBAR_KEY = "checkbox_show_quick_bar";
    private static final String QUICKBAR_CATEGORY = "category_quickbar_settings";
    private static final String QUICKBAR_LINK = "settings_nav_" + QUICKBAR_CATEGORY;
    private SharedPreferences prefs;

    @BeforeClass
    public static void quietLogs() {
        TestLogSuppressor.install();
    }

    @Before
    public void clearPreferences() {
        Context context = ApplicationProvider.getApplicationContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().clear().commit();
    }

    private StreamSettings.SettingsFragment fragment(StreamSettings activity) {
        ShadowLooper mainLooper = Shadow.extract(Looper.getMainLooper());
        mainLooper.idle();
        activity.getSupportFragmentManager().executePendingTransactions();
        return (StreamSettings.SettingsFragment) activity.getSupportFragmentManager()
                .findFragmentById(R.id.stream_settings);
    }

    @Test
    public void rootListsCategoriesAndBackLeavesCategoryBeforeFinishing() {
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings activity = controller.get();
            StreamSettings.SettingsFragment fragment = fragment(activity);
            assertNotNull(fragment);
            Preference quickbarLink = fragment.findPreference(QUICKBAR_LINK);
            Preference quickbarCategory = fragment.findPreference(QUICKBAR_CATEGORY);
            Preference videoCategory = fragment.findPreference("category_video_settings");
            assertTrue(quickbarLink.isVisible());
            assertFalse(quickbarCategory.isVisible());

            quickbarLink.performClick();
            assertEquals(QUICKBAR_CATEGORY, fragment.getCurrentCategory());
            assertTrue(quickbarCategory.isVisible());
            assertFalse(quickbarLink.isVisible());
            assertFalse(videoCategory.isVisible());
            CheckBoxPreference quickbar = fragment.findPreference(QUICKBAR_KEY);
            quickbar.setChecked(false);
            assertFalse(prefs.getBoolean(QUICKBAR_KEY, true));

            activity.getOnBackPressedDispatcher().onBackPressed();
            assertNull(fragment.getCurrentCategory());
            assertFalse(activity.isFinishing());
            activity.getOnBackPressedDispatcher().onBackPressed();
            assertTrue(activity.isFinishing());
        }
    }

    @Test
    public void localizedSearchJumpsToTheMatchingCategory() {
        prefs.edit().putString("list_languages", "ko").commit();
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings activity = controller.get();
            StreamSettings.SettingsFragment fragment = fragment(activity);
            Preference search = fragment.findPreference("settings_nav_search");
            assertEquals("ko", activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
            assertTrue(search.getTitle().toString().matches(".*[가-힣].*"));
            search.performClick();

            Dialog dialog = ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            EditText query = dialog.findViewById(R.id.settings_search_input);
            ListView results = dialog.findViewById(R.id.settings_search_results);
            query.setText("unmatchable-setting-47");
            assertEquals(0, results.getCount());
            assertEquals(View.VISIBLE, dialog.findViewById(R.id.settings_search_empty).getVisibility());

            Preference quickbar = fragment.findPreference(QUICKBAR_KEY);
            query.setText(quickbar.getTitle());
            assertTrue(results.getCount() > 0);
            assertEquals(quickbar, results.getItemAtPosition(0));
            results.performItemClick(null, 0, results.getItemIdAtPosition(0));
            assertEquals(QUICKBAR_CATEGORY, fragment.getCurrentCategory());
            assertFalse(dialog.isShowing());
        }
    }

    @Test
    public void currentCategorySurvivesSettingsReloadAndRecreation() {
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings activity = controller.get();
            fragment(activity).findPreference(QUICKBAR_LINK).performClick();
            activity.reloadSettings();
            assertEquals(QUICKBAR_CATEGORY, fragment(activity).getCurrentCategory());
            controller.recreate();
            assertEquals(QUICKBAR_CATEGORY, fragment(controller.get()).getCurrentCategory());
        }
    }

    @Test
    public void profileCategoryKeepsUnsavedEditsSeparateFromGlobalPreferences() {
        prefs.edit().putBoolean(QUICKBAR_KEY, true).commit();
        try (ActivityController<EditProfileActivity> controller = Robolectric.buildActivity(EditProfileActivity.class).setup()) {
            EditProfileActivity activity = controller.get();
            activity.getSupportFragmentManager().executePendingTransactions();
            StreamSettings.SettingsFragment fragment = (StreamSettings.SettingsFragment) activity
                    .getSupportFragmentManager().findFragmentById(R.id.preferences_container);
            fragment.findPreference(QUICKBAR_LINK).performClick();
            CheckBoxPreference quickbar = fragment.findPreference(QUICKBAR_KEY);
            quickbar.setChecked(false);
            assertTrue(prefs.getBoolean(QUICKBAR_KEY, false));

            controller.recreate();
            activity = controller.get();
            fragment = (StreamSettings.SettingsFragment) activity.getSupportFragmentManager()
                    .findFragmentById(R.id.preferences_container);
            assertEquals(QUICKBAR_CATEGORY, fragment.getCurrentCategory());
            assertFalse(activity.getInMemoryPrefs().getBoolean(QUICKBAR_KEY, true));
            assertTrue(prefs.getBoolean(QUICKBAR_KEY, false));
        }
    }

    @Test
    public void hiddenControlsAreSearchableAndKeepTheirValues() {
        prefs.edit().putInt("parallax_depth", 76).putString("list_languages", "ko").apply();
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings.SettingsFragment fragment = fragment(controller.get());
            ListPreference mode = fragment.findPreference("render_mode_list");
            Preference depth = fragment.findPreference("parallax_depth");
            assertFalse(depth.isVisible());
            fragment.findPreference("settings_nav_search").performClick();
            Dialog dialog = ShadowDialog.getLatestDialog();
            EditText query = dialog.findViewById(R.id.settings_search_input);
            ListView results = dialog.findViewById(R.id.settings_search_results);
            query.setText(depth.getTitle());
            assertEquals(mode, results.getItemAtPosition(0));
            dialog.dismiss();

            for (String value : new String[]{"1", "2", "0"}) {
                assertTrue(mode.callChangeListener(value));
                mode.setValue(value);
                assertEquals(!value.equals("0"), depth.isVisible());
                assertEquals(!value.equals("0"), fragment.findPreference("balance_shift").isVisible());
                assertEquals(!value.equals("0"), fragment.findPreference("convergence_ratio").isVisible());
                assertTrue(mode.getSummary().toString().contains(mode.getEntry()));
                assertTrue(depth.getSummary().toString().contains("76%"));
            }
            assertEquals(76, prefs.getInt("parallax_depth", -1));
            Preference zoom = fragment.findPreference("checkbox_show_overlay_zoom_toggle_button");
            fragment.findPreference(QUICKBAR_KEY).performClick();
            assertFalse(zoom.isVisible());
            fragment.findPreference(QUICKBAR_KEY).performClick();
            assertTrue(zoom.isVisible());
        }
    }

    @Test
    public void pacingIsRestoredOnlyWhenBothOverridesAreOff() {
        prefs.edit().putString("frame_pacing", "smoothness").apply();
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings.SettingsFragment fragment = fragment(controller.get());
            Preference pacing = fragment.findPreference("frame_pacing");
            Preference low = fragment.findPreference("pref_low_latency_frame_balance");
            Preference tight = fragment.findPreference("checkbox_forceTightThresholds");
            low.performClick();
            assertFalse(pacing.isEnabled());
            assertTrue(pacing.getSummary().toString().contains(low.getTitle()));
            tight.performClick();
            low.performClick();
            assertFalse(pacing.isEnabled());
            assertTrue(pacing.getSummary().toString().contains(tight.getTitle()));
            tight.performClick();
            assertTrue(pacing.isEnabled());
            assertEquals("smoothness", prefs.getString("frame_pacing", ""));
        }
    }

    @Test
    public void bitrateEditorRejectsBadInputAndKeepsPrecisionAboveSliderMaximum() {
        prefs.edit().putInt("seekbar_bitrate_kbps", 12500).apply();
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings.SettingsFragment fragment = fragment(controller.get());
            assertNull(fragment.findPreference("edit_diy_bitrate"));
            assertTrue(fragment.findPreference("seekbar_metered_bitrate_kbps").getSummary().toString().startsWith("0 "));
            SeekBarPreference bitrate = fragment.findPreference("seekbar_bitrate_kbps");
            bitrate.performClick();
            ShadowLooper.idleMainLooper();
            AlertDialog dialog = bitrate.getDialog();
            EditText input = dialog.findViewById(android.R.id.edit);
            assertEquals("12.5", input.getText().toString());
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            ListPreference resolution = fragment.findPreference("list_resolution");
            ListPreference fps = fragment.findPreference("list_fps");
            assertEquals(PreferenceConfiguration.getDefaultBitrate(resolution.getValue(), fps.getValue()),
                    SeekBarPreference.parseBitrate(input.getText().toString()));
            assertEquals(12500, prefs.getInt("seekbar_bitrate_kbps", 0));
            input.setText(".");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertTrue(dialog.isShowing());
            assertEquals(12500, prefs.getInt("seekbar_bitrate_kbps", 0));
            input.setText("325.125");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertEquals(325125, prefs.getInt("seekbar_bitrate_kbps", 0));
            assertTrue(bitrate.getSummary().toString().contains("325.125"));
        }
    }

    @Test
    public void basicVideoShowsFullscreenAndSearchExpandsDetailsAcrossReload() {
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings activity = controller.get();
            StreamSettings.SettingsFragment fragment = fragment(activity);
            Preference video = fragment.findPreference("category_video_settings");
            Preference custom = fragment.findPreference("edit_diy_w_h");
            assertEquals(video, fragment.findPreference("checkbox_full_screen").getParent());
            assertFalse(custom.isVisible());
            assertTrue(fragment.findPreference("list_video_scale_mode").isVisible());
            assertNull(fragment.findPreference("option_software_release"));
            fragment.findPreference("settings_nav_search").performClick();
            Dialog dialog = ShadowDialog.getLatestDialog();
            EditText query = dialog.findViewById(R.id.settings_search_input);
            ListView results = dialog.findViewById(R.id.settings_search_results);
            query.setText(custom.getTitle());
            assertEquals(custom, results.getItemAtPosition(0));
            results.performItemClick(null, 0, results.getItemIdAtPosition(0));
            assertTrue(custom.isVisible());
            assertTrue(video.isVisible());
            activity.reloadSettings();
            fragment = fragment(activity);
            assertTrue(fragment.findPreference("edit_diy_w_h").isVisible());
            fragment.findPreference("settings_more_video_settings").performClick();
            assertFalse(fragment.findPreference("edit_diy_w_h").isVisible());
        }
    }

    @Test
    public void nestedControlsOnlyAppearWhenAllParentSwitchesAreEnabled() {
        prefs.edit().putBoolean("checkbox_enable_perf_overlay", false)
                .putBoolean("checkbox_enable_perf_overlay_lite", true).apply();
        try (ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup()) {
            StreamSettings.SettingsFragment fragment = fragment(controller.get());
            Preference enabled = fragment.findPreference("checkbox_enable_perf_overlay");
            Preference lite = fragment.findPreference("checkbox_enable_perf_overlay_lite");
            Preference dialog = fragment.findPreference("checkbox_enable_perf_overlay_lite_dialog");
            assertFalse(lite.isVisible());
            assertFalse(dialog.isVisible());
            enabled.performClick();
            assertTrue(lite.isVisible());
            assertTrue(dialog.isVisible());
            lite.performClick();
            assertFalse(dialog.isVisible());
            enabled.performClick();
            enabled.performClick();
            assertFalse(dialog.isVisible());
        }
    }
}
