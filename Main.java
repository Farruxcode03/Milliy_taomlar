import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class Main {
    private static final int PORT = Integer.parseInt(envOr("PORT", "8080"));
    private static final String DB_URL = envOr("DB_URL", "jdbc:postgresql://localhost:5432/library_db");
    private static final String DB_USER = envOr("DB_USER", "postgres");
    private static final String DB_PASSWORD = envOr("DB_PASSWORD", "postgres");

    private static final Path INDEX_FILE = Path.of("index.html");

    public static void main(String[] args) throws Exception {
        initDatabase();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", Main::handleIndex);
        server.createContext("/api/health", Main::handleHealth);
        server.createContext("/api/state", Main::handleState);
        server.setExecutor(null);
        server.start();

        System.out.println("Oltin Qozon (PostgreSQL) ishga tushdi: port " + PORT);
    }

    private static String envOr(String key, String fallback) {
        String val = System.getenv(key);
        return (val == null || val.isBlank()) ? fallback : val.trim();
    }

    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    private static void initDatabase() {
        String sql = """
            CREATE TABLE IF NOT EXISTS oltin_qozon_state (
                id INT PRIMARY KEY,
                payload TEXT NOT NULL,
                updated_at BIGINT NOT NULL
            )
            """;
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.execute(sql);
            System.out.println("PostgreSQL tayyor: oltin_qozon_state jadvali tekshirildi.");
        } catch (Exception e) {
            System.out.println("Ogohlantirish (DB init): " + e.getMessage());
        }
    }

    private static boolean handleCors(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    private static void handleIndex(HttpExchange ex) throws IOException {
        if (handleCors(ex)) return;

        if (!Files.exists(INDEX_FILE)) {
            sendText(ex, 404, "text/plain; charset=UTF-8",
                    "index.html topilmadi. Faylni loyiha ildiziga joylang.");
            return;
        }

        byte[] bytes = Files.readAllBytes(INDEX_FILE);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void handleHealth(HttpExchange ex) throws IOException {
        if (handleCors(ex)) return;
        try (Connection conn = getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT 1")) {
            sendText(ex, 200, "application/json; charset=UTF-8",
                    "{\"status\":\"ok\",\"db\":\"postgresql\"}");
        } catch (Exception e) {
            sendText(ex, 500, "application/json; charset=UTF-8",
                    "{\"status\":\"error\",\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private static void handleState(HttpExchange ex) throws IOException {
        if (handleCors(ex)) return;

        if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (body.isEmpty() || body.equals("null")) {
                sendText(ex, 400, "application/json; charset=UTF-8",
                        "{\"error\":\"Bo'sh ma'lumot yuborildi\"}");
                return;
            }

            String upsertSql = """
                INSERT INTO oltin_qozon_state (id, payload, updated_at)
                VALUES (1, ?, ?)
                ON CONFLICT (id) DO UPDATE
                SET payload = EXCLUDED.payload, updated_at = EXCLUDED.updated_at
                """;
            try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(upsertSql)) {
                ps.setString(1, body);
                ps.setLong(2, System.currentTimeMillis());
                ps.executeUpdate();
                sendText(ex, 200, "application/json; charset=UTF-8", "{\"saved\":true}");
            } catch (Exception e) {
                sendText(ex, 500, "application/json; charset=UTF-8",
                        "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
            return;
        }

        String selectSql = "SELECT payload FROM oltin_qozon_state WHERE id = 1";
        try (Connection conn = getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(selectSql)) {
            if (rs.next()) {
                String payload = rs.getString("payload");
                sendText(ex, 200, "application/json; charset=UTF-8", payload);
            } else {
                sendText(ex, 200, "application/json; charset=UTF-8", "null");
            }
        } catch (Exception e) {
            sendText(ex, 500, "application/json; charset=UTF-8",
                    "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }

    private static void sendText(HttpExchange ex, int status, String contentType, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
```[cite: 9]

### Keyingi qadamlar

* GitHub’dagi `Main.java` ni shu kod bilan almashtiring va `Dockerfile.txt` o‘rniga **`Dockerfile`** (`.txt` siz) turganiga ishonch hosil qiling[cite: 7, 9].
* Render’da **Docker** muhitida ishlaydigan servisni ishga tushiring va **Environment** bo‘limiga `DB_URL` (`?sslmode=require` bilan), `DB_USER`, `DB_PASSWORD` qiymatlarini kiriting.

`Main.java` ni yangilab deploy qilganingizdan keyin Render logida nima chiqishini yozib yuboring — tekshirib beraman.
