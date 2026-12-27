package com.charles.pronostics.source;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Petit client JSON commun aux trois sources : delais courts, reponse vide = erreur. */
final class Http {

    private Http() {}

    static RestClient client(String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        return RestClient.builder().requestFactory(factory).baseUrl(baseUrl).build();
    }

    static JsonNode get(RestClient http, String uri, Object... variables) {
        JsonNode body = http.get().uri(uri, variables).retrieve().body(JsonNode.class);
        if (body == null) {
            throw new RestClientException("Reponse vide : " + uri);
        }
        return body;
    }

    /** Texte d'un champ, null s'il est absent, null ou vide. */
    static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNull() || value.isMissingNode() || value.asText().isBlank() ? null : value.asText();
    }

    /** Equipe pas encore connue : "A DETERMINER (1)" dans foot-results, "TBD"... : pas de pronostic possible. */
    static boolean placeholder(String side) {
        String upper = side.toUpperCase(java.util.Locale.ROOT);
        return upper.startsWith("A DETERMINER") || upper.startsWith("À DÉTERMINER") || upper.equals("TBD");
    }

    static Integer integer(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asInt() : null;
    }

    static Long id(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asLong() : null;
    }
}
