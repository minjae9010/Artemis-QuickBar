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
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import com.limelight.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Presents the existing preference tree as category pages without reparenting preferences. */
final class SettingsNavigation {
    private final PreferenceFragmentCompat fragment;
    private final Context context;
    private final List<Section> sections = new ArrayList<>();
    private final Preference search;
    private final Preference up;
    private Section current;
    private AlertDialog searchDialog;

    SettingsNavigation(PreferenceFragmentCompat fragment, String initialCategory) {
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
        show(current, null);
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

    List<Preference> searchPreferences(String query) {
        List<Preference> titleMatches = new ArrayList<>();
        List<Preference> otherMatches = new ArrayList<>();
        String normalizedQuery = searchable(query).trim();
        if (normalizedQuery.isEmpty()) {
            return titleMatches;
        }

        String[] terms = normalizedQuery.split("\\s+");
        for (Section section : sections) {
            PreferenceCategory category = section.category;
            for (int i = 0; i < category.getPreferenceCount(); i++) {
                Preference preference = category.getPreference(i);
                if (!preference.isVisible() || preference.getKey() == null || preference.getTitle() == null) {
                    continue;
                }
                String title = searchable(preference.getTitle());
                if (matches(title, terms)) {
                    titleMatches.add(preference);
                } else {
                    StringBuilder details = new StringBuilder(title).append(' ')
                            .append(searchable(category.getTitle())).append(' ')
                            .append(searchable(preference.getSummary()));
                    if (preference instanceof ListPreference) {
                        CharSequence[] entries = ((ListPreference) preference).getEntries();
                        if (entries != null) {
                            for (CharSequence entry : entries) {
                                details.append(' ').append(searchable(entry));
                            }
                        }
                    }
                    if (matches(details.toString(), terms)) {
                        otherMatches.add(preference);
                    }
                }
            }
        }
        titleMatches.addAll(otherMatches);
        return titleMatches;
    }

    void openSearchResult(Preference preference) {
        for (Section section : sections) {
            if (preference.getParent() == section.category && preference.isVisible()) {
                show(section, preference.getKey());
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
        list.setAdapter(results);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                results.clear();
                results.addAll(searchPreferences(text.toString()));
                empty.setVisibility(text.toString().trim().isEmpty() || !results.isEmpty() ? View.GONE : View.VISIBLE);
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
