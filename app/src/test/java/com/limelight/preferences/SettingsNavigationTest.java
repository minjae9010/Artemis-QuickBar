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

import androidx.preference.CheckBoxPreference;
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
}
