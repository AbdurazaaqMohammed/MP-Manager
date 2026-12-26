/*
* Dex-Editor-Android an Advanced Dex Editor for Android 
* Copyright 2024-25, developer-krushna
*
* Redistribution and use in source and binary forms, with or without
* modification, are permitted provided that the following conditions are
* met:
*
*     * Redistributions of source code must retain the above copyright
* notice, this list of conditions and the following disclaimer.
*     * Redistributions in binary form must reproduce the above
* copyright notice, this list of conditions and the following disclaimer
* in the documentation and/or other materials provided with the
* distribution.
*     * Neither the name of developer-krushna nor the names of its
* contributors may be used to endorse or promote products derived from
* this software without specific prior written permission.
*
* THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
* "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
* LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
* A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
* OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
* SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
* LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
* DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
* THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
* (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
* OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


*     Please contact Krushna by email mt.modder.hub@gmail.com if you need
*     additional information or have any questions
*/

package io.github.abdurazaaqmohammed.ui.editor.dex.views;

import android.animation.LayoutTransition;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;
import android.widget.ListView;

import androidx.annotation.NonNull;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion;
import io.github.rosemoe.sora.widget.component.CompletionLayout;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
/*
Author @developer-krushna
Thanks to @AndroidPrime
*/
public class CustomCompletionLayout implements CompletionLayout {
	
	private ListView listView;
	private LinearLayout rootView;
	private EditorAutoCompletion editorAutoCompletion;
	
	private boolean enabledAnimation = false;

	// The inflate context is the hosting editor activity; route through
	// MpFeedback anchored at its bottom bar when present. The Context
	// overload Toasts for non-activity contexts.
	private static void feedback(Context context, CharSequence message) {
		android.app.Activity activity = asActivity(context);
		if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
			MpFeedback.show(activity, message, activity.findViewById(
					io.github.abdurazaaqmohammed.MPManager.R.id.bottomBar));
		} else {
			// Non-activity context: MpFeedback's Context overload Toasts.
			MpFeedback.show(context, message, null);
		}
	}

	private static android.app.Activity asActivity(Context context) {
		Context current = context;
		while (current instanceof android.content.ContextWrapper wrapper) {
			if (current instanceof android.app.Activity activity) return activity;
			current = wrapper.getBaseContext();
		}
		return current instanceof android.app.Activity activity ? activity : null;
	}

	@Override
	public void setEditorCompletion(@NonNull EditorAutoCompletion completion) {
		editorAutoCompletion = completion;
	}
	
	@Override
	public void setEnabledAnimation(boolean enabledAnimation) {
		this.enabledAnimation = enabledAnimation;
		
		if (enabledAnimation) {
			LayoutTransition transition = new LayoutTransition();
			transition.enableTransitionType(LayoutTransition.CHANGING);
			transition.enableTransitionType(LayoutTransition.APPEARING);
			transition.enableTransitionType(LayoutTransition.DISAPPEARING);
			transition.enableTransitionType(LayoutTransition.CHANGE_APPEARING);
			transition.enableTransitionType(LayoutTransition.CHANGE_DISAPPEARING);
			transition.addTransitionListener(new LayoutTransition.TransitionListener() {
				@Override
				public void startTransition(LayoutTransition transition, ViewGroup container, View view, int transitionType) {
					// No implementation needed
				}
				
				@Override
				public void endTransition(LayoutTransition transition, ViewGroup container, View view, int transitionType) {
					if (view == listView) {
						view.requestLayout();
					}
				}
			});
			rootView.setLayoutTransition(transition);
			listView.setLayoutTransition(transition);
		} else {
			rootView.setLayoutTransition(null);
			listView.setLayoutTransition(null);
		}
	}
	
	@NonNull
	@Override
	public View inflate(@NonNull Context context) {
		LinearLayout rootLayout = new LinearLayout(context);
		rootView = rootLayout;
		listView = new ListView(context);
		
		rootLayout.setOrientation(LinearLayout.VERTICAL);
		setEnabledAnimation(false);
		
		rootLayout.addView(listView, new LinearLayout.LayoutParams(-1, -1));
		
		// Setup initial background using theme surface so light/dark never flashes white
		GradientDrawable gd = new GradientDrawable();
		gd.setCornerRadius(0);
		gd.setColor(ThemeRegistry.elevatedSurfaceColor(context));
		rootLayout.setBackground(gd);
		
		setRootViewOutlineProvider(rootView);
		
		listView.setDividerHeight(2);
		
		// Traditional click listener instead of lambda
		listView.setOnItemClickListener((parent, view, position, id) -> {
            try {
                Haptics.perform(view,
                        Haptics.Event.ACTION);
                editorAutoCompletion.select(position);
            } catch (Exception e) {
                e.printStackTrace(System.err);
                feedback(context, e.toString());
            }
        });
		
		return rootLayout;
	}
	
	@Override
	public void onApplyColorScheme(@NonNull EditorColorScheme colorScheme) {
		GradientDrawable gd = new GradientDrawable();
		gd.setCornerRadius(0);
		gd.setStroke(1, colorScheme.getColor(EditorColorScheme.COMPLETION_WND_CORNER));
		gd.setColor(colorScheme.getColor(EditorColorScheme.COMPLETION_WND_BACKGROUND));
		rootView.setBackground(gd);
		
		setRootViewOutlineProvider(rootView);
	}
	
	@Override
	public void setLoading(boolean state) {
		// No progress bar implementation
	}
	
	@NonNull
	@Override
	public ListView getCompletionList() {
		return listView;
	}
	
	private void performScrollList(int offset) {
		ListView adpView = getCompletionList();        
		long down = SystemClock.uptimeMillis();
		
		MotionEvent ev = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 0, 0, 0);
		adpView.onTouchEvent(ev);
		ev.recycle();
		
		ev = MotionEvent.obtain(down, down, MotionEvent.ACTION_MOVE, 0, offset, 0);
		adpView.onTouchEvent(ev);
		ev.recycle();
		
		ev = MotionEvent.obtain(down, down, MotionEvent.ACTION_CANCEL, 0, offset, 0);
		adpView.onTouchEvent(ev);
		ev.recycle();
	}
	
	private void setRootViewOutlineProvider(View rootView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            rootView.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 0);
                }
  				});
			rootView.setClipToOutline(true);
		}
	}
	
	@Override
	public void ensureListPositionVisible(int position, int increment) {
		listView.post(() -> {
			if (position == 0 && increment == 0) {
				listView.setSelectionFromTop(0, 0);
				return;
			}
			int upScrolls = 0;
			int step = increment != 0 ? Math.abs(increment) / 2 : 20;
			while (listView.getFirstVisiblePosition() + 1 > position && listView.canScrollList(-1) && upScrolls < 30) {
				performScrollList(step);
				upScrolls++;
			}
			int downScrolls = 0;
			while (listView.getLastVisiblePosition() - 1 < position && listView.canScrollList(1) && downScrolls < 30) {
				performScrollList(-step);
				downScrolls++;
			}
			if (listView.getFirstVisiblePosition() > position || listView.getLastVisiblePosition() < position) {
				listView.setSelection(position);
			}
		});
	}
}
