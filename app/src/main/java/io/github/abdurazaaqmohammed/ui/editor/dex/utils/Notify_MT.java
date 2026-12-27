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



package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import android.R;
import android.content.Context;
import android.view.WindowManager;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/*
Author @developer-krushna
*/

public class Notify_MT {
	
	public static int cornerRadius = 20;
	
	
	public static void Notify(Context context, String title_mt, String message_mt, String cancel_mt) {
		try {
			final MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
			builder.setTitle(title_mt);
			builder.setMessage(message_mt);
			builder.setPositiveButton(cancel_mt, (dia, which) -> {
                // nothing
            });

			final AlertDialog alert = DialogUtil.showHorizontal(builder);
			applyChrome(alert);
			final TextView message = alert.findViewById(R.id.message);
			if (message != null) {
				message.setTextIsSelectable(true);
			}
		} catch (WindowManager.BadTokenException e) {
			e.printStackTrace();
		}
	}


	public static void Dlg_Style(MaterialAlertDialogBuilder dialog){
		try{
			applyChrome(DialogUtil.showHorizontal(dialog));
		} catch (WindowManager.BadTokenException ignored){

		}

	}

	// Inflated dialog title/message/buttons bypass the activity inflater's
	// app-font factory, so apply it explicitly. No-op without a custom font.
	private static void applyChrome(AlertDialog dialog) {
		if (dialog == null) return;
		AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
		AppFont.applyTo(dialog.findViewById(android.R.id.message));
		AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
		AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
		AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
	}
}
