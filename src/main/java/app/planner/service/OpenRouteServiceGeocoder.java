package app.planner.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Optional;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class OpenRouteServiceGeocoder implements Geocoder {
    @Value("${external.ors.base-url}")
    private String baseUrl;
    @Value("${external.ors.api-key}")
    private String apiKey;

    private final RestClient client = RestClient.create();

    @Override
    public Optional<Point> geocode(String address) {
        URI uri = UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("api_key", apiKey)
                .queryParam("text", address)
                .build()                          // строим без “already encoded”
                .encode(StandardCharsets.UTF_8)   // +явно кодируем
                .toUri();
        JsonNode root = client.get().uri(uri)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve().body(JsonNode.class);
        try {
            var feats = root.get("features");
            if (feats == null || !feats.elements().hasNext()) return Optional.empty();
            var coords = feats.get(0).get("geometry").get("coordinates");
            double lng = coords.get(0).asDouble();
            double lat = coords.get(1).asDouble();
            return Optional.of(new Point(lat, lng));
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}