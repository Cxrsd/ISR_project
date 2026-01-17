package app.planner.service;

import java.util.List;

public interface RoutingMatrixClient {
    double[][] travelTimeSeconds(List<Point> points);
}

