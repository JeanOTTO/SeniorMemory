package com.jeanotto.seniormemory;

import android.graphics.Typeface;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Main game screen, played by the elderly person. Receives the grid size,
 * display duration and color-help option chosen in SettingsActivity, then
 * runs the whole game loop (round after round) on its own, without ever
 * navigating back to SettingsActivity.
 *
 * Each round cycles through three phases:
 * 1. MEMORIZE: random unique letters are shown in the grid for a fixed time.
 * 2. QUESTION: letters are hidden and a target letter is asked for.
 * 3. RESULT: the tapped cell is revealed and a big success/failure message is
 * shown, then a new round starts automatically.
 */
public class GameActivity extends AppCompatActivity {

    public static final String EXTRA_GRID_SIZE = "com.jeanotto.seniormemory.EXTRA_GRID_SIZE";
    public static final String EXTRA_DURATION_SECONDS = "com.jeanotto.seniormemory.EXTRA_DURATION_SECONDS";
    public static final String EXTRA_COLOR_HELP_ENABLED = "com.jeanotto.seniormemory.EXTRA_COLOR_HELP_ENABLED";
    public static final String EXTRA_PLAYER_NAME = "com.jeanotto.seniormemory.EXTRA_PLAYER_NAME";

    private static final int DEFAULT_GRID_SIZE = 3;
    private static final int DEFAULT_DURATION_SECONDS = 10;

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final long COUNTDOWN_INTERVAL_MILLIS = 1000;
    private static final long RESULT_DELAY_MILLIS = 4000;
    private static final float MIN_LETTER_TEXT_SIZE_SP = 28f;
    private static final float LETTER_SIZE_TO_CELL_RATIO = 0.8f;
    private static final int MIN_CELL_SIZE_DP = 56;
    private static final int CELL_MARGIN_DP = 8;

    // Result badge: a check/cross glyph shown on top of a cell's colored
    // background, so correct/incorrect is never conveyed by color alone.
    private static final String CHECK_MARK = "✓";
    private static final String CROSS_MARK = "✗";
    private static final float BADGE_TEXT_SIZE_SP = 32f;
    private static final int BADGE_MARGIN_DP = 4;

    // "tailleGeante": target letter size (QUESTION line 2), computed as a
    // multiple of the grid letters' own size and capped so it always fits
    // the fixed-height status zone above the grid (see activity_game.xml:
    // textStatus takes 30% of the screen via layout_weight).
    private static final float TARGET_LETTER_TO_GRID_LETTER_RATIO = 1.5f;
    private static final float TARGET_LETTER_MAX_HEIGHT_RATIO = 0.65f;

    // The memorize countdown "(N)" suffix is scaled down relative to "taille2"
    // (roughly "taille1" or a bit smaller) so it stays discreet next to the
    // main instruction on the same line.
    private static final float MEMORIZE_COUNTDOWN_RELATIVE_SIZE = 0.7f;

    // Fixed palette of 12 well-contrasted colors, and a fixed letter -> color
    // mapping (A=0, B=1, ..., looping every 12 letters) so the association
    // stays the same across rounds and games, letting the player memorize it.
    private static final int[] LETTER_COLORS = {
            0xFFD32F2F, // red
            0xFF1976D2, // blue
            0xFF388E3C, // green
            0xFFF57C00, // orange
            0xFF7B1FA2, // purple
            0xFF00796B, // teal
            0xFF5D4037, // brown
            0xFF303F9F, // indigo
            0xFFC2185B, // pink
            0xFF455A64, // blue grey
            0xFFE64A19, // deep orange
            0xFF512DA8, // deep purple
    };

    private final Random random = new Random();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int gridSize;
    private int displaySeconds;
    private boolean colorHelpEnabled;
    private String playerName;

    private TextView statusText;
    private GridLayout lettersGrid;
    private FrameLayout[] cellContainers;
    private TextView[] cellLetterViews;
    private TextView[] cellBadgeViews;
    private char[] cellLetters;

    // Index of the target cell for the current QUESTION/RESULT phase.
    private int targetIndex;

    // Consecutive wins without a loss; resets to 0 on a loss, and starts at
    // 0 for the whole app run (not persisted across launches).
    private int consecutiveWins = 0;

    private CountDownTimer memorizeTimer;
    private int appliedLetterTextSizePx = -1;

    // Cached once and reused for every result title span (avoids reloading
    // the font resource on each round).
    private Typeface resultTitleTypeface;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game);

        gridSize = getIntent().getIntExtra(EXTRA_GRID_SIZE, DEFAULT_GRID_SIZE);
        displaySeconds = getIntent().getIntExtra(EXTRA_DURATION_SECONDS, DEFAULT_DURATION_SECONDS);
        colorHelpEnabled = getIntent().getBooleanExtra(EXTRA_COLOR_HELP_ENABLED, false);
        String rawPlayerName = getIntent().getStringExtra(EXTRA_PLAYER_NAME);
        playerName = rawPlayerName != null ? rawPlayerName : "";

        statusText = findViewById(R.id.textStatus);
        resultTitleTypeface = ResourcesCompat.getFont(this, R.font.chewy_regular);
        lettersGrid = findViewById(R.id.gridLetters);

        applyBottomSystemBarPadding(findViewById(R.id.gameRoot));
        disableBackNavigation();
        buildGrid();
        setupAutoLetterTextSize();
        startMemorizePhase();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (memorizeTimer != null) {
            memorizeTimer.cancel();
        }
        handler.removeCallbacksAndMessages(null);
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

    /** The elderly player must stay in the game loop: back navigation is disabled. */
    private void disableBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Intentionally does nothing: consumes the back event.
            }
        });
    }

    /**
     * Creates the gridSize x gridSize cells once; their content is updated on
     * every round. Each cell is a small FrameLayout stack: a centered letter
     * TextView, plus a corner badge TextView (hidden until a RESULT phase
     * marks the cell as correct/incorrect).
     */
    private void buildGrid() {
        int cellCount = gridSize * gridSize;
        cellContainers = new FrameLayout[cellCount];
        cellLetterViews = new TextView[cellCount];
        cellBadgeViews = new TextView[cellCount];
        cellLetters = new char[cellCount];

        lettersGrid.removeAllViews();
        lettersGrid.setRowCount(gridSize);
        lettersGrid.setColumnCount(gridSize);

        int minCellSizePx = dpToPx(MIN_CELL_SIZE_DP);
        int cellMarginPx = dpToPx(CELL_MARGIN_DP);
        int badgeMarginPx = dpToPx(BADGE_MARGIN_DP);

        for (int row = 0; row < gridSize; row++) {
            for (int col = 0; col < gridSize; col++) {
                int index = row * gridSize + col;

                TextView letterView = new TextView(this);
                letterView.setGravity(Gravity.CENTER);
                letterView.setTextSize(TypedValue.COMPLEX_UNIT_SP, MIN_LETTER_TEXT_SIZE_SP);
                letterView.setTypeface(Typeface.DEFAULT_BOLD);
                letterView.setTextColor(defaultStatusColor());
                letterView.setLayoutParams(new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

                TextView badgeView = new TextView(this);
                badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, BADGE_TEXT_SIZE_SP);
                badgeView.setTypeface(Typeface.DEFAULT_BOLD);
                badgeView.setVisibility(View.GONE);
                FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
                badgeParams.gravity = Gravity.TOP | Gravity.END;
                badgeParams.setMargins(0, badgeMarginPx, badgeMarginPx, 0);
                badgeView.setLayoutParams(badgeParams);

                FrameLayout cellContainer = new FrameLayout(this);
                cellContainer.setBackgroundResource(R.drawable.bg_letter_cell_selector);
                cellContainer.setMinimumWidth(minCellSizePx);
                cellContainer.setMinimumHeight(minCellSizePx);
                cellContainer.setClickable(false);
                cellContainer.setEnabled(false);
                cellContainer.addView(letterView);
                cellContainer.addView(badgeView);
                cellContainer.setOnClickListener(v -> onCellClicked(index));

                GridLayout.LayoutParams gridParams = new GridLayout.LayoutParams();
                gridParams.width = 0;
                gridParams.height = 0;
                gridParams.rowSpec = GridLayout.spec(row, 1f);
                gridParams.columnSpec = GridLayout.spec(col, 1f);
                gridParams.setMargins(cellMarginPx, cellMarginPx, cellMarginPx, cellMarginPx);
                cellContainer.setLayoutParams(gridParams);

                cellContainers[index] = cellContainer;
                cellLetterViews[index] = letterView;
                cellBadgeViews[index] = badgeView;
                lettersGrid.addView(cellContainer);
            }
        }
    }

    /**
     * Recomputes the letters' text size once the grid cells have their real
     * pixel size, so each letter takes about 80% of its cell. Re-applied on
     * every layout pass (e.g. rotation), but only touches views when the
     * computed size actually changes, to avoid a resize/layout feedback loop.
     */
    private void setupAutoLetterTextSize() {
        lettersGrid.getViewTreeObserver().addOnGlobalLayoutListener(this::applyLetterTextSize);
    }

    private void applyLetterTextSize() {
        int gridWidth = lettersGrid.getWidth();
        int gridHeight = lettersGrid.getHeight();
        if (cellLetterViews == null || gridWidth == 0 || gridHeight == 0) {
            return;
        }

        int cellMarginPx = dpToPx(CELL_MARGIN_DP);
        int cellOuterSizePx = Math.min(gridWidth, gridHeight) / gridSize;
        int cellInnerSizePx = cellOuterSizePx - 2 * cellMarginPx;
        int textSizePx = Math.max((int) (cellInnerSizePx * LETTER_SIZE_TO_CELL_RATIO), spToPx(MIN_LETTER_TEXT_SIZE_SP));

        if (textSizePx == appliedLetterTextSizePx) {
            return;
        }
        appliedLetterTextSizePx = textSizePx;

        for (TextView cell : cellLetterViews) {
            cell.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSizePx);
        }
    }

    /** Phase 1: draw new unique letters, show them all, then count down before hiding them. */
    private void startMemorizePhase() {
        setGridClickable(false);
        resetCellAppearances();
        drawNewLetters();
        revealAllLetters();
        updateStatusText(buildMemorizePrompt(displaySeconds), defaultStatusColor());

        if (memorizeTimer != null) {
            memorizeTimer.cancel();
        }
        memorizeTimer = new CountDownTimer(displaySeconds * 1000L, COUNTDOWN_INTERVAL_MILLIS) {
            @Override
            public void onTick(long millisUntilFinished) {
                long secondsLeft = (millisUntilFinished + COUNTDOWN_INTERVAL_MILLIS - 1) / COUNTDOWN_INTERVAL_MILLIS;
                updateStatusText(buildMemorizePrompt(secondsLeft), defaultStatusColor());
            }

            @Override
            public void onFinish() {
                startQuestionPhase();
            }
        }.start();
    }

    /**
     * Builds the single-line memorize prompt: "Mémorise les lettres ! (N)" at
     * "taille2", with the "(N)" countdown suffix scaled down so it stays
     * discreet next to the main instruction. The whole line sits on the
     * shared statusText, whose gravity="center" already centers a single
     * line vertically in the status zone.
     */
    private CharSequence buildMemorizePrompt(long secondsLeft) {
        String instruction = getString(R.string.memorize_instruction);
        String countdownSuffix = " (" + secondsLeft + ")";
        String fullText = instruction + countdownSuffix;

        SpannableString spannablePrompt = new SpannableString(fullText);
        spannablePrompt.setSpan(
                new AbsoluteSizeSpan(secondaryTextSizePx()),
                0,
                fullText.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannablePrompt.setSpan(
                new StyleSpan(Typeface.BOLD),
                0,
                fullText.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannablePrompt.setSpan(
                new RelativeSizeSpan(MEMORIZE_COUNTDOWN_RELATIVE_SIZE),
                instruction.length(),
                fullText.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return spannablePrompt;
    }

    /** Phase 2: hide every letter (no color hint) and ask for one of them; taps are now accepted. */
    private void startQuestionPhase() {
        hideAllLetters();

        targetIndex = random.nextInt(cellLetters.length);
        char targetLetter = cellLetters[targetIndex];

        updateStatusText(buildQuestionPrompt(targetLetter), defaultStatusColor());

        setGridClickable(true);
    }

    /**
     * Builds the two-line "Trouve la lettre :\nX" prompt: the instruction at
     * "taille2" on the first line, and the target letter at "tailleGeante" on
     * the second line, colored only on that letter when color help is on.
     */
    private CharSequence buildQuestionPrompt(char targetLetter) {
        String instruction = getString(R.string.question_instruction) + "\n";
        String letter = String.valueOf(targetLetter);
        String fullText = instruction + letter;

        SpannableString spannablePrompt = new SpannableString(fullText);

        spannablePrompt.setSpan(
                new StyleSpan(Typeface.BOLD),
                0,
                fullText.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannablePrompt.setSpan(
                new AbsoluteSizeSpan(secondaryTextSizePx()),
                0,
                instruction.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        int letterStart = instruction.length();
        int letterEnd = fullText.length();
        spannablePrompt.setSpan(
                new AbsoluteSizeSpan(computeTargetLetterSizePx()),
                letterStart,
                letterEnd,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (colorHelpEnabled) {
            spannablePrompt.setSpan(
                    new ForegroundColorSpan(colorForLetter(targetLetter)),
                    letterStart,
                    letterEnd,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        return spannablePrompt;
    }

    /**
     * Target letter size: 1.5x the current grid letter size, capped so the
     * instruction line + the letter always fit inside the status zone's real
     * height (statusText itself, since it now owns a fixed 30% weighted
     * area regardless of grid size).
     */
    private int computeTargetLetterSizePx() {
        int gridLetterSizePx = appliedLetterTextSizePx > 0 ? appliedLetterTextSizePx : spToPx(MIN_LETTER_TEXT_SIZE_SP);
        int desiredSizePx = Math.round(gridLetterSizePx * TARGET_LETTER_TO_GRID_LETTER_RATIO);

        int statusZoneHeightPx = statusText.getHeight();
        if (statusZoneHeightPx > 0) {
            int maxSizePx = Math.round(statusZoneHeightPx * TARGET_LETTER_MAX_HEIGHT_RATIO);
            desiredSizePx = Math.min(desiredSizePx, maxSizePx);
        }

        return desiredSizePx;
    }

    /**
     * Phase 3: reveal the tapped cell and highlight it green/red with a
     * check/cross badge; on a wrong answer, the correct cell is highlighted
     * green at the same time so the player sees where it was. Every other
     * cell stays empty. Loops back to phase 1 after a pause.
     */
    private void onCellClicked(int index) {
        setGridClickable(false);

        boolean correct = index == targetIndex;
        if (correct) {
            consecutiveWins++;
            markCellResult(index, true);
            updateStatusText(buildResultMessage(true), ContextCompat.getColor(this, R.color.feedback_correct));
        } else {
            consecutiveWins = 0;
            markCellResult(index, false);
            markCellResult(targetIndex, true);
            updateStatusText(buildResultMessage(false), ContextCompat.getColor(this, R.color.feedback_incorrect));
        }

        handler.postDelayed(this::startMemorizePhase, RESULT_DELAY_MILLIS);
    }

    /**
     * Builds the two-line result message: a bold "tailleResultat" "Bravo !" /
     * "Perdu" title, and a non-bold "taille2" subtitle below (only the win
     * count digits in the victory subtitle stay bold). Same two-line layout
     * and sizes for both outcomes, so victory and failure look consistent.
     */
    private CharSequence buildResultMessage(boolean correct) {
        String title;
        if (correct) {
            title = playerName.isEmpty()
                    ? getString(R.string.result_correct)
                    : getString(R.string.result_correct_with_name_format, playerName);
        } else {
            title = getString(R.string.result_incorrect_title);
        }
        CharSequence subtitle;
        if (correct) {
            subtitle = buildCorrectSubtitle();
        } else {
            subtitle = getString(R.string.result_incorrect_subtitle);
        }

        SpannableStringBuilder builder = new SpannableStringBuilder();
        int titleStart = builder.length();
        builder.append(title);
        int titleEnd = builder.length();
        builder.append("\n");
        int subtitleStart = builder.length();
        builder.append(subtitle);
        int subtitleEnd = builder.length();

        builder.setSpan(new AbsoluteSizeSpan(resultTitleTextSizePx()), titleStart, titleEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.setSpan(new StyleSpan(Typeface.BOLD), titleStart, titleEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (resultTitleTypeface != null) {
            builder.setSpan(new CustomTypefaceSpan(resultTitleTypeface), titleStart, titleEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        builder.setSpan(new AbsoluteSizeSpan(secondaryTextSizePx()), subtitleStart, subtitleEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return builder;
    }

    /**
     * Applies a specific {@link Typeface} instance to a span range. Needed
     * because {@code android.text.style.TypefaceSpan(Typeface)} only exists
     * from API 28, while this app supports minSdkVersion 23.
     */
    private static final class CustomTypefaceSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        CustomTypefaceSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateDrawState(TextPaint textPaint) {
            textPaint.setTypeface(typeface);
        }

        @Override
        public void updateMeasureState(TextPaint textPaint) {
            textPaint.setTypeface(typeface);
        }
    }

    /**
     * Builds the victory subtitle with only the win-count digits bold (the
     * rest of the line, including the "victoire(s)" word, stays regular
     * weight). The plural resource always starts with the number itself
     * ("%1$d victoire(s)"), so its length gives the exact bold range without
     * having to search the assembled sentence for it.
     */
    private CharSequence buildCorrectSubtitle() {
        String numberText = String.valueOf(consecutiveWins);
        String victoryPhrase = getResources().getQuantityString(R.plurals.win_streak_victories, consecutiveWins, consecutiveWins);

        SpannableStringBuilder builder = new SpannableStringBuilder();
        int numberStart = builder.length();
        builder.append(victoryPhrase);
        int numberEnd = numberStart + numberText.length();
        builder.append(getString(R.string.result_correct_subtitle_suffix));

        builder.setSpan(new StyleSpan(Typeface.BOLD), numberStart, numberEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return builder;
    }

    /**
     * Reveals a cell's letter and highlights its background green or red,
     * with a check/cross badge on top so the result is never conveyed by
     * color alone.
     */
    private void markCellResult(int index, boolean correct) {
        showLetterOnCell(index);

        FrameLayout container = cellContainers[index];
        TextView badge = cellBadgeViews[index];

        if (correct) {
            container.setBackgroundResource(R.drawable.bg_letter_cell_correct);
            badge.setText(CHECK_MARK);
            badge.setTextColor(ContextCompat.getColor(this, R.color.feedback_correct));
        } else {
            container.setBackgroundResource(R.drawable.bg_letter_cell_incorrect);
            badge.setText(CROSS_MARK);
            badge.setTextColor(ContextCompat.getColor(this, R.color.feedback_incorrect));
        }
        badge.setVisibility(View.VISIBLE);
    }

    /** Clears any correct/incorrect highlight left over from the previous round. */
    private void resetCellAppearances() {
        for (int i = 0; i < cellContainers.length; i++) {
            cellContainers[i].setBackgroundResource(R.drawable.bg_letter_cell_selector);
            cellBadgeViews[i].setVisibility(View.GONE);
        }
    }

    /** Picks gridSize*gridSize unique letters out of the alphabet, with no duplicate. */
    private void drawNewLetters() {
        List<Character> letters = new ArrayList<>();
        for (char c : ALPHABET.toCharArray()) {
            letters.add(c);
        }
        Collections.shuffle(letters, random);

        for (int i = 0; i < cellLetters.length; i++) {
            cellLetters[i] = letters.get(i);
        }
    }

    private void revealAllLetters() {
        for (int i = 0; i < cellLetters.length; i++) {
            showLetterOnCell(i);
        }
    }

    /** Shows the letter behind a cell, colored per the fixed letter->color map when color help is on. */
    private void showLetterOnCell(int index) {
        char letter = cellLetters[index];
        TextView cell = cellLetterViews[index];
        cell.setText(String.valueOf(letter));
        cell.setTextColor(colorHelpEnabled ? colorForLetter(letter) : defaultStatusColor());
    }

    private void hideAllLetters() {
        for (TextView cell : cellLetterViews) {
            cell.setText("");
            cell.setTextColor(defaultStatusColor());
        }
    }

    private void setGridClickable(boolean clickable) {
        for (FrameLayout container : cellContainers) {
            container.setClickable(clickable);
            container.setEnabled(clickable);
        }
    }

    private void updateStatusText(CharSequence text, int colorInt) {
        statusText.setText(text);
        statusText.setTextColor(colorInt);
    }

    private int defaultStatusColor() {
        return ContextCompat.getColor(this, R.color.status_default);
    }

    /** Fixed mapping: alphabet index modulo the palette size, so it never changes across games. */
    private static int colorForLetter(char letter) {
        int alphabetIndex = letter - 'A';
        return LETTER_COLORS[alphabetIndex % LETTER_COLORS.length];
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    private int spToPx(float sp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics());
    }

    /** "taille2": shared instruction/subtitle text size (see R.dimen.text_size_secondary). */
    private int secondaryTextSizePx() {
        return getResources().getDimensionPixelSize(R.dimen.text_size_secondary);
    }

    /** "tailleResultat": RESULT phase title text size (see R.dimen.text_size_result). */
    private int resultTitleTextSizePx() {
        return getResources().getDimensionPixelSize(R.dimen.text_size_result);
    }
}
