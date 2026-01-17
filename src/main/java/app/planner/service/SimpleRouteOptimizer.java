package app.planner.service;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class SimpleRouteOptimizer implements RouteOptimizer {
    @Override
    public List<Integer> solveOrder(double[][] m, int start) {
        int n = m.length;
        List<Integer> order = new ArrayList<>();
        boolean[] used = new boolean[n];
        int cur = start; used[cur] = true; order.add(cur);
        // Nearest Neighbor
        for (int step = 1; step < n; step++) {
            int best = -1; double bestCost = Double.POSITIVE_INFINITY;
            for (int j = 0; j < n; j++) if (!used[j]) {
                double c = m[cur][j];
                if (c < bestCost) { bestCost = c; best = j; }
            }
            if (best == -1) {
                // все оставшиеся из cur недостижимы - возьмём первый неиспользованный,
                // чтобы не упасть на used[-1]
                for (int j = 0; j < n; j++) if (!used[j]) { best = j; break; }
            }

            used[best] = true; order.add(best); cur = best;
        }
        // 2-opt improvement
        twoOpt(order, m);
        return order;
    }

    private void twoOpt(List<Integer> order, double[][] m) {
        boolean improved = true; int n = order.size();
        while (improved) {
            improved = false;
            for (int i = 1; i < n - 2; i++) {
                for (int k = i + 1; k < n - 1; k++) {
                    double delta = - m[order.get(i-1)][order.get(i)]
                            - m[order.get(k)][order.get(k+1)]
                            + m[order.get(i-1)][order.get(k)]
                            + m[order.get(i)][order.get(k+1)];
                    if (delta < -1e-6) {
                        Collections.reverse(order.subList(i, k+1));
                        improved = true;
                    }
                }
            }
        }
    }
}