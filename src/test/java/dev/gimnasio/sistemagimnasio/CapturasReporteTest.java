package dev.gimnasio.sistemagimnasio;

import com.zaxxer.hikari.HikariDataSource;
import dev.gimnasio.sistemagimnasio.infrastructure.persistence.Database;
import dev.gimnasio.sistemagimnasio.infrastructure.persistence.DatabaseConfig;
import dev.gimnasio.sistemagimnasio.infrastructure.security.Argon2PasswordHasher;
import dev.gimnasio.sistemagimnasio.ui.GymDeskUi;
import dev.gimnasio.sistemagimnasio.ui.common.AppWindow;
import dev.gimnasio.sistemagimnasio.ui.common.Themes;
import dev.gimnasio.sistemagimnasio.ui.support.FxHarness;
import dev.gimnasio.sistemagimnasio.ui.support.UiFakes;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.testcontainers.containers.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Las capturas del reporte técnico (sección 5.8), tomadas con la aplicación real sobre PostgreSQL: la base se
 * reconstruye con los scripts de sql/reconstruccion (esquema, datos de prueba, funciones y procedimientos) y la
 * aplicación usa los mismos repositorios que en producción. Guarda las imágenes en {@code target/capturas/reporte/}.
 *
 * <p>Necesita pantalla y Docker, así que no corre con {@code ./mvnw test}:
 * {@code ./mvnw test -Dtest=CapturasReporteTest -Dui.capturas=true}
 */
@EnabledIfSystemProperty(named = "ui.capturas", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CapturasReporteTest {
    private static final Path OUT = Path.of("target", "capturas", "reporte");
    private static final Path SQL = Path.of("sql", "reconstruccion");

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");
    private static HikariDataSource dataSource;
    private static Jdbi jdbi;
    private static Clock clock;
    /** Las cuentas de 02_datos.sql no pueden entrar; la prueba les pone esta contraseña, que solo vive aquí. */
    private static final String PASSWORD = UUID.randomUUID().toString();

    private Stage stage;
    private GymDeskUi ui;
    private Themes themes;

    @BeforeAll
    static void buildDatabase() throws Exception {
        POSTGRES.start();
        dataSource = Database.connect(new DatabaseConfig(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()));
        jdbi = Jdbi.create(dataSource);
        List<Path> files = new ArrayList<>(List.of(SQL.resolve("01_esquema.sql"), SQL.resolve("02_datos.sql")));
        files.addAll(sorted(SQL.resolve("04_funciones_definidas_por_el_usuario")));
        files.addAll(sorted(SQL.resolve("05_procedimientos_almacenados")));
        for (Path file : files) {
            String sql = Files.readString(file, StandardCharsets.UTF_8);
            jdbi.useHandle(h -> {
                try (var statement = h.getConnection().createStatement()) {
                    statement.execute(sql);
                }
            });
        }
        String hash = new Argon2PasswordHasher().hash(PASSWORD);
        jdbi.useHandle(h -> h.createUpdate("UPDATE usuario SET contrasena_hash = :hash").bind("hash", hash).execute());

        // El reloj de la aplicación marca el mismo día que CURRENT_DATE en la base, a media mañana.
        LocalDate today = jdbi.withHandle(h -> h.createQuery("SELECT CURRENT_DATE").mapTo(LocalDate.class).one());
        ZoneId zone = ZoneId.systemDefault();
        clock = Clock.fixed(today.atTime(11, 0).atZone(zone).toInstant(), zone);
        FxHarness.start();
    }

    private static List<Path> sorted(Path directory) throws Exception {
        try (var files = Files.list(directory)) {
            return files.sorted().toList();
        }
    }

    @AfterAll
    static void stopDatabase() {
        if (dataSource != null) {
            dataSource.close();
        }
        POSTGRES.stop();
    }

    @AfterEach
    void closeWindow() throws Exception {
        if (stage != null) {
            FxHarness.runFx(() -> {
                ui.close();
                stage.close();
            });
            stage = null;
        }
    }

    // ---------- Ayudantes ----------

    private Scene open() throws Exception {
        themes = UiFakes.themes(Themes.Theme.CLARO);
        stage = FxHarness.onFx(Stage::new);
        ui = FxHarness.onFx(() -> {
            GymDeskUi created = new GymDeskUi(stage, () -> Wiring.useCases(jdbi, clock), themes);
            created.start();
            return created;
        });
        FxHarness.resizeScene(stage, AppWindow.WIDTH, AppWindow.HEIGHT);
        Scene scene = FxHarness.onFx(stage::getScene);
        FxHarness.waitUntil("pantalla de acceso", () -> scene.lookup("#username") != null);
        return scene;
    }

    private Scene signIn(String username) throws Exception {
        Scene scene = open();
        typeInto(scene, "username", username);
        typeInto(scene, "password", PASSWORD);
        FxHarness.runFx(() -> scene.lookup("#password").requestFocus());
        FxHarness.press(scene, KeyCode.ENTER, false);
        FxHarness.waitUntil("menú", () -> FxHarness.onFxUnchecked(stage::getScene).lookup("#nav-cobro") != null);
        Scene shell = FxHarness.onFx(stage::getScene);
        FxHarness.runFx(() -> ui.shell().setToastTime(javafx.util.Duration.minutes(1)));
        return shell;
    }

    private void go(Scene scene, String nav) throws Exception {
        FxHarness.runFx(() -> scene.lookup("#" + nav).requestFocus());
        FxHarness.press(scene, KeyCode.ENTER, false);
    }

    private void capture(String name) throws Exception {
        FxHarness.settle();
        FxHarness.capture(FxHarness.onFx(stage::getScene), OUT.resolve(name + ".png"));
    }

    private void captureDialog(String name) throws Exception {
        FxHarness.settle();
        FxHarness.capture(FxHarness.onFx(this::dialogScene), OUT.resolve(name + ".png"));
    }

    private void typeInto(Scene scene, String id, String text) throws Exception {
        FxHarness.runFx(() -> ((javafx.scene.control.TextInputControl) scene.lookup("#" + id)).setText(text));
    }

    private void fire(Scene scene, String id) throws Exception {
        FxHarness.runFx(() -> ((javafx.scene.control.ButtonBase) scene.lookup("#" + id)).fire());
        FxHarness.settle();
    }

    private Scene dialogScene() {
        return javafx.stage.Window.getWindows().stream()
                .filter(w -> w != stage && w.getScene() != null
                        && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane)
                .map(javafx.stage.Window::getScene).findFirst().orElse(null);
    }

    private void closeDialog() throws Exception {
        FxHarness.pressLater(FxHarness.onFx(this::dialogScene), KeyCode.ESCAPE);
        FxHarness.waitUntil("diálogo cerrado", () -> dialogScene() == null);
    }

    /** Visible de verdad: el nodo y todos sus contenedores. */
    private static boolean onScreen(Scene scene, String id) {
        var node = scene.lookup("#" + id);
        if (node == null) {
            return false;
        }
        for (; node != null; node = node.getParent()) {
            if (!node.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static long memberId(String name) {
        return jdbi.withHandle(h -> h.createQuery("SELECT id FROM socio WHERE nombre = :n").bind("n", name)
                .mapTo(Long.class).one());
    }

    private static long planId(String name) {
        return jdbi.withHandle(h -> h.createQuery("SELECT id FROM plan_membresia WHERE nombre = :n").bind("n", name)
                .mapTo(Long.class).one());
    }

    // ---------- Capturas, en el orden de la sección ----------

    @Test
    @Order(1)
    void acceso() throws Exception {
        Scene scene = open();
        FxHarness.waitUntil("foco en Usuario", () -> scene.getFocusOwner() != null
                && "username".equals(scene.getFocusOwner().getId()));
        capture("acceso");
    }

    @Test
    @Order(2)
    void menuDeCadaRol() throws Exception {
        signIn("ana");
        capture("menu-administrador");
        closeWindow();
        signIn("rocio");
        capture("menu-recepcion");
        closeWindow();
        Scene caja = signIn("carlos");
        FxHarness.waitUntil("pantalla de cobro", () -> onScreen(caja, "co-buscar"));
        capture("menu-caja");
    }

    @Test
    @Order(3)
    void socios() throws Exception {
        Scene scene = signIn("ana");
        go(scene, "nav-socios");
        FxHarness.waitUntil("lista de socios", () -> onScreen(scene, "so-tabla"));
        capture("socios");

        fire(scene, "so-agregar");
        FxHarness.waitUntil("diálogo de alta", () -> dialogScene() != null);
        Scene dialog = FxHarness.onFx(this::dialogScene);
        typeInto(dialog, "so-telefono", "555 010");
        typeInto(dialog, "so-correo", "no-es-correo");
        FxHarness.runFx(() -> dialog.lookup("#so-nombre").requestFocus());
        FxHarness.press(dialog, KeyCode.ENTER, false);
        FxHarness.waitUntil("errores", () -> dialog.getRoot().lookupAll(".field-error").stream()
                .filter(javafx.scene.Node::isVisible).count() == 3);
        captureDialog("registrar-errores");
        closeDialog();
    }

    @Test
    @Order(4)
    void planes() throws Exception {
        Scene scene = signIn("ana");
        go(scene, "nav-planes");
        FxHarness.waitUntil("catálogo de planes", () -> onScreen(scene, "pl-tabla"));
        capture("planes");

        fire(scene, "pl-agregar");
        FxHarness.waitUntil("diálogo de alta", () -> dialogScene() != null);
        Scene dialog = FxHarness.onFx(this::dialogScene);
        typeInto(dialog, "pl-nombre", "Bimestral");
        typeInto(dialog, "pl-duracion", "60");
        typeInto(dialog, "pl-precio", "880");
        FxHarness.runFx(() -> {
            @SuppressWarnings("unchecked")
            var reference = (javafx.scene.control.ComboBox<Object>) dialog.lookup("#pl-referencia");
            Object mensual = reference.getItems().stream()
                    .filter(o -> reference.getConverter().toString(o).startsWith("Mensual"))
                    .findFirst().orElseThrow();
            reference.getSelectionModel().select(mensual);
            dialog.lookup("#pl-nombre").requestFocus();
        });
        FxHarness.waitUntil("ahorro", () -> ((javafx.scene.control.Label) dialog.lookup("#pl-ahorro")).getText()
                .startsWith("Ahorra"));
        captureDialog("agregar-ahorro");
        closeDialog();
    }

    @Test
    @Order(5)
    void metodosDePago() throws Exception {
        Scene scene = signIn("ana");
        go(scene, "nav-configuracion");
        FxHarness.waitUntil("lista de métodos", () -> onScreen(scene, "mp-tabla"));
        FxHarness.runFx(() -> ((javafx.scene.control.ScrollPane) scene.lookup(".lienzo .scroll-pane")).setVvalue(1));
        capture("metodos-de-pago");
    }

    @Test
    @Order(6)
    void cobro() throws Exception {
        long daniel = memberId("Daniel Soto");
        long mensual = planId("Mensual");
        Scene scene = signIn("carlos");
        FxHarness.waitUntil("pantalla de cobro", () -> onScreen(scene, "co-buscar") && onScreen(scene, "co-planes"));
        typeInto(scene, "co-buscar", "soto");
        FxHarness.waitUntil("resultados", () -> onScreen(scene, "co-socio-" + daniel));
        fire(scene, "co-socio-" + daniel);
        FxHarness.waitUntil("socio elegido", () -> onScreen(scene, "co-socio") && onScreen(scene, "co-cambiar"));
        FxHarness.runFx(() -> ((javafx.scene.control.ToggleButton) scene.lookup("#co-plan-" + mensual)).fire());
        typeInto(scene, "co-efectivo", "500");
        FxHarness.waitUntil("listo para cobrar", () -> onScreen(scene, "co-cambio")
                && !scene.lookup("#co-cobrar").isDisabled());
        capture("cobro-listo");

        FxHarness.runFx(() -> scene.lookup("#co-efectivo").requestFocus());
        FxHarness.press(scene, KeyCode.ENTER, false);
        FxHarness.waitUntil("recibo", () -> onScreen(scene, "co-folio"));
        capture("cobro-recibo");
    }

    @Test
    @Order(7)
    void tablero() throws Exception {
        Scene scene = signIn("ana");
        FxHarness.waitUntil("tablero", () -> onScreen(scene, "tb-tabla-cobros"));
        capture("tablero");
    }
}
