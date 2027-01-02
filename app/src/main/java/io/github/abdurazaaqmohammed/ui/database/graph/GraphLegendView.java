package io.github.abdurazaaqmohammed.ui.database.graph;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.database.graph.GraphMetrics;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/** Compact legend for cards, edge markers, and inferred relations. */
public final class GraphLegendView extends View {

    private static final float TEXT_SIZE_SP = 10f;
    private static final float HEIGHT_DP = 30f;
    private static final float PADDING_H_DP = 12f;
    private static final float ITEM_GAP_DP = 14f;
    private static final float ICON_GAP_DP = 4f;
    private static final float CROW_WIDTH_DP = 18f;
    private static final float BAR_WIDTH_DP = 18f;
    private static final float DASH_WIDTH_DP = 22f;

    private final GraphPalette palette;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final Typeface regularTypeface;
    private final Typeface boldTypeface;
    private final String primaryLabel;
    private final String foreignLabel;
    private final String manyLabel;
    private final String oneLabel;
    private final String inferredLabel;
    private final float itemGapPx;

    public GraphLegendView(Context context) {
        this(context, null);
    }

    public GraphLegendView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        palette = new GraphPalette(this);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        Typeface base = AppFont.typeface(context);
        if (base != null) {
            regularTypeface = base;
            boldTypeface = Typeface.create(base, Typeface.BOLD);
        } else {
            regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL);
            boldTypeface = Typeface.create("sans-serif", Typeface.BOLD);
        }
        primaryLabel = context.getString(R.string.database_field_primary);
        foreignLabel = context.getString(R.string.sqlite_graph_legend_fk);
        manyLabel = context.getString(R.string.sqlite_graph_legend_many);
        oneLabel = context.getString(R.string.sqlite_graph_legend_one);
        inferredLabel = context.getString(R.string.sqlite_graph_legend_inferred);
        itemGapPx = dp(ITEM_GAP_DP);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float width = dp(PADDING_H_DP * 2f) + measureItem("PK", primaryLabel)
                + itemGapPx + measureItem("FK", foreignLabel)
                + itemGapPx + measureIconItem(dp(CROW_WIDTH_DP), manyLabel)
                + itemGapPx + measureIconItem(dp(BAR_WIDTH_DP), oneLabel)
                + itemGapPx + measureIconItem(dp(DASH_WIDTH_DP), inferredLabel);
        int measuredWidth = resolveSize((int) Math.ceil(width), widthMeasureSpec);
        int measuredHeight = resolveSize((int) Math.ceil(dp(HEIGHT_DP)), heightMeasureSpec);
        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(palette.canvas);
        float d = dp(1f);
        float centerY = getHeight() / 2f;
        float x = dp(PADDING_H_DP);
        x = drawPillItem(canvas, "PK", primaryLabel, x, centerY, d,
                palette.indicatorColor("PK", null));
        x += itemGapPx;
        x = drawPillItem(canvas, "FK", foreignLabel, x, centerY, d,
                palette.indicatorColor("FK", null));
        x += itemGapPx;
        drawCrow(canvas, x, centerY, d);
        drawLabel(canvas, manyLabel, x + dp(CROW_WIDTH_DP) + dp(ICON_GAP_DP), centerY, d);
        x += measureIconItem(dp(CROW_WIDTH_DP), manyLabel) + itemGapPx;
        drawBar(canvas, x, centerY, d);
        drawLabel(canvas, oneLabel, x + dp(BAR_WIDTH_DP) + dp(ICON_GAP_DP), centerY, d);
        x += measureIconItem(dp(BAR_WIDTH_DP), oneLabel) + itemGapPx;
        drawDash(canvas, x, centerY, d);
        drawLabel(canvas, inferredLabel, x + dp(DASH_WIDTH_DP) + dp(ICON_GAP_DP), centerY, d);
    }

    private float measureItem(String chip, String label) {
        return GraphMetrics.indicatorChipWidth(chip, density())
                + dp(ICON_GAP_DP) + GraphMetrics.textWidth(label, TEXT_SIZE_SP, density());
    }

    private float measureIconItem(float iconWidth, String label) {
        return iconWidth + dp(ICON_GAP_DP)
                + GraphMetrics.textWidth(label, TEXT_SIZE_SP, density());
    }

    private float drawPillItem(Canvas canvas, String chip, String label, float x,
                               float centerY, float d, int chipColor) {
        float chipW = GraphMetrics.indicatorChipWidth(chip, d);
        float chipH = GraphMetrics.dp(GraphMetrics.INDICATOR_HEIGHT_DP, d);
        float top = centerY - chipH / 2f;
        rect.set(x, top, x + chipW, top + chipH);
        fillPaint.setColor(ColorUtils.setAlphaComponent(chipColor, 52));
        canvas.drawRoundRect(rect, chipH / 2f, chipH / 2f, fillPaint);
        textPaint.setTypeface(boldTypeface);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(GraphMetrics.INDICATOR_TEXT_SP * d);
        textPaint.setColor(chipColor);
        canvas.drawText(chip, x + chipW / 2f, top + chipH * 0.72f, textPaint);
        float textX = x + chipW + dp(ICON_GAP_DP);
        drawLabel(canvas, label, textX, centerY, d);
        return textX + GraphMetrics.textWidth(label, TEXT_SIZE_SP, d);
    }

    private void drawLabel(Canvas canvas, String label, float x, float centerY, float d) {
        textPaint.setTypeface(regularTypeface);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(TEXT_SIZE_SP * d);
        textPaint.setColor(palette.muted);
        canvas.drawText(label, x, centerY + TEXT_SIZE_SP * d * 0.35f, textPaint);
    }

    private void drawCrow(Canvas canvas, float x, float centerY, float d) {
        float baseX = x + dp(8f);
        float endX = x + dp(CROW_WIDTH_DP);
        float spread = dp(5f);
        path.reset();
        path.moveTo(x, centerY);
        path.lineTo(baseX, centerY);
        path.moveTo(baseX, centerY);
        path.lineTo(endX, centerY);
        path.moveTo(baseX, centerY);
        path.lineTo(endX, centerY - spread);
        path.moveTo(baseX, centerY);
        path.lineTo(endX, centerY + spread);
        strokePaint.setPathEffect(null);
        strokePaint.setColor(palette.edge);
        strokePaint.setStrokeWidth(dp(1.6f));
        canvas.drawPath(path, strokePaint);
    }

    private void drawBar(Canvas canvas, float x, float centerY, float d) {
        float endX = x + dp(BAR_WIDTH_DP);
        float barX = x + dp(14f);
        float half = dp(4.5f);
        path.reset();
        path.moveTo(x, centerY);
        path.lineTo(endX, centerY);
        path.moveTo(barX, centerY - half);
        path.lineTo(barX, centerY + half);
        strokePaint.setPathEffect(null);
        strokePaint.setColor(palette.edge);
        strokePaint.setStrokeWidth(dp(1.6f));
        canvas.drawPath(path, strokePaint);
    }

    private void drawDash(Canvas canvas, float x, float centerY, float d) {
        strokePaint.setPathEffect(new DashPathEffect(new float[]{dp(4f), dp(3f)}, 0f));
        strokePaint.setColor(palette.inferred);
        strokePaint.setStrokeWidth(dp(2f));
        canvas.drawLine(x, centerY, x + dp(DASH_WIDTH_DP), centerY, strokePaint);
        strokePaint.setPathEffect(null);
    }

    private float dp(float value) {
        return GraphMetrics.dp(value, density());
    }

    private float density() {
        return getResources().getDisplayMetrics().density;
    }
}
