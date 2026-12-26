package com.limelight.preferences;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.limelight.R;

import java.math.BigDecimal;

// Based on a Stack Overflow example: http://stackoverflow.com/questions/1974193/slider-on-my-preferencescreen
public class SeekBarPreference extends Preference
{
    private static final String ANDROID_SCHEMA_URL = "http://schemas.android.com/apk/res/android";
    private static final String SEEKBAR_SCHEMA_URL = "http://schemas.moonlight-stream.com/apk/res/seekbar";

    private AlertDialog dialog;
    private final Context context;

    private final String dialogMessage;
    private final String suffix;
    private final int maxValue;
    private final int minValue;
    private final int stepSize;
    private final int keyStepSize;
    private final int divisor;
    private int currentValue;

    public SeekBarPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        this.context = context;

        // Read the message from XML
        int dialogMessageId = attrs.getAttributeResourceValue(ANDROID_SCHEMA_URL, "dialogMessage", 0);
        if (dialogMessageId == 0) {
            dialogMessage = attrs.getAttributeValue(ANDROID_SCHEMA_URL, "dialogMessage");
        }
        else {
            dialogMessage = context.getString(dialogMessageId);
        }

        // Get the suffix for the number displayed in the dialog
        int suffixId = attrs.getAttributeResourceValue(ANDROID_SCHEMA_URL, "text", 0);
        if (suffixId == 0) {
            suffix = attrs.getAttributeValue(ANDROID_SCHEMA_URL, "text");
        }
        else {
            suffix = context.getString(suffixId);
        }

        // Get default, min, and max seekbar values
        currentValue = attrs.getAttributeIntValue(ANDROID_SCHEMA_URL, "defaultValue", 0);
        maxValue = attrs.getAttributeIntValue(ANDROID_SCHEMA_URL, "max", 100);
        minValue = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "min", 1);
        stepSize = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "step", 1);
        divisor = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "divisor", 1);
        keyStepSize = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "keyStep", 0);
    }

    private String displayNumber(int value) {
        if (divisor == 1) return Integer.toString(value);
        return BigDecimal.valueOf(value).divide(BigDecimal.valueOf(divisor)).stripTrailingZeros().toPlainString();
    }

    private String displayValue(int value) {
        String number = displayNumber(value);
        return TextUtils.isEmpty(suffix) ? number : number + (suffix.length() > 1 ? " " : "") + suffix;
    }

    @Override
    public CharSequence getSummary() {
        CharSequence help = super.getSummary();
        String value = displayValue(currentValue);
        if (PreferenceConfiguration.BITRATE_PREF_STRING.equals(getKey())) return value;
        return TextUtils.isEmpty(help) ? value : value + "\n" + help;
    }

    // Manual input can exceed the slider range. Keep precision down to a single kbps.
    static int parseBitrate(String input) {
        String text = input.trim().replace(',', '.');
        if (!text.matches("(?:[0-9]{1,4}(?:[.][0-9]{0,3})?|[.][0-9]{1,3})")) return -1;
        return new BigDecimal(text).movePointRight(3).intValueExact();
    }

    protected AlertDialog getDialog() {
        if (dialog != null) return dialog;

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * context.getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding / 2, padding, 0);
        if (!TextUtils.isEmpty(dialogMessage)) {
            TextView info = new TextView(context);
            info.setText(dialogMessage);
            layout.addView(info);
        }

        boolean manual = PreferenceConfiguration.BITRATE_PREF_STRING.equals(getKey());
        EditText input = manual ? new EditText(context) : null;
        TextView valueText = manual ? input : new TextView(context);
        valueText.setGravity(Gravity.CENTER_HORIZONTAL);
        valueText.setTextSize(26);
        layout.addView(valueText);

        SeekBar slider = new SeekBar(context);
        layout.addView(slider);
        slider.setMax((maxValue - minValue) / stepSize);
        if (keyStepSize != 0) slider.setKeyProgressIncrement(Math.max(1, keyStepSize / stepSize));
        slider.setProgress((currentValue - minValue) / stepSize);
        if (manual) {
            input.setId(android.R.id.edit);
            input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
            input.setSelectAllOnFocus(true);
            input.setContentDescription(context.getString(R.string.title_manual_enter_bitrate));
            input.setText(displayNumber(currentValue));
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void afterTextChanged(Editable s) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    int value = parseBitrate(s.toString());
                    if (value >= minValue) slider.setProgress((value - minValue) / stepSize);
                }
            });
        } else {
            valueText.setText(displayValue(currentValue));
        }
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int value = minValue + progress * stepSize;
                valueText.setText(manual ? displayNumber(value) : displayValue(value));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(manual ? getTitle() + " (" + suffix + ")" : getTitle())
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(R.string.cancel, null);
        if (manual) builder.setNeutralButton(R.string.settings_use_recommended, null);
        dialog = builder.create();
        dialog.setOnShowListener(d -> {
            if (manual) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                    ListPreference resolution = getPreferenceManager().findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING);
                    ListPreference fps = getPreferenceManager().findPreference(PreferenceConfiguration.FPS_PREF_STRING);
                    int recommended = PreferenceConfiguration.getDefaultBitrate(resolution.getValue(), fps.getValue());
                    input.setText(displayNumber(recommended));
                });
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                int value = manual ? parseBitrate(input.getText().toString()) : minValue + slider.getProgress() * stepSize;
                if (manual && value < minValue) {
                    input.setError(context.getString(R.string.invalid_manual_bitrate));
                    return;
                }
                if (callChangeListener(value)) {
                    persistInt(value);
                    setProgress(value);
                    d.dismiss();
                }
            });
        });
        dialog.setOnDismissListener(d -> dialog = null);
        return dialog;
    }

    @Override
    protected void onSetInitialValue(Object defaultValue) {
        currentValue = getPersistedInt(currentValue);
    }

    void setProgress(int value) {
        currentValue = value;
        notifyChanged();
    }

    @Override
    protected void onClick() {
        getDialog().show();
    }
}
