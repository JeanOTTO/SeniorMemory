package com.jeanotto.seniormemory;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Settings screen used only by the caregiver, shown once when the app starts.
 * Lets the caregiver pick the grid size and the letters display duration,
 * then launches GameActivity, which the elderly person actually plays with.
 */
public class SettingsActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "senior_memory_settings";
    private static final String KEY_GRID_SIZE = "grid_size";
    private static final String KEY_DURATION_SECONDS = "duration_seconds";
    private static final String KEY_COLOR_HELP_ENABLED = "color_help_enabled";
    private static final String KEY_PLAYER_NAME = "player_name";

    private static final int MIN_DURATION_SECONDS = 1;
    private static final int DEFAULT_GRID_SIZE = 3;
    private static final int DEFAULT_DURATION_SECONDS = 10;
    private static final boolean DEFAULT_COLOR_HELP_ENABLED = false;
    private static final String DEFAULT_PLAYER_NAME = "";

    private RadioGroup gridSizeRadioGroup;
    private SeekBar durationSeekBar;
    private TextView durationValueText;
    private Switch colorHelpSwitch;
    private EditText playerNameEditText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        applyBottomSystemBarPadding(findViewById(R.id.settingsRoot));

        gridSizeRadioGroup = findViewById(R.id.radioGroupGridSize);
        durationSeekBar = findViewById(R.id.seekBarDuration);
        durationValueText = findViewById(R.id.textDurationValue);
        colorHelpSwitch = findViewById(R.id.switchColorHelp);
        playerNameEditText = findViewById(R.id.editPlayerName);
        Button playButton = findViewById(R.id.buttonPlay);

        loadSavedSettings();
        updateDurationLabel(secondsFromProgress(durationSeekBar.getProgress()));

        durationSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateDurationLabel(secondsFromProgress(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        playButton.setOnClickListener(v -> startGame());
    }

    /**
     * Pads the root container by the system navigation bar height so it never
     * overlaps the bottom of the screen on devices that draw an on-screen bar
     * (gesture or virtual buttons) over the app. Stays at 0 on devices with
     * physical buttons, like the Galaxy Tab S2, where there is nothing to add.
     */
    private void applyBottomSystemBarPadding(View root) {
        int initialPaddingBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), initialPaddingBottom + systemBars.bottom);
            return insets;
        });
    }

    private int secondsFromProgress(int progress) {
        return progress + MIN_DURATION_SECONDS;
    }

    private void updateDurationLabel(int seconds) {
        durationValueText.setText(getString(R.string.duration_seconds_format, seconds));
    }

    private int getSelectedGridSize() {
        int checkedId = gridSizeRadioGroup.getCheckedRadioButtonId();
        if (checkedId == R.id.radio2x2) {
            return 2;
        } else if (checkedId == R.id.radio4x4) {
            return 4;
        } else if (checkedId == R.id.radio5x5) {
            return 5;
        }
        return DEFAULT_GRID_SIZE;
    }

    private int gridSizeToRadioId(int gridSize) {
        switch (gridSize) {
            case 2:
                return R.id.radio2x2;
            case 4:
                return R.id.radio4x4;
            case 5:
                return R.id.radio5x5;
            default:
                return R.id.radio3x3;
        }
    }

    /** Restores the controls to the last values played with, or sane defaults on first launch. */
    private void loadSavedSettings() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        int savedGridSize = prefs.getInt(KEY_GRID_SIZE, DEFAULT_GRID_SIZE);
        int savedDurationSeconds = prefs.getInt(KEY_DURATION_SECONDS, DEFAULT_DURATION_SECONDS);
        boolean savedColorHelpEnabled = prefs.getBoolean(KEY_COLOR_HELP_ENABLED, DEFAULT_COLOR_HELP_ENABLED);
        String savedPlayerName = prefs.getString(KEY_PLAYER_NAME, DEFAULT_PLAYER_NAME);

        gridSizeRadioGroup.check(gridSizeToRadioId(savedGridSize));
        durationSeekBar.setProgress(savedDurationSeconds - MIN_DURATION_SECONDS);
        colorHelpSwitch.setChecked(savedColorHelpEnabled);
        playerNameEditText.setText(savedPlayerName);
    }

    private void saveSettings(int gridSize, int durationSeconds, boolean colorHelpEnabled, String playerName) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_GRID_SIZE, gridSize)
                .putInt(KEY_DURATION_SECONDS, durationSeconds)
                .putBoolean(KEY_COLOR_HELP_ENABLED, colorHelpEnabled)
                .putString(KEY_PLAYER_NAME, playerName)
                .apply();
    }

    private void startGame() {
        int gridSize = getSelectedGridSize();
        int durationSeconds = secondsFromProgress(durationSeekBar.getProgress());
        boolean colorHelpEnabled = colorHelpSwitch.isChecked();
        String playerName = playerNameEditText.getText().toString().trim();

        saveSettings(gridSize, durationSeconds, colorHelpEnabled, playerName);

        Intent intent = new Intent(this, GameActivity.class);
        intent.putExtra(GameActivity.EXTRA_GRID_SIZE, gridSize);
        intent.putExtra(GameActivity.EXTRA_DURATION_SECONDS, durationSeconds);
        intent.putExtra(GameActivity.EXTRA_COLOR_HELP_ENABLED, colorHelpEnabled);
        intent.putExtra(GameActivity.EXTRA_PLAYER_NAME, playerName);
        startActivity(intent);
        finish();
    }
}
