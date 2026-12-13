package org.shiftify.availability.weekly.api;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runs availability over HTTP against PostgreSQL in a container, as the non-superuser owner, so row-level security
 * applies as on services-db. A bearer token is "role.orgId.employeeId" (see {@link TestTokens}).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(AvailabilityApiTest.TestTokens.class)
abstract class AvailabilityApiTest {
    static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:18-alpine")
            .withDatabaseName("availability")
            .withInitScript("test-database.sql");

    static {
        DATABASE.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", () -> "availability");
        properties.add("spring.datasource.password", () -> "availability");
    }

    @LocalServerPort
    int port;
    @Autowired
    JsonMapper json;

    final HttpClient http = HttpClient.newHttpClient();
    final UUID org = UUID.randomUUID();
    final UUID employee = UUID.randomUUID();

    String employeeToken() {
        return token("employee", org, employee);
    }

    static String token(String role, UUID org, UUID employee) {
        return role + "." + org + "." + employee;
    }

    HttpResponse<String> put(String token, List<Map<String, String>> slots, String ifMatch) throws Exception {
        var request = HttpRequest.newBuilder(uri("/v1/availability/me"))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("slots", slots))));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (ifMatch != null) {
            request.header("If-Match", ifMatch);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> get(String token, String path) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    static Map<String, String> slot(String day, String start, String end, String kind) {
        return Map.of("day", day, "start", start, "end", end, "kind", kind);
    }

    /** A superuser connection, which bypasses row-level security. */
    static Connection superuser() throws SQLException {
        return DriverManager.getConnection(DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestTokens {
        @Bean
        JwtDecoder testJwtDecoder() {
            return token -> {
                var parts = token.split("\\.", -1);
                var claims = Jwt.withTokenValue(token).header("alg", "RS256").subject("api-test")
                        .claim("realm_access", Map.of("roles", List.of(parts[0])));
                if (parts.length > 1 && !parts[1].isEmpty()) {
                    claims.claim("org_id", parts[1]);
                }
                if (parts.length > 2 && !parts[2].isEmpty()) {
                    claims.claim("employee_id", parts[2]);
                }
                return claims.build();
            };
        }
    }
}
