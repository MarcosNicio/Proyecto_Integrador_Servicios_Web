package com.veterinaria.notificaciones.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

// Repositorio de solo lectura basado en JdbcTemplate para detectar dosis proximas o recien vencidas
// directamente sobre la tabla CARNET_VACUNACION en PostgreSQL.
// Mantiene desacoplado el modulo de notificaciones respecto a las clases Java del modulo expediente
// y aplica la regla de negocio de evaluar unicamente la ultima aplicacion por mascota activa y biologico.
@Repository
@RequiredArgsConstructor
public class VacunaAlertaJdbcRepository {

    // Consulta con funcion de ventana ROW_NUMBER() para seleccionar solo la aplicacion mas reciente
    // de cada par (id_mascota, nombre_biologico) entre mascotas activas cuyos duenos tienen cuenta activa.
    // Evita generar falsas alertas por dosis historicas que ya fueron reforzadas en visitas posteriores.
    private static final String SQL_ULTIMAS_DOSIS_EN_VENTANA = """
            WITH ultimas_dosis AS (
                SELECT
                    cv.id_carnet,
                    u.id_usuario,
                    u.correo AS correo_usuario,
                    m.id_mascota,
                    m.nombre AS nombre_mascota,
                    cv.tipo,
                    cv.nombre_biologico,
                    cv.fecha_aplicacion,
                    cv.fecha_proxima_dosis,
                    ROW_NUMBER() OVER (
                        PARTITION BY cv.id_mascota, LOWER(TRIM(cv.nombre_biologico))
                        ORDER BY cv.fecha_aplicacion DESC, cv.id_carnet DESC
                    ) AS rn
                FROM CARNET_VACUNACION cv
                INNER JOIN MASCOTAS m ON m.id_mascota = cv.id_mascota
                INNER JOIN CLIENTES c ON c.id_cliente = m.id_cliente
                INNER JOIN USUARIOS u ON u.id_usuario = c.id_usuario
                WHERE m.activo = TRUE
                  AND u.activo = TRUE
            )
            SELECT
                id_carnet,
                id_usuario,
                correo_usuario,
                id_mascota,
                nombre_mascota,
                tipo,
                nombre_biologico,
                fecha_aplicacion,
                fecha_proxima_dosis
            FROM ultimas_dosis
            WHERE rn = 1
              AND fecha_proxima_dosis IS NOT NULL
              AND fecha_proxima_dosis BETWEEN ? AND ?
            ORDER BY fecha_proxima_dosis ASC, id_carnet ASC
            """;

    // Cliente JDBC de Spring para ejecutar la consulta parametrizada sobre PostgreSQL
    private final JdbcTemplate jdbcTemplate;

    // Retorna las ultimas dosis de mascotas activas cuya fecha_proxima_dosis cae dentro del rango [desde, hasta].
    public List<VacunaProximaRow> buscarUltimasDosisEnVentana(LocalDate desde, LocalDate hasta) {
        return jdbcTemplate.query(
                SQL_ULTIMAS_DOSIS_EN_VENTANA,
                (rs, rowNum) -> VacunaProximaRow.builder()
                        .idCarnet(rs.getInt("id_carnet"))
                        .idUsuario(rs.getInt("id_usuario"))
                        .correoUsuario(rs.getString("correo_usuario"))
                        .idMascota(rs.getInt("id_mascota"))
                        .nombreMascota(rs.getString("nombre_mascota"))
                        .tipo(rs.getString("tipo"))
                        .nombreBiologico(rs.getString("nombre_biologico"))
                        .fechaAplicacion(rs.getDate("fecha_aplicacion").toLocalDate())
                        .fechaProximaDosis(rs.getDate("fecha_proxima_dosis").toLocalDate())
                        .build(),
                Date.valueOf(desde),
                Date.valueOf(hasta)
        );
    }
}
