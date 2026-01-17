package app.planner.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.net.URI;
import java.util.List;
import java.util.StringJoiner;

@Service
public class OSRMMatrixClient implements RoutingMatrixClient {

    @Value("${external.osrm.base-url:http://localhost:5000}")
    private String baseUrl;

    private final RestClient http = RestClient.create();

    @Override
    public double[][] travelTimeSeconds(List<Point> points) {
        if (points == null || points.size() < 2)
            throw new IllegalArgumentException("Need at least 2 points for matrix");

        StringJoiner sj = new StringJoiner(";");
        for (Point p : points) sj.add(p.lng() + "," + p.lat()); // OSRM: lng,lat

        String url = baseUrl + "/table/v1/foot/" + sj + "?annotations=duration";
        JsonNode root = http.get().uri(URI.create(url)).retrieve().body(JsonNode.class);

        JsonNode durations = root.get("durations");
        int n = durations.size();
        double[][] m = new double[n][n];
        for (int i = 0; i < n; i++) {
            JsonNode row = durations.get(i);
            for (int j = 0; j < n; j++) {
                JsonNode cell = row.get(j);
                double v = (cell == null || cell.isNull()) ? Double.POSITIVE_INFINITY : cell.asDouble();
                if (!Double.isFinite(v) || v <= 0) v = 9e9;
                m[i][j] = v; // секунды
            }
        }
        return m;
    }
}
