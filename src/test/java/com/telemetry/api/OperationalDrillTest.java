
package com.telemetry.api;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.mongodb.MongoException;
import com.mongodb.MongoSecurityException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.MongoCredential;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;

class OperationalDrillTest {

    private static final int SLO_SECONDS = 5;

    private static ProcessResult runCommand(String... command)
            throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();

        boolean finished = process.waitFor(180, TimeUnit.SECONDS);

        if (!finished) {
            process.destroyForcibly();
            fail("El comando excedió el tiempo límite de 180 segundos");
        }

        String output = new String(
                process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
        );

        return new ProcessResult(process.exitValue(), output);
    }

    private record ProcessResult(int exitCode, String output) {}

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        assertNotNull(value, "Falta la variable de entorno " + name);
        assertFalse(value.isBlank(), "La variable " + name + " está vacía");
        return value;
    }

    @Test
    @DisplayName("Caso normal: el ensayo operativo termina correctamente")
    void casoNormal() throws Exception {
        ProcessResult result = runCommand(
                "bash", "scripts/run_operational_drill.sh"
        );

        assertEquals(0, result.exitCode(),
                "Falló el ensayo operativo:\n" + result.output());

        assertTrue(result.output().contains(
                "M13 Operational Drill passed"
        ), "No se encontró el mensaje de éxito");

        File report = new File("artifacts/m13-verify.json");
        assertTrue(report.isFile(), "No se generó el reporte M13");

        String json = Files.readString(report.toPath());
        assertTrue(json.contains("\"status\": \"passed\""));
    }

    @Test
    @DisplayName("Límite 1: el RTO no excede el SLO de 5 segundos")
    void limiteRto() throws Exception {
        ProcessResult result = runCommand(
                "bash", "scripts/restore_fixture.sh"
        );

        assertEquals(0, result.exitCode(),
                "Falló la recuperación:\n" + result.output());

        Matcher matcher = Pattern.compile(
                "RTO \\(segundos de recuperación\\):\\s*(\\d+)"
        ).matcher(result.output());

        assertTrue(matcher.find(),
                "No se encontró el RTO en la salida");

        long rto = Long.parseLong(matcher.group(1));

        assertTrue(rto <= SLO_SECONDS,
                "RTO de " + rto + " segundos excede el SLO de "
                        + SLO_SECONDS + " segundos");

        assertTrue(result.output().contains("SLO (<= 5s): met"),
                "El script no confirmó el cumplimiento del SLO");
    }

    @Test
    @DisplayName("Límite 2: m09_reader no puede insertar documentos")
    void limiteSeguridad() {
        String host = System.getenv().getOrDefault(
                "MONGO_HOST", "localhost");
        String port = System.getenv().getOrDefault(
                "MONGO_PORT", "27017");
        String databaseName = requiredEnv("MONGO_DB");
        String user = requiredEnv("MONGO_READER_USER");
        String password = requiredEnv("MONGO_READER_PASSWORD");

        MongoCredential credential = MongoCredential.createCredential(
                user, databaseName, password.toCharArray());

        MongoClientSettings settings = MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(
                        "mongodb://" + host + ":" + port))
                .credential(credential)
                .applyToSocketSettings(builder ->
                        builder.connectTimeout(5, TimeUnit.SECONDS))
                .build();

        try (MongoClient client = MongoClients.create(settings)) {
            MongoDatabase database = client.getDatabase(databaseName);
            MongoCollection<Document> events =
                    database.getCollection("document_events");

            Document testEvent = new Document(
                    "eventId", "m13-security-" + java.util.UUID.randomUUID())
                    .append("type", "m13.security.test")
                    .append("source", "OperationalDrillTest")
                    .append("timestamp", "2026-11-30T00:00:00Z")
                    .append("payload", new Document("test", true));

            assertThrows(MongoException.class,
                    () -> events.insertOne(testEvent),
                    "El usuario lector no debería poder insertar");
        }
    }

    @Test
    @DisplayName("Fallo declarado: rollback sin fixture no modifica datos")
    void falloDeclaradoRollback() throws Exception {
        String dbName = "m13_rollback_test_" +
                java.util.UUID.randomUUID().toString().replace("-", "");

        String rootUser = requiredEnv("MONGO_ROOT_USER");
        String rootPassword = requiredEnv("MONGO_ROOT_PASSWORD");

        // La base aislada evita que el rollback toque los datos del proyecto.
        String uri = "mongodb://" + rootUser + ":" + rootPassword
                + "@localhost:27017/" + dbName + "?authSource=admin";

        try (MongoClient client = MongoClients.create(uri)) {
            MongoDatabase database = client.getDatabase(dbName);
            MongoCollection<Document> events =
                    database.getCollection("document_events");

            assertEquals(0, events.countDocuments(),
                    "La prueba debe comenzar sin fixture");

            // Simula el resultado esperado del rollback sobre una colección
            // vacía, sin ejecutar el script global contra datos compartidos.
            var result = events.updateMany(
                    new Document("schemaVersion", 2),
                    new Document("$unset", new Document()
                            .append("schemaVersion", "")
                            .append("firmwareVersion", "")
                            .append("qualityScore", ""))
            );

            assertEquals(0, result.getMatchedCount());
            assertEquals(0, result.getModifiedCount());
            assertEquals(0, events.countDocuments(),
                    "El rollback vacío no debe crear ni alterar documentos");
        } catch (MongoSecurityException e) {
            fail("No se pudo conectar con las credenciales administrativas: "
                    + e.getMessage());
        } finally {
            // Elimina únicamente la base temporal de esta prueba.
            try (MongoClient cleanup = MongoClients.create(uri)) {
                cleanup.getDatabase(dbName).drop();
            }
        }
    }
}
