package com.termux.shared.termux.terminal.io;

import android.app.Application;
import android.view.View;

import com.termux.shared.termux.extrakeys.ExtraKeyButton;
import com.termux.shared.termux.extrakeys.ExtraKeysConstants;
import com.termux.shared.termux.extrakeys.ExtraKeysInfo;
import com.termux.shared.termux.extrakeys.ExtraKeysLayout;
import com.termux.view.TerminalView;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28)
public class TerminalExtraKeysMacroTest {
    private final List<String> sentKeys = new ArrayList<>();
    private TerminalExtraKeys client;

    @Before
    public void setUp() {
        client = new TerminalExtraKeys(new TerminalView(RuntimeEnvironment.getApplication(), null)) {
            @Override
            protected void onTerminalExtraKeyButtonClick(View view, String key, boolean ctrlDown,
                                                        boolean altDown, boolean shiftDown, boolean fnDown) {
                sentKeys.add((ctrlDown ? "CTRL+" : "") + (altDown ? "ALT+" : "") +
                    (shiftDown ? "SHIFT+" : "") + (fnDown ? "FN+" : "") + key);
            }
        };
    }

    private ExtraKeyButton button(String field, String value) throws JSONException {
        return new ExtraKeyButton(new JSONObject().put(field, value),
            ExtraKeysInfo.getCharDisplayMapForStyle("default"), ExtraKeysConstants.CONTROL_CHARS_ALIASES);
    }

    private void execute(ExtraKeyButton button) {
        client.onExtraKeyButtonClick(null, button, null);
    }

    @Test
    public void repeatedLeftKeysPreserveTheSurroundingMacro() throws JSONException {
        execute(button("macro", "ESC LEFT :q! LEFT:46 CTRL m"));

        List<String> expected = new ArrayList<>(Arrays.asList("ESC", "LEFT", ":q!"));
        expected.addAll(Collections.nCopies(46, "LEFT"));
        expected.add("CTRL+m");
        assertEquals(expected, sentKeys);
    }

    @Test
    public void aliasesAndDefaultLabelsRetainCompactRepeatCounts() throws JSONException {
        ExtraKeyButton button = button("macro", "LT:3 RETURN:1");
        assertEquals("LEFT:3 ENTER:1", button.getKey());
        assertEquals("←:3 ↲:1", button.getDisplay());
        execute(button);
        assertEquals(Arrays.asList("LEFT", "LEFT", "LEFT", "ENTER"), sentKeys);
    }

    @Test
    public void repetitionAlsoWorksForLiteralTextAndColons() throws JSONException {
        execute(button("macro", "ab:2 😺:2 ::2 :q!"));
        assertEquals(Arrays.asList("ab", "ab", "😺", "😺", ":", ":", ":q!"), sentKeys);
    }

    @Test
    public void modifiersBehaveAsIfTheRepeatedTokensWereWrittenOut() throws JSONException {
        execute(button("macro", "CONTROL:2 ALT SHFT FUNCTION LEFT:3 RIGHT"));
        assertEquals(Arrays.asList("CTRL+ALT+SHIFT+FN+LEFT", "LEFT", "LEFT", "RIGHT"), sentKeys);
    }

    @Test
    public void zeroCountsSkipTokensWithoutConsumingModifiers() throws JSONException {
        execute(button("macro", "CTRL LEFT:0 m ALT:0 RIGHT:1"));
        assertEquals(Arrays.asList("CTRL+m", "RIGHT"), sentKeys);
    }

    @Test
    public void popupMacrosWorkInBothLayoutFormatsAndKeepCustomLabels() throws JSONException {
        String rows = "[[{key: 'ESC', popup: {macro: 'LT:2', display: 'Back'}}]]";
        for (String json : Arrays.asList(rows, "{main: {keys: " + rows + "}}")) {
            ExtraKeysLayout layout = new ExtraKeysLayout(json, "default", ExtraKeysConstants.CONTROL_CHARS_ALIASES);
            ExtraKeyButton popup = layout.getPanel(0).getExtraKeysInfo().getMatrix()[0][0].getPopup();
            assertEquals("Back", popup.getDisplay());
            execute(popup);
        }
        assertEquals(Collections.nCopies(4, "LEFT"), sentKeys);
    }

    @Test
    public void ordinaryKeysAndNonDecimalSuffixesRemainLiteral() throws JSONException {
        execute(button("key", "LEFT:3"));
        execute(button("macro", "LEFT:-2 LEFT:+2 LEFT:two LEFT: :46"));
        assertEquals(Arrays.asList("LEFT:3", "LEFT:-2", "LEFT:+2", "LEFT:two", "LEFT:", ":46"), sentKeys);
    }

    @Test
    public void largeCountsAreStoredWithoutExpandingTheMacro() throws JSONException {
        ExtraKeyButton button = button("macro", "LEFT:2147483647");
        assertEquals("LEFT:2147483647", button.getKey());
        assertEquals("←:2147483647", button.getDisplay());
        assertEquals(1, button.getMacroKeys().size());
        assertEquals(Integer.MAX_VALUE, button.getMacroKeys().get(0).getRepeatCount());
        assertThrows(JSONException.class, () -> button("macro", "LEFT:2147483648"));
    }
}
