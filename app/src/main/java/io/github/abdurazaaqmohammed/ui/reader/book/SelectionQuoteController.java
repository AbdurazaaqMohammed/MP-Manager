package io.github.abdurazaaqmohammed.ui.reader.book;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** WebView text-selection ActionMode hook and selection-to-quote capture. */
public final class SelectionQuoteController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;
    private final Handler handler = AppExecutors.mainHandler();

    boolean selectionActive;

    SelectionQuoteController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    private void addQuoteItem(ActionMode mode, Menu menu) {
        if (menu.findItem(ReaderChromeController.MENU_ID_SELECTION_QUOTE) != null) return;
        MenuItem item = menu.add(Menu.NONE, ReaderChromeController.MENU_ID_SELECTION_QUOTE, Menu.NONE,
                R.string.reader_add_quote);
        item.setIcon(android.R.drawable.ic_menu_edit);
        item.setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS);
        item.setContentDescription(host.getString(R.string.reader_add_quote));
        item.setOnMenuItemClickListener(menuItem -> {
            captureSelectionThenQuote(mode);
            return true;
        });
    }

    /**
     * The WebView selection ActionMode is created through the window
     * callback; wrapping it lets us add our item during creation, before
     * the floating toolbar is presented (adding it later, from
     * onActionModeStarted, does not reach the presented menu).
     */
    void installSelectionMenuHook() {
        Window.Callback original = host.getWindow().getCallback();
        if (original instanceof SelectionMenuCallback) return;
        host.getWindow().setCallback(new SelectionMenuCallback(original));
    }

    final class SelectionMenuCallback implements Window.Callback {
        private final Window.Callback delegate;

        SelectionMenuCallback(Window.Callback delegate) {
            this.delegate = delegate;
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
            return delegate.onWindowStartingActionMode(wrapSelectionCallback(callback));
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
            return delegate.onWindowStartingActionMode(wrapSelectionCallback(callback), type);
        }

        private ActionMode.Callback wrapSelectionCallback(ActionMode.Callback callback) {
            return new ActionMode.Callback2() {
                @Override
                public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                    boolean created = callback.onCreateActionMode(mode, menu);
                    selectionActive = true;
                    addQuoteItem(mode, menu);
                    return created;
                }

                @Override
                public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                    addQuoteItem(mode, menu);
                    return callback.onPrepareActionMode(mode, menu);
                }

                @Override
                public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                    return callback.onActionItemClicked(mode, item);
                }

                @Override
                public void onDestroyActionMode(ActionMode mode) {
                    selectionActive = false;
                    callback.onDestroyActionMode(mode);
                }

                @Override
                public void onGetContentRect(ActionMode mode, View view, Rect outRect) {
                    if (callback instanceof ActionMode.Callback2) {
                        ((ActionMode.Callback2) callback).onGetContentRect(mode, view, outRect);
                    }
                }
            };
        }

        @Override
        public void onActionModeStarted(ActionMode mode) {
            delegate.onActionModeStarted(mode);
        }

        @Override
        public void onActionModeFinished(ActionMode mode) {
            delegate.onActionModeFinished(mode);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            return delegate.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchKeyShortcutEvent(KeyEvent event) {
            return delegate.dispatchKeyShortcutEvent(event);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            return delegate.dispatchTouchEvent(event);
        }

        @Override
        public boolean dispatchTrackballEvent(MotionEvent event) {
            return delegate.dispatchTrackballEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return delegate.dispatchGenericMotionEvent(event);
        }

        @Override
        public boolean dispatchPopulateAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) {
            return delegate.dispatchPopulateAccessibilityEvent(event);
        }

        @Override
        public View onCreatePanelView(int featureId) {
            return delegate.onCreatePanelView(featureId);
        }

        @Override
        public boolean onCreatePanelMenu(int featureId, Menu menu) {
            return delegate.onCreatePanelMenu(featureId, menu);
        }

        @Override
        public boolean onPreparePanel(int featureId, View view, Menu menu) {
            return delegate.onPreparePanel(featureId, view, menu);
        }

        @Override
        public boolean onMenuOpened(int featureId, Menu menu) {
            return delegate.onMenuOpened(featureId, menu);
        }

        @Override
        public boolean onMenuItemSelected(int featureId, MenuItem item) {
            return delegate.onMenuItemSelected(featureId, item);
        }

        @Override
        public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) {
            delegate.onWindowAttributesChanged(attrs);
        }

        @Override
        public void onContentChanged() {
            delegate.onContentChanged();
        }

        @Override
        public void onWindowFocusChanged(boolean hasWindowFocus) {
            delegate.onWindowFocusChanged(hasWindowFocus);
        }

        @Override
        public void onAttachedToWindow() {
            delegate.onAttachedToWindow();
        }

        @Override
        public void onDetachedFromWindow() {
            delegate.onDetachedFromWindow();
        }

        @Override
        public void onPanelClosed(int featureId, Menu menu) {
            delegate.onPanelClosed(featureId, menu);
        }

        @Override
        public boolean onSearchRequested() {
            return delegate.onSearchRequested();
        }

        @Override
        public boolean onSearchRequested(android.view.SearchEvent searchEvent) {
            return delegate.onSearchRequested(searchEvent);
        }
    }

    /**
     * Adds an "Add quote" item to the selection ActionMode, started by the
     * WebView when the user selects text. Page JavaScript stays disabled;
     * the selection text is read back through evaluateJavascript with a
     * copy-to-clipboard fallback (see captureSelectionThenQuote).
     */
    void onActionModeStarted(ActionMode mode) {
        selectionActive = true;
        addQuoteItem(mode, mode.getMenu());
        mode.invalidate();
    }

    void onActionModeFinished(ActionMode mode) {
        selectionActive = false;
    }

    void captureSelectionThenQuote(ActionMode mode) {
        if (host.web.webView == null) {
            if (mode != null) mode.finish();
            return;
        }
        AtomicBoolean responded = new AtomicBoolean(false);
        boolean evaluated = false;
        try {
            host.web.webView.evaluateJavascript("window.getSelection().toString()", value -> {
                responded.set(true);
                String text = decodeJsString(value);
                if (!text.isEmpty()) {
                    if (mode != null) mode.finish();
                    host.marks.showAddQuoteDialog(text);
                } else if (mode != null) {
                    copySelectionViaMenu(mode);
                } else {
                    host.marks.showAddQuoteDialog(host.marks.currentExcerpt());
                }
            });
            evaluated = true;
        } catch (Exception ignored) {
            evaluated = false;
        }
        if (!evaluated) {
            if (mode != null) {
                copySelectionViaMenu(mode);
            } else {
                host.marks.showAddQuoteDialog(host.marks.currentExcerpt());
            }
            return;
        }
        // With page JavaScript disabled the evaluation callback may never
        // fire; fall back to the clipboard path instead of hanging.
        handler.postDelayed(() -> {
            if (responded.get() || session.destroyed) return;
            if (mode != null) {
                copySelectionViaMenu(mode);
            } else {
                host.marks.showAddQuoteDialog(host.marks.currentExcerpt());
            }
        }, 300);
    }

    private void copySelectionViaMenu(ActionMode mode) {
        String before = clipboardSelectionText();
        try {
            mode.getMenu().performIdentifierAction(android.R.id.copy, 0);
        } catch (Exception ignored) {
        }
        pollClipboardForCopy(mode, before, SystemClock.uptimeMillis() + 3000);
    }

    private void pollClipboardForCopy(ActionMode mode, String before, long deadlineMs) {
        String text = clipboardSelectionText();
        boolean changed = !text.equals(before);
        if (!changed && SystemClock.uptimeMillis() < deadlineMs && !session.destroyed) {
            handler.postDelayed(() -> pollClipboardForCopy(mode, before, deadlineMs), 60);
            return;
        }
        mode.finish();
        host.marks.showAddQuoteDialog(text.isEmpty() ? host.marks.currentExcerpt() : text);
    }

    private String clipboardSelectionText() {
        try {
            ClipboardManager manager = host.getSystemService(ClipboardManager.class);
            if (manager == null || !manager.hasPrimaryClip()) return "";
            ClipData clip = manager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence text = clip.getItemAt(0).coerceToText(host);
            return text == null ? "" : text.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String decodeJsString(String value) {
        if (value == null || value.isEmpty() || "null".equals(value)) return "";
        try {
            return new org.json.JSONArray("[" + value + "]").optString(0, "");
        } catch (Exception e) {
            String trimmed = value.trim();
            if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                return trimmed.substring(1, trimmed.length() - 1);
            }
            return "";
        }
    }
}
