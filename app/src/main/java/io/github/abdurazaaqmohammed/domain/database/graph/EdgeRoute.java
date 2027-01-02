package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Routed polyline for one relation, with arrow geometry at the target. */
public final class EdgeRoute {

    /** Immutable 2D point. */
    public static final class Point {
        public final float x;
        public final float y;

        public Point(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public final SchemaRelation relation;
    public final List<Point> points;
    public final float arrowX;
    public final float arrowY;
    public final float arrowDirX;
    public final float arrowDirY;

    public EdgeRoute(SchemaRelation relation, List<Point> points,
                     float arrowX, float arrowY, float arrowDirX, float arrowDirY) {
        this.relation = relation;
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
        this.arrowX = arrowX;
        this.arrowY = arrowY;
        this.arrowDirX = arrowDirX;
        this.arrowDirY = arrowDirY;
    }

    public float startX() {
        return points.get(0).x;
    }

    public float startY() {
        return points.get(0).y;
    }

    public float endX() {
        return points.get(points.size() - 1).x;
    }

    public float endY() {
        return points.get(points.size() - 1).y;
    }
}
