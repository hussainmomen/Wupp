package com.wa.beastclient.ui.components;

import android.view.KeyEvent;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;

import java.util.ArrayDeque;

/**
 * Keeps the keyboard's view of a text field in step with the edits it just made.
 *
 * Compose's hoisted-value text fields ({@code BasicTextField(value = ..., onValueChange = ...)})
 * apply what the app hands back on a later frame. Some keyboards ask the field for the text before
 * the cursor right after deleting a character; the field still answers with the text from before
 * that deletion, so the keyboard deletes one character too many. In Arabic that shows up as the
 * space between two words vanishing along with the letter the user meant to remove:
 * "احمد هياكلت" -> "احمدهياكل".
 *
 * This wrapper answers those reads from a copy of the text that moves with the keyboard's own
 * edits, so a read can never come back stale. When the app itself changes the text (a cleared
 * draft, an emoji inserted by the in-app dock, a restored draft) the copy is rebuilt from the
 * field, so it cannot drift.
 */
final class FreshTextInputConnection extends InputConnectionWrapper {

    /** How much text on each side of the cursor is copied when the field is read back. */
    private static final int READ_WINDOW = 4096;

    /** How many pre-edit snapshots are kept to recognise a stale read from the field. */
    private static final int RECENT_EDITS = 4;

    private final StringBuilder mirror = new StringBuilder();
    private final ArrayDeque<String> recentEdits = new ArrayDeque<>();
    private int selStart = 0;
    private int selEnd = 0;
    private boolean seeded = false;

    FreshTextInputConnection(InputConnection target) {
        super(target, false);
    }

    // ---------------------------------------------------------------- mirror bookkeeping

    private String fieldTextBefore() {
        CharSequence cs = super.getTextBeforeCursor(READ_WINDOW, 0);
        return cs == null ? "" : cs.toString();
    }

    private String fieldSelected() {
        CharSequence cs = super.getSelectedText(0);
        return cs == null ? "" : cs.toString();
    }

    private String fieldTextAfter() {
        CharSequence cs = super.getTextAfterCursor(READ_WINDOW, 0);
        return cs == null ? "" : cs.toString();
    }

    private void adoptField(String before, String selected, String after) {
        mirror.setLength(0);
        mirror.append(before).append(selected).append(after);
        selStart = before.length();
        selEnd = before.length() + selected.length();
    }

    private void ensureSeeded() {
        if (seeded) return;
        seeded = true;
        adoptField(fieldTextBefore(), fieldSelected(), fieldTextAfter());
        recentEdits.clear();
    }

    /**
     * Follows the field when the app itself changed the text. Two cases are not the app changing
     * anything: the field already agreeing with the mirror, and the field still holding text from
     * before an edit the keyboard already made. Neither may overwrite the mirror's text.
     */
    private void resync() {
        String before = fieldTextBefore();
        String selected = fieldSelected();
        String after = fieldTextAfter();
        String fieldText = before + selected + after;

        if (fieldText.contentEquals(mirror)) {
            // In step. Adopt the field's selection: the user may have tapped somewhere else.
            selStart = before.length();
            selEnd = before.length() + selected.length();
            return;
        }
        if (recentEdits.contains(fieldText)) {
            // Stale read: the field has not caught up with an edit already applied here.
            return;
        }
        // The app changed the text itself.
        adoptField(before, selected, after);
        recentEdits.clear();
    }

    private void noteEdit() {
        recentEdits.addLast(mirror.toString());
        while (recentEdits.size() > RECENT_EDITS) recentEdits.removeFirst();
    }

    private int selectionLow() {
        int low = Math.min(selStart, selEnd);
        return Math.max(0, Math.min(low, mirror.length()));
    }

    private int selectionHigh() {
        int high = Math.max(selStart, selEnd);
        return Math.max(0, Math.min(high, mirror.length()));
    }

    private void setCursor(int position) {
        selStart = position;
        selEnd = position;
    }

    private void replaceSelection(CharSequence text, int newCursorPosition) {
        String insert = text == null ? "" : text.toString();
        int low = selectionLow();
        int high = selectionHigh();
        mirror.replace(low, high, insert);
        int end = low + insert.length();
        int cursor = newCursorPosition > 0 ? end + newCursorPosition - 1 : low + newCursorPosition;
        setCursor(Math.max(0, Math.min(cursor, mirror.length())));
    }

    private void deleteBackward() {
        int low = selectionLow();
        int high = selectionHigh();
        if (high > low) {
            mirror.delete(low, high);
            setCursor(low);
        } else if (low > 0) {
            int from = mirror.offsetByCodePoints(low, -1);
            mirror.delete(from, low);
            setCursor(from);
        }
    }

    private void deleteForward() {
        int low = selectionLow();
        int high = selectionHigh();
        if (high > low) {
            mirror.delete(low, high);
            setCursor(low);
        } else if (high < mirror.length()) {
            int to = mirror.offsetByCodePoints(high, 1);
            mirror.delete(high, to);
        }
    }

    // ---------------------------------------------------------------- reads

    @Override
    public CharSequence getTextBeforeCursor(int n, int flags) {
        ensureSeeded();
        resync();
        int low = selectionLow();
        if (n <= 0 || low <= 0) return "";
        int count = Math.min(n, mirror.codePointCount(0, low));
        int from = mirror.offsetByCodePoints(low, -count);
        return mirror.substring(from, low);
    }

    @Override
    public CharSequence getTextAfterCursor(int n, int flags) {
        ensureSeeded();
        resync();
        int high = selectionHigh();
        if (n <= 0 || high >= mirror.length()) return "";
        int count = Math.min(n, mirror.codePointCount(high, mirror.length()));
        int to = mirror.offsetByCodePoints(high, count);
        return mirror.substring(high, to);
    }

    @Override
    public CharSequence getSelectedText(int flags) {
        ensureSeeded();
        resync();
        int low = selectionLow();
        int high = selectionHigh();
        if (low == high) return null;
        return mirror.substring(low, high);
    }

    // ---------------------------------------------------------------- edits

    @Override
    public boolean setSelection(int start, int end) {
        ensureSeeded();
        resync();
        selStart = Math.max(0, Math.min(start, mirror.length()));
        selEnd = Math.max(0, Math.min(end, mirror.length()));
        return super.setSelection(start, end);
    }

    @Override
    public boolean commitText(CharSequence text, int newCursorPosition) {
        ensureSeeded();
        resync();
        noteEdit();
        replaceSelection(text, newCursorPosition);
        return super.commitText(text, newCursorPosition);
    }

    @Override
    public boolean setComposingText(CharSequence text, int newCursorPosition) {
        ensureSeeded();
        resync();
        noteEdit();
        replaceSelection(text, newCursorPosition);
        return super.setComposingText(text, newCursorPosition);
    }

    @Override
    public boolean deleteSurroundingText(int beforeLength, int afterLength) {
        ensureSeeded();
        resync();
        noteEdit();
        int low = selectionLow();
        int high = selectionHigh();
        int from = Math.max(0, low - Math.max(0, beforeLength));
        int to = Math.min(mirror.length(), high + Math.max(0, afterLength));
        if (to > from) mirror.delete(from, to);
        setCursor(from);
        return super.deleteSurroundingText(beforeLength, afterLength);
    }

    @Override
    public boolean deleteSurroundingTextInCodePoints(int beforeLength, int afterLength) {
        ensureSeeded();
        resync();
        noteEdit();
        int low = selectionLow();
        int high = selectionHigh();
        int beforeCount = Math.min(Math.max(0, beforeLength), mirror.codePointCount(0, low));
        int from = mirror.offsetByCodePoints(low, -beforeCount);
        int afterCount = Math.min(Math.max(0, afterLength), mirror.codePointCount(high, mirror.length()));
        int to = mirror.offsetByCodePoints(high, afterCount);
        if (to > from) mirror.delete(from, to);
        setCursor(from);
        return super.deleteSurroundingTextInCodePoints(beforeLength, afterLength);
    }

    @Override
    public boolean sendKeyEvent(KeyEvent event) {
        ensureSeeded();
        resync();
        if (event != null && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_DEL) {
                noteEdit();
                deleteBackward();
            } else if (event.getKeyCode() == KeyEvent.KEYCODE_FORWARD_DEL) {
                noteEdit();
                deleteForward();
            }
        }
        return super.sendKeyEvent(event);
    }
}
