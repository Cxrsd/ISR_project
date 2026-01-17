package app.planner.service;

import java.util.List;

public interface RouteOptimizer {
    List<Integer> solveOrder(double[][] matrix, int startIndex);
}
