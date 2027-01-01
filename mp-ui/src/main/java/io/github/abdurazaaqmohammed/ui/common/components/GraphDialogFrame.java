package io.github.abdurazaaqmohammed.ui.common.components;

import android.app.Activity;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Hosts a graph canvas with shared dialog controls and a collapsible detail panel. */
public final class GraphDialogFrame {
    public final Context context;
    public final View root;
    public final TextView summary;
    private final AlertDialog dialog;
    private final TextView detailTitle;
    private final TextView detailText;
    private final View detailCard;

    public GraphDialogFrame(Activity activity, String title, String closeLabel) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        context = builder.getContext();
        root = LayoutInflater.from(context).inflate(R.layout.dialog_graph_frame, null, false);
        builder.setView(root);
        dialog = builder.create();
        TextView heading = root.findViewById(R.id.graphHeading);
        heading.setText(title);
        AppFont.applyTo(heading);
        summary = root.findViewById(R.id.graphSummary);
        AppFont.applyTo(summary);
        detailTitle = root.findViewById(R.id.graphDetailTitle);
        detailText = root.findViewById(R.id.graphDetailText);
        detailCard = root.findViewById(R.id.graphDetailCard);
        MaterialButton close = UiButtons.createIcon(context, R.drawable.ic_close, closeLabel);
        close.setOnClickListener(v -> dialog.dismiss());
        ((FrameLayout) root.findViewById(R.id.graphCloseSlot)).addView(close,
                new FrameLayout.LayoutParams(-1, -1));
    }

    public void setCanvas(View canvas) {
        ((FrameLayout) root.findViewById(R.id.graphCanvasSlot)).addView(canvas,
                new FrameLayout.LayoutParams(-1, -1));
    }

    public void addAction(String label, Runnable action) {
        MaterialButton button = UiButtons.create(context, label, UiButtons.Variant.TEXT);
        AppFont.applyTo(button);
        button.setOnClickListener(v -> action.run());
        ((LinearLayout) root.findViewById(R.id.graphActions)).addView(button);
    }

    public void setHideDetailAction(String label, Runnable action) {
        MaterialButton hide = UiButtons.createIcon(context, R.drawable.ic_close, label);
        hide.setOnClickListener(v -> {
            detailCard.setVisibility(View.GONE);
            action.run();
        });
        ((FrameLayout) root.findViewById(R.id.graphHideSlot)).addView(hide,
                new FrameLayout.LayoutParams(-1, -1));
    }

    public void showDetail(String title, String text) {
        detailTitle.setText(title);
        detailText.setText(text);
        detailCard.setVisibility(View.VISIBLE);
    }

    public void show() {
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.getDecorView().setPadding(0, 0, 0, 0);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        ViewGroup.LayoutParams params = root.getLayoutParams();
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        root.setLayoutParams(params);
    }
}
