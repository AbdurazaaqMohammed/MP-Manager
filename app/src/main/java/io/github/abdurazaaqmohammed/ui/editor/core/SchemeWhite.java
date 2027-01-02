package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Pure white editor color scheme using MT Manager's default day syntax palette
 * from {@code assets/syntax/init/styles.mtsx} on a {@code #FFFFFF} surface.
 */
public class SchemeWhite extends EditorColorScheme {

    public SchemeWhite() {
        super(false);
    }

    @Override
    public void applyDefault() {
        super.applyDefault();
        setColor(ANNOTATION, 0xff9e880d);
        setColor(FUNCTION_NAME, 0xff083080);
        setColor(IDENTIFIER_NAME, 0xff808000);
        setColor(IDENTIFIER_VAR, 0xff1750eb);
        setColor(LITERAL, 0xff067d17);
        setColor(OPERATOR, 0xff205060);
        setColor(COMMENT, 0xff8c8c8c);
        setColor(KEYWORD, 0xff0033b3);
        setColor(PROBLEM_ERROR, 0xfff50000);
        setColor(WHOLE_BACKGROUND, 0xffffffff);
        setColor(COMPLETION_WND_BACKGROUND, 0xffffffff);
        setColor(COMPLETION_WND_CORNER, 0xffcccccc);
        setColor(TEXT_NORMAL, 0xff000000);
        setColor(LINE_NUMBER_BACKGROUND, 0xffffffff);
        setColor(LINE_NUMBER, 0xff999999);
        setColor(LINE_NUMBER_CURRENT, 0xff333333);
        setColor(LINE_DIVIDER, 0xffe5e5e5);
        setColor(SCROLL_BAR_THUMB, 0x80909090);
        setColor(SCROLL_BAR_THUMB_PRESSED, 0xcc606060);
        setColor(SELECTED_TEXT_BACKGROUND, 0xffa6d2ff);
        setColor(MATCHED_TEXT_BACKGROUND, 0x403399ff);
        setColor(CURRENT_LINE, 0xfff2f6fc);
        setColor(SELECTION_INSERT, 0xff0033b3);
        setColor(SELECTION_HANDLE, 0xff0033b3);
        setColor(BLOCK_LINE, 0xffd8dfea);
        setColor(BLOCK_LINE_CURRENT, 0xff5b78c7);
        setColor(NON_PRINTABLE_CHAR, 0xffbbbbbb);
        setColor(TEXT_SELECTED, 0xff000000);
    }
}
