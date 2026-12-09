package dev.gimnasio.sistemagimnasio.infrastructure.persistence;

import dev.gimnasio.sistemagimnasio.application.port.out.FolioSeriesRepository;
import dev.gimnasio.sistemagimnasio.domain.payment.FolioSeries;
import org.jdbi.v3.core.Jdbi;

import java.util.Objects;

import static dev.gimnasio.sistemagimnasio.infrastructure.persistence.SqlFiles.sql;

public final class PostgresFolioSeriesRepository implements FolioSeriesRepository {
    private final Jdbi jdbi;

    public PostgresFolioSeriesRepository(Jdbi jdbi) {
        this.jdbi = Objects.requireNonNull(jdbi, "jdbi");
    }

    @Override
    public FolioSeries get(String series) {
        return jdbi.withHandle(handle -> handle.createQuery(sql("folios/leer_serie"))
                .bind("serie", series)
                .map((rs, ctx) -> new FolioSeries(rs.getString("serie"), rs.getString("prefijo"), rs.getInt("ancho")))
                .findOne()
                .orElseThrow(() -> new IllegalStateException("Falta la serie de folios " + series + ".")));
    }

    @Override
    public void save(FolioSeries series) {
        int updated = jdbi.withHandle(handle -> handle.createUpdate(sql("folios/guardar_serie"))
                .bind("prefijo", series.prefix())
                .bind("ancho", series.width())
                .bind("serie", series.series())
                .execute());
        if (updated != 1) {
            throw new IllegalStateException("Falta la serie de folios " + series.series() + ".");
        }
    }
}
