package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import org.jdbi.v3.core.locator.ClasspathSqlLocator;

/** El SQL de los repositorios: un archivo por sentencia en {@code sql/aplicacion}, que el pom copia al classpath. */
final class SqlFiles {
    private static final ClasspathSqlLocator FILES = ClasspathSqlLocator.create();

    private SqlFiles() {
    }

    /** @param name carpeta y archivo sin extensión, por ejemplo {@code planes/buscar_por_id} */
    static String sql(String name) {
        return FILES.getResource(SqlFiles.class.getClassLoader(), "sql/aplicacion/" + name + ".sql");
    }
}
