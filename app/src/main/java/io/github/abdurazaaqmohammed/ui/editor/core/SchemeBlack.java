package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Pure black editor color scheme with Dracula-style syntax colors.
 * The background is #000000 for the pure black app theme.
 */
public class SchemeBlack extends EditorColorScheme {

    public SchemeBlack() {
        super(true);
    }

    @Override
    public void applyDefault() {
        super.applyDefault();
        setColor(ANNOTATION, 0xffbd93f9);
        setColor(FUNCTION_NAME, 0xff50fa7b);
        setColor(IDENTIFIER_NAME, 0xff8be9fd);
        setColor(IDENTIFIER_VAR, 0xfff8f8f2);
        setColor(LITERAL, 0xfff1fa8c);
        setColor(OPERATOR, 0xffff79c6);
        setColor(COMMENT, 0xff6272a4);
        setColor(KEYWORD, 0xffff79c6);
        setColor(WHOLE_BACKGROUND, 0xff000000);
        setColor(COMPLETION_WND_BACKGROUND, 0xff101010);
        setColor(COMPLETION_WND_CORNER, 0xff444444);
        setColor(TEXT_NORMAL, 0xfff8f8f2);
        setColor(LINE_NUMBER_BACKGROUND, 0xff000000);
        setColor(LINE_NUMBER, 0xff6272a4);
        setColor(LINE_NUMBER_CURRENT, 0xffc8c8d0);
        setColor(LINE_DIVIDER, 0xff222222);
        setColor(SCROLL_BAR_THUMB, 0xff44475a);
        setColor(SCROLL_BAR_THUMB_PRESSED, 0xff6272a4);
        setColor(SELECTED_TEXT_BACKGROUND, 0xff44475a);
        setColor(MATCHED_TEXT_BACKGROUND, 0xff32593d);
        setColor(CURRENT_LINE, 0xff16161e);
        setColor(SELECTION_INSERT, 0xffff79c6);
        setColor(SELECTION_HANDLE, 0xffff79c6);
        setColor(BLOCK_LINE, 0xff262626);
        setColor(BLOCK_LINE_CURRENT, 0xdd3a3a3a);
        setColor(NON_PRINTABLE_CHAR, 0xff888888);
        setColor(TEXT_SELECTED, 0xfff8f8f2);
    }
}
