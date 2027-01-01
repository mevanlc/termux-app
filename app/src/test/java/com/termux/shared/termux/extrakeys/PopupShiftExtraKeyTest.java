package com.termux.shared.termux.extrakeys;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;
import com.termux.shared.termux.terminal.io.TerminalExtraKeys;
import com.termux.view.TerminalView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28)
@LooperMode(LooperMode.Mode.PAUSED)
public class PopupShiftExtraKeyTest {
    private final List<String> sent = new ArrayList<>();
    private final Map<SpecialButton, SpecialButtonState> states = ExtraKeysView.getDefaultSpecialButtons();
    private Activity activity;
    private LinearLayout root;
    private TerminalExtraKeys client;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).get();
        activity.setTheme(com.google.android.material.R.style.Theme_MaterialComponents);
        root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        activity.setContentView(root);
        client = new TerminalExtraKeys(new TerminalView(activity, null)) {
            @Override
            protected void onTerminalExtraKeyButtonClick(View view, String key, boolean ctrlDown,
                                                        boolean altDown, boolean shiftDown, boolean fnDown) {
                sent.add((ctrlDown ? "CTRL+" : "") + key);
            }
        };
    }

    private ExtraKeysView panel(String rows) throws Exception {
        ExtraKeysView keys = new ExtraKeysView(activity, null);
        keys.setSpecialButtons(states);
        keys.setExtraKeysViewClient(client);
        keys.setButtonTextAllCaps(false);
        keys.reload(new ExtraKeysInfo(rows, "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES), 100);
        root.addView(keys, new LinearLayout.LayoutParams(300, 100));
        root.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 300, 600);
        return keys;
    }

    private MaterialButton key(ExtraKeysView panel, int index) {
        return (MaterialButton) panel.getChildAt(index);
    }

    private void touch(MaterialButton button, int action, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, 5, y, 0);
        button.dispatchTouchEvent(event);
        event.recycle();
    }

    private void tap(MaterialButton button) {
        touch(button, MotionEvent.ACTION_DOWN, 5);
        touch(button, MotionEvent.ACTION_UP, 5);
    }

    private void swipe(MaterialButton button) {
        touch(button, MotionEvent.ACTION_DOWN, 5);
        touch(button, MotionEvent.ACTION_MOVE, -10);
        touch(button, MotionEvent.ACTION_UP, -10);
    }

    private void idle(long millis) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis));
    }

    private void pauseBetweenGestures() {
        idle(ViewConfiguration.getDoubleTapTimeout() + 1);
    }

    private void assertState(ExtraKeysView keys, MaterialButton shift, boolean active, boolean locked) {
        assertEquals(active, keys.readSpecialButton(SpecialButton.POPUP_SHIFT, false));
        assertNotNull(shift.getIcon());
        assertEquals(active ? keys.getButtonActiveTextColor() : keys.getButtonTextColor(),
            shift.getIconTint().getDefaultColor());
        assertEquals(locked, shift.getStrokeWidth() > 0);
        assertEquals(!active ? "Popup shift off" : locked ? "Popup shift locked" : "Popup shift on",
            shift.getContentDescription());
    }

    @Test
    public void tapSwapsActionsAndConsumesOneShotAfterDispatchingThePopupMacro() throws Exception {
        ExtraKeysView keys = panel("[['POPUP_SHIFT', {key: 'LEFT', display: 'Base', " +
            "popup: {macro: 'CTRL m', display: 'Popup'}}, 'CTRL', 'ESC']]");
        MaterialButton shift = key(keys, 0);
        MaterialButton action = key(keys, 1);

        assertState(keys, shift, false, false);
        tap(shift);
        assertState(keys, shift, true, false);
        assertSame(action, key(keys, 1));
        assertEquals("Popup", action.getText().toString());
        assertEquals("CTRL", key(keys, 2).getText().toString());

        tap(key(keys, 2));
        assertTrue(keys.readSpecialButton(SpecialButton.CTRL, false));
        assertState(keys, shift, true, false);
        tap(action);
        assertEquals(Collections.singletonList("CTRL+m"), sent);
        assertState(keys, shift, false, false);
        assertEquals("Base", action.getText().toString());

        tap(shift);
        tap(key(keys, 3));
        assertEquals(Arrays.asList("CTRL+m", "ESC"), sent);
        assertState(keys, shift, false, false);
    }

    @Test
    public void lockedLayerSwapsTheSwipeActionAndRemainsActiveAcrossKeypresses() throws Exception {
        ExtraKeysView keys = panel("[['POPUP_SHIFT', {key: 'LEFT', popup: 'HOME'}]]");
        MaterialButton shift = key(keys, 0);
        MaterialButton action = key(keys, 1);

        tap(shift);
        tap(shift);
        assertState(keys, shift, true, true);
        assertEquals("HOME", action.getText().toString());
        tap(action);
        swipe(action);
        assertEquals(Arrays.asList("HOME", "LEFT"), sent);
        assertState(keys, shift, true, true);

        pauseBetweenGestures();
        tap(shift);
        assertState(keys, shift, false, false);
        swipe(action);
        assertEquals(Arrays.asList("HOME", "LEFT", "HOME"), sent);
    }

    @Test
    public void longPressLocksAndReleaseDoesNotToggleAgain() throws Exception {
        ExtraKeysView keys = panel("[['POPUP_SHIFT', {key: 'LEFT', popup: 'HOME'}]]");
        MaterialButton shift = key(keys, 0);
        touch(shift, MotionEvent.ACTION_DOWN, 5);
        idle(keys.getLongPressTimeout() + 1);
        assertState(keys, shift, true, true);
        touch(shift, MotionEvent.ACTION_UP, 5);
        assertState(keys, shift, true, true);
        assertEquals("HOME", key(keys, 1).getText().toString());

        touch(shift, MotionEvent.ACTION_DOWN, 5);
        idle(keys.getLongPressTimeout() + 1);
        touch(shift, MotionEvent.ACTION_UP, 5);
        assertState(keys, shift, false, false);
    }

    @Test
    public void cancelledPressAndSwipeWithoutPopupPreserveTheLayer() throws Exception {
        ExtraKeysView keys = panel("[['POPUP_SHIFT', {key: 'LEFT', popup: 'HOME'}, 'ESC']]");
        MaterialButton shift = key(keys, 0);
        tap(shift);
        MaterialButton action = key(keys, 1);
        touch(action, MotionEvent.ACTION_DOWN, 5);
        touch(action, MotionEvent.ACTION_MOVE, -10);
        touch(action, MotionEvent.ACTION_CANCEL, -10);
        swipe(key(keys, 2));
        assertTrue(sent.isEmpty());
        assertState(keys, shift, true, false);
        swipe(action);
        assertEquals(Collections.singletonList("LEFT"), sent);
        assertState(keys, shift, false, false);
    }

    @Test
    public void repeatingShiftedActionKeepsItsIdentityAfterOneShotIsConsumed() throws Exception {
        ExtraKeysView keys = panel("[['POPUP_SHIFT', {key: 'x', popup: 'LEFT'}]]");
        MaterialButton shift = key(keys, 0);
        MaterialButton action = key(keys, 1);
        tap(shift);
        touch(action, MotionEvent.ACTION_DOWN, 5);
        idle(keys.getLongPressTimeout());
        assertEquals(Collections.singletonList("LEFT"), sent);
        assertState(keys, shift, false, false);
        assertEquals("x", action.getText().toString());
        idle(2L * keys.getLongPressRepeatDelay());
        touch(action, MotionEvent.ACTION_UP, 5);
        idle(2L * keys.getLongPressRepeatDelay());
        assertEquals(Collections.nCopies(3, "LEFT"), sent);
        tap(action);
        assertEquals(Arrays.asList("LEFT", "LEFT", "LEFT", "x"), sent);
    }

    @Test
    public void popupShiftCanItselfBeThePopupOrHaveAPopup() throws Exception {
        ExtraKeysView keys = panel("[[{key: 'ESC', popup: 'POPUP_SHIFT'}, " +
            "{key: 'POPUP_SHIFT', popup: 'TAB'}]]");
        MaterialButton first = key(keys, 0);
        MaterialButton second = key(keys, 1);
        assertState(keys, second, false, false);
        swipe(first);
        assertState(keys, first, true, false);
        assertNull(second.getIcon());
        assertEquals("TAB", second.getText().toString());
        pauseBetweenGestures();
        swipe(second);
        assertState(keys, second, false, false);
        assertNull(first.getIcon());
        assertEquals("ESC", first.getText().toString());
        assertTrue(sent.isEmpty());
    }

    @Test
    public void layerAndModifierBindingsAreSharedAcrossPanelsAndPanelRecreation() throws Exception {
        ExtraKeysView first = panel("[['POPUP_SHIFT', 'CTRL']]");
        ExtraKeysView other = panel("[[{key: 'CTRL', popup: 'ALT'}, {key: 'x', popup: 'HOME'}]]");
        MaterialButton shift = key(first, 0);
        MaterialButton modifier = key(other, 0);
        tap(key(first, 1));
        assertEquals(other.getButtonActiveTextColor(), modifier.getCurrentTextColor());
        tap(shift);
        assertEquals("ALT", modifier.getText().toString());
        assertEquals(other.getButtonTextColor(), modifier.getCurrentTextColor());
        tap(modifier);
        assertTrue(other.readSpecialButton(SpecialButton.ALT, false));
        assertState(first, shift, true, false);

        other.releaseSpecialButtons();
        root.removeView(other);
        ExtraKeysView rebuilt = panel("[[{key: 'CTRL', popup: 'ALT'}, {key: 'x', popup: 'HOME'}]]");
        assertEquals("HOME", key(rebuilt, 1).getText().toString());
        assertEquals(rebuilt.getButtonActiveTextColor(), key(rebuilt, 0).getCurrentTextColor());
        tap(key(rebuilt, 1));
        assertEquals(Collections.singletonList("HOME"), sent);
        assertState(first, shift, false, false);
        assertEquals("CTRL", key(rebuilt, 0).getText().toString());
        assertEquals(rebuilt.getButtonActiveTextColor(), key(rebuilt, 0).getCurrentTextColor());
        assertEquals("ALT", modifier.getText().toString());
    }
}
