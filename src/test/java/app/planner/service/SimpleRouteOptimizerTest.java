package app.planner.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimpleRouteOptimizerTest {
    @Test
    void smallTsp() {
        double[][] m = {
                {0, 2, 9, 10},
                {1, 0, 6, 4},
                {15,7, 0, 8},
                {6, 3, 12,0}
        };
        var opt = new SimpleRouteOptimizer();
        var order = opt.solveOrder(m, 0);
        assertEquals(4, order.size());
        assertEquals(0, order.get(0));
    }
}