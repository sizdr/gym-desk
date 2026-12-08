package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SqlFilesTest {
    private static final Path QUERIES = Path.of("sql/aplicacion");
    private static final Path REPOSITORIES =
            Path.of("src/main/java/dev/gimnasio/sistemagimnasio/infrastructure/persistence");
    private static final Pattern USE = Pattern.compile("\\bsql\\(\"([^\"]+)\"\\)");

    @Test
    void cadaArchivoLoUsaUnRepositorio_yCadaUsoTieneSuArchivo() throws IOException {
        Set<String> used = new TreeSet<>();
        for (Path source : files(REPOSITORIES, 1)) {
            USE.matcher(Files.readString(source)).results().map((MatchResult use) -> use.group(1)).forEach(used::add);
        }
        Set<String> available = files(QUERIES, 2).stream()
                .map(QUERIES::relativize)
                .filter(file -> file.getNameCount() == 2)
                .map(file -> file.toString().replace('\\', '/').replaceAll("\\.sql$", ""))
                .collect(Collectors.toCollection(TreeSet::new));

        assertEquals(available, used);
        used.forEach(name -> assertFalse(SqlFiles.sql(name).isBlank(), name));
    }

    private static List<Path> files(Path folder, int depth) throws IOException {
        try (Stream<Path> paths = Files.walk(folder, depth)) {
            return paths.filter(Files::isRegularFile).toList();
        }
    }
}
