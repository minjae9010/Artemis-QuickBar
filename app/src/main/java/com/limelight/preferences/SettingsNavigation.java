package com.limelight.preferences;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.CheckBoxPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import com.limelight.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Presents the existing preference tree as category pages without reparenting preferences. */
final class SettingsNavigation {
    private final PreferenceFragmentCompat fragment;
    private final Context context;
    private final List<Section> sections = new ArrayList<>();
    // Inactive settings are searchable through their nearest usable parent.
    private final Map<Preference, Preference> inactive = new HashMap<>();
    private final Preference search;
    private final Preference up;
    private Section current;
    private AlertDialog searchDialog;

    SettingsNavigation(PreferenceFragmentCompat fragment, String initialCategory, boolean expanded) {
        this.fragment = fragment;
        PreferenceScreen screen = fragment.getPreferenceScreen();
        context = screen.getContext();

        int categoryCount = screen.getPreferenceCount();
        for (int i = 0; i < categoryCount; i++) {
            Preference item = screen.getPreference(i);
            if (item instanceof PreferenceCategory && item.isVisible()) {
                sections.add(new Section((PreferenceCategory) item, i));
            }
        }

        search = navigationRow(R.string.settings_search_title, "settings_nav_search", -2);
        search.setIcon(R.drawable.ic_settings_search);
        search.setOnPreferenceClickListener(preference -> {
            openSearch();
            return true;
        });
        screen.addPreference(search);

        up = navigationRow(R.string.settings_back_to_categories, "settings_nav_up", -1);
        up.setOnPreferenceClickListener(preference -> navigateUp());
        screen.addPreference(up);
        for (Section section : sections) {
            screen.addPreference(section.link);
            if (section.category.getKey().equals(initialCategory)) {
                current = section;
            }
        }
        configureOptions();
        if (current != null) current.expanded = expanded;
        for (Section section : sections) section.bindControls();
        show(current, null);
    }

    boolean isExpanded() {
        return current != null && current.expanded;
    }

    private void configureOptions() {
        for (String key : new String[]{"list_resolution", "list_fps", "list_video_scale_mode", "render_mode_list",
                "video_format", "mouse_mode_list", "list_audio_config"}) {
            ListPreference list = fragment.findPreference(key);
            if (list == null) continue;
            CharSequence help = list.getSummary();
            list.setSummaryProvider(pref -> {
                CharSequence selection = list.getEntry();
                if (selection == null) return help;
                if ("render_mode_list".equals(key) && !"0".equals(list.getValue())) return selection + "\n" + help;
                return selection;
            });
        }

        ListPreference mode = fragment.findPreference("render_mode_list");
        List<Preference> incompatible = new ArrayList<>();
        for (String key : new String[]{"checkbox_enable_hdr", "checkbox_enable_pip"}) {
            Preference row = fragment.findPreference(key);
            // Never re-enable a setting disabled by a device-specific restriction.
            if (row != null && row.isEnabled()) {
                CharSequence help = row.getSummary();
                row.setSummaryProvider(pref -> pref.isEnabled() ? help : context.getString(R.string.settings_stereo_conflict));
                incompatible.add(row);
            }
        }
        updateStereo(mode, mode.getValue(), incompatible);
        mode.setOnPreferenceChangeListener((pref, value) -> {
            updateStereo(pref, (String) value, incompatible);
            return true;
        });

        ListPreference pacing = fragment.findPreference("frame_pacing");
        CheckBoxPreference lowLatency = fragment.findPreference("pref_low_latency_frame_balance");
        CheckBoxPreference tight = fragment.findPreference("checkbox_forceTightThresholds");
        CharSequence help = pacing.getSummary();
        updatePacing(pacing, help, lowLatency, tight, lowLatency.isChecked(), tight.isChecked());
        lowLatency.setOnPreferenceChangeListener((pref, value) -> {
            updatePacing(pacing, help, lowLatency, tight, (Boolean) value, tight.isChecked());
            return true;
        });
        tight.setOnPreferenceChangeListener((pref, value) -> {
            updatePacing(pacing, help, lowLatency, tight, lowLatency.isChecked(), (Boolean) value);
            return true;
        });
    }

    private void updatePacing(ListPreference pacing, CharSequence help, Preference lowLatency, Preference tight,
                              boolean lowEnabled, boolean tightEnabled) {
        pacing.setEnabled(!lowEnabled && !tightEnabled);
        if (pacing.isEnabled()) {
            pacing.setSummaryProvider(pref -> pacing.getEntry() == null ? help : pacing.getEntry() + "\n" + help);
        } else {
            CharSequence switches = lowEnabled && tightEnabled
                    ? lowLatency.getTitle() + ", " + tight.getTitle()
                    : (lowEnabled ? lowLatency : tight).getTitle();
            pacing.setSummaryProvider(pref -> context.getString(R.string.settings_pacing_override, switches));
        }
    }

    private void updateStereo(Preference mode, String value, List<Preference> incompatible) {
        boolean stereo = "1".equals(value) || "2".equals(value);
        for (String key : new String[]{"parallax_depth", "convergence_ratio", "balance_shift"}) {
            Preference row = fragment.findPreference(key);
            if (stereo) inactive.remove(row);
            else inactive.put(row, mode);
            row.setVisible(stereo);
        }
        for (Preference row : incompatible) row.setEnabled(!stereo);
    }

    private Preference navigationRow(int title, String key, int order) {
        Preference row = new Preference(context);
        if (title != 0) {
            row.setTitle(title);
        }
        row.setKey(key);
        row.setOrder(order);
        row.setPersistent(false);
        row.setIconSpaceReserved(false);
        return row;
    }

    String currentCategory() {
        return current == null ? null : current.category.getKey();
    }

    boolean navigateUp() {
        if (current == null) {
            return false;
        }
        show(null, current.link.getKey());
        return true;
    }

    private void show(Section selected, String scrollTarget) {
        if (selected == null) {
            Preference video = fragment.findPreference("settings_nav_category_video_settings");
            ListPreference resolution = fragment.findPreference("list_resolution");
            ListPreference fps = fragment.findPreference("list_fps");
            Preference bitrate = fragment.findPreference(PreferenceConfiguration.BITRATE_PREF_STRING);
            video.setSummary(resolution.getValue() + " · " + fps.getValue() + " FPS · " + bitrate.getSummary());
        }
        current = selected;
        search.setVisible(selected == null);
        up.setVisible(selected != null);
        for (Section section : sections) {
            section.category.setVisible(section == selected);
            section.link.setVisible(selected == null);
        }
        fragment.scrollToPreference(scrollTarget != null ? scrollTarget
                : (selected == null ? search : up).getKey());
    }

    private final class Section {
        final PreferenceCategory category;
        final Preference link;
        final Set<Preference> details = new HashSet<>();
        final Map<Preference, CheckBoxPreference> dependencies = new HashMap<>();
        Preference more;
        boolean expanded;

        void bindControls() {
            Set<CheckBoxPreference> switches = new HashSet<>();
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                Preference row = category.getPreference(i);
                if (!row.isVisible()) continue;
                if (row.getKey() != null && row.getKey().startsWith("settings_more_")) {
                    more = row;
                    more.setOnPreferenceClickListener(pref -> {
                        expanded = !expanded;
                        refresh();
                        return true;
                    });
                    continue;
                }
                if (more != null) details.add(row);
                if (row.getDependency() != null) {
                    Preference parent = category.findPreference(row.getDependency());
                    if (parent instanceof CheckBoxPreference) {
                        dependencies.put(row, (CheckBoxPreference) parent);
                        switches.add((CheckBoxPreference) parent);
                    }
                }
            }
            for (CheckBoxPreference toggle : switches) {
                // Clicks run after the checkbox updates, including any existing validation.
                Preference.OnPreferenceClickListener listener = toggle.getOnPreferenceClickListener();
                toggle.setOnPreferenceClickListener(pref -> {
                    refresh();
                    return listener != null && listener.onPreferenceClick(pref);
                });
            }
            refresh();
        }

        void refresh() {
            if (more != null) {
                more.setTitle(expanded ? R.string.settings_less : R.string.settings_more);
                for (Preference row : details) {
                    if (!dependencies.containsKey(row)) row.setVisible(expanded);
                }
            }
            for (Map.Entry<Preference, CheckBoxPreference> entry : dependencies.entrySet()) {
                Preference row = entry.getKey();
                CheckBoxPreference parent = entry.getValue();
                // Follow nested switches even if their own saved value is still checked.
                while (parent != null && parent.isChecked()) parent = dependencies.get(parent);
                if (parent == null) inactive.remove(row);
                else inactive.put(row, parent);
                row.setVisible(parent == null && (expanded || !details.contains(row)));
            }
        }

        Section(PreferenceCategory category, int position) {
            this.category = category;
            link = navigationRow(0, "settings_nav_" + category.getKey(), position);
            link.setTitle(category.getTitle());
            link.setWidgetLayoutResource(R.layout.preference_category_arrow);
            link.setOnPreferenceClickListener(preference -> {
                show(this, null);
                return true;
            });
        }
    }

    private static String searchable(CharSequence value) {
        return value == null ? "" : value.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean matches(String haystack, String[] terms) {
        for (String term : terms) {
            if (!haystack.contains(term)) {
                return false;
            }
        }
        return true;
    }

    private static final class SearchEntry {
        final Preference preference;
        final String title;
        final String details;

        SearchEntry(Preference preference, String details) {
            this.preference = preference;
            this.title = searchable(preference.getTitle());
            this.details = searchable(details);
        }
    }

    // Snapshot once per dialog, after device and profile restrictions have been applied.
    private List<SearchEntry> buildSearchIndex() {
        List<SearchEntry> index = new ArrayList<>();
        Map<Preference, StringBuilder> aliases = new HashMap<>();
        for (Map.Entry<Preference, Preference> child : inactive.entrySet()) {
            Preference target = child.getValue();
            while (inactive.containsKey(target)) target = inactive.get(target);
            aliases.computeIfAbsent(target, key -> new StringBuilder()).append(' ').append(child.getKey().getTitle());
        }
        for (Section section : sections) {
            PreferenceCategory category = section.category;
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                Preference row = category.getPreference(i);
                if (row == section.more || inactive.containsKey(row) || row.getKey() == null || row.getTitle() == null ||
                        (!row.isVisible() && !section.details.contains(row))) continue;
                StringBuilder details = new StringBuilder(row.getTitle()).append(' ').append(category.getTitle());
                CharSequence summary = row.getSummary();
                if (summary != null) details.append(' ').append(summary);
                if (row instanceof ListPreference) {
                    CharSequence[] entries = ((ListPreference) row).getEntries();
                    if (entries != null) {
                        for (CharSequence entry : entries) details.append(' ').append(entry);
                    }
                }
                // A hidden child remains discoverable through the switch that reveals it.
                if (aliases.containsKey(row)) details.append(aliases.get(row));
                if (PreferenceConfiguration.BITRATE_PREF_STRING.equals(row.getKey())) {
                    details.append(' ').append(context.getString(R.string.title_manual_enter_bitrate));
                }
                index.add(new SearchEntry(row, details.toString()));
            }
        }
        return index;
    }

    private static List<Preference> searchPreferences(List<SearchEntry> index, String query) {
        List<Preference> titleMatches = new ArrayList<>();
        if (query.isEmpty()) return titleMatches;
        List<Preference> otherMatches = new ArrayList<>();
        String[] terms = searchable(query).split("\\s+");
        for (SearchEntry entry : index) {
            if (matches(entry.title, terms)) titleMatches.add(entry.preference);
            else if (matches(entry.details, terms)) otherMatches.add(entry.preference);
        }
        titleMatches.addAll(otherMatches);
        return titleMatches;
    }

    void openSearchResult(Preference preference) {
        for (Section section : sections) {
            if (preference.getParent() == section.category) {
                if (section.details.contains(preference) && !section.expanded) {
                    section.expanded = true;
                    section.refresh();
                }
                if (preference.isVisible()) show(section, preference.getKey());
                return;
            }
        }
    }

    void dismissSearch() {
        if (searchDialog != null) {
            searchDialog.dismiss();
        }
    }

    private void openSearch() {
        View content = fragment.getLayoutInflater().inflate(R.layout.dialog_settings_search, null);
        EditText input = content.findViewById(R.id.settings_search_input);
        ListView list = content.findViewById(R.id.settings_search_results);
        TextView empty = content.findViewById(R.id.settings_search_empty);
        ArrayAdapter<Preference> results = new ArrayAdapter<Preference>(context, android.R.layout.simple_list_item_2) {
            @Override
            public View getView(int position, View view, ViewGroup parent) {
                if (view == null) {
                    view = fragment.getLayoutInflater().inflate(android.R.layout.simple_list_item_2, parent, false);
                }
                Preference result = getItem(position);
                ((TextView) view.findViewById(android.R.id.text1)).setText(result.getTitle());
                ((TextView) view.findViewById(android.R.id.text2)).setText(result.getParent().getTitle());
                return view;
            }
        };
        List<SearchEntry> index = buildSearchIndex();
        list.setAdapter(results);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                String query = text.toString().trim();
                results.setNotifyOnChange(false);
                results.clear();
                results.addAll(searchPreferences(index, query));
                results.notifyDataSetChanged();
                empty.setVisibility(query.isEmpty() || !results.isEmpty() ? View.GONE : View.VISIBLE);
            }
            @Override public void afterTextChanged(Editable text) {}
        });

        searchDialog = new AlertDialog.Builder(fragment.requireContext())
                .setTitle(R.string.settings_search_title)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        searchDialog.setOnDismissListener(dialog -> searchDialog = null);
        list.setOnItemClickListener((parent, view, position, id) -> {
            openSearchResult(results.getItem(position));
            dismissSearch();
        });
        input.requestFocus();
        searchDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        searchDialog.show();
    }
}
