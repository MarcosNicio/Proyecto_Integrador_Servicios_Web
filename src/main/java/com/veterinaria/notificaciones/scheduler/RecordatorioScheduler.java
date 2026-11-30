package com.veterinaria.notificaciones.scheduler;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.notificaciones.dto.ResumenEjecucionRecordatoriosDTO;
import com.veterinaria.notificaciones.repository.VacunaAlertaJdbcRepository;
import com.veterinaria.notificaciones.repository.VacunaProximaRow;
import com.veterinaria.notificaciones.service.NotificacionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Componente programado (@Scheduled) encargado de ejecutar automaticamente:
// 1) Recordatorios de citas PENDIENTE dentro de las proximas 24 horas (RECORDATORIO_24H).
// 2) Alertas de vacunas/desparasitaciones proximas a vencer o recien vencidas evaluando solo la ultima dosis (ALERTA_VACUNA).
// 3) Despacho de notificaciones programadas en cola con estado PENDIENTE cuya fecha_programada ya se cumplio.
@Component
@Slf4j
public class RecordatorioScheduler {

    // Ventana de anticipacion en horas para recordatorios automaticos de citas
    private static final long HORAS_ANTICIPACION_CITA = 24L;

    // Repositorio de citas para consultar citas proximas con sus relaciones precargadas via @EntityGraph
    private final CitaRepository citaRepository;

    // Repositorio JDBC desacoplado para consultar unicamente la ultima aplicacion de cada biologico por mascota activa
    private final VacunaAlertaJdbcRepository vacunaAlertaJdbcRepository;

    // Servicio de notificaciones encargado de la emision idempotente y el despacho de la cola
    private final NotificacionService notificacionService;

    // Bandera configurable en application.properties para pausar ejecuciones automaticas en pruebas si se requiere
    private final boolean schedulerEnabled;

    // Dias de anticipacion (y ventana reciente de vencimiento) para alertas de CARNET_VACUNACION
    private final int diasAnticipacionVacunas;

    // Constructor con inyeccion de dependencias y propiedades de configuracion
    public RecordatorioScheduler(
            CitaRepository citaRepository,
            VacunaAlertaJdbcRepository vacunaAlertaJdbcRepository,
            NotificacionService notificacionService,
            @Value("${app.notificaciones.scheduler.enabled:true}") boolean schedulerEnabled,
            @Value("${app.notificaciones.vacunas.dias-anticipacion:7}") int diasAnticipacionVacunas) {
        this.citaRepository = citaRepository;
        this.vacunaAlertaJdbcRepository = vacunaAlertaJdbcRepository;
        this.notificacionService = notificacionService;
        this.schedulerEnabled = schedulerEnabled;
        this.diasAnticipacionVacunas = diasAnticipacionVacunas;
    }

    // Tarea programada (por defecto cada hora) para emitir RECORDATORIO_24H de citas PENDIENTE.
    @Scheduled(cron = "${app.notificaciones.scheduler.cron-recordatorios:0 0 * * * *}")
    public void programarRecordatoriosCitas24h() {
        if (!schedulerEnabled) {
            return;
        }
        generarRecordatoriosCitas24h();
    }

    // Tarea programada (por defecto diariamente a las 08:00) para emitir ALERTA_VACUNA.
    @Scheduled(cron = "${app.notificaciones.scheduler.cron-vacunas:0 0 8 * * *}")
    public void programarAlertasVacunas() {
        if (!schedulerEnabled) {
            return;
        }
        generarAlertasVacunas();
    }

    // Tarea programada (por defecto cada 15 minutos) para despachar notificaciones en cola PENDIENTE.
    @Scheduled(cron = "${app.notificaciones.scheduler.cron-cola:0 */15 * * * *}")
    public void programarDespachoColaPendientes() {
        if (!schedulerEnabled) {
            return;
        }
        despacharColaPendientes();
    }

    // Busca citas en estado PENDIENTE cuya fecha_hora_inicio cae dentro de las proximas 24 horas
    // y genera RECORDATORIO_24H de forma idempotente. Retorna la cantidad de citas notificadas.
    public int generarRecordatoriosCitas24h() {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime limiteSuperior = ahora.plusHours(HORAS_ANTICIPACION_CITA).plusSeconds(1);

        List<Cita> citasEnVentana = citaRepository
                .findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
                        ahora,
                        limiteSuperior
                );

        int generados = 0;
        for (Cita cita : citasEnVentana) {
            if (cita.getEstado() != EstadoCita.PENDIENTE) {
                continue;
            }
            if (notificacionService.notificarRecordatorio24h(cita)) {
                generados++;
            }
        }

        if (generados > 0) {
            log.info("RecordatorioScheduler genero {} recordatorio(s) RECORDATORIO_24H", generados);
        }
        return generados;
    }

    // Evalua la ultima aplicacion registrada por (id_mascota, nombre_biologico) en mascotas activas
    // cuya fecha_proxima_dosis cae en la ventana de alerta y emite ALERTA_VACUNA sin duplicados.
    public int generarAlertasVacunas() {
        int diasVentana = Math.max(diasAnticipacionVacunas, 1);
        LocalDate hoy = LocalDate.now();
        LocalDate desde = hoy.minusDays(diasVentana);
        LocalDate hasta = hoy.plusDays(diasVentana);

        List<VacunaProximaRow> dosisEnVentana = vacunaAlertaJdbcRepository.buscarUltimasDosisEnVentana(desde, hasta);

        int generadas = 0;
        for (VacunaProximaRow vacuna : dosisEnVentana) {
            if (notificacionService.notificarAlertaVacuna(vacuna)) {
                generadas++;
            }
        }

        if (generadas > 0) {
            log.info("RecordatorioScheduler genero {} alerta(s) ALERTA_VACUNA", generadas);
        }
        return generadas;
    }

    // Despacha las notificaciones programadas en cola PENDIENTE cuya fecha_programada ya llego.
    public int despacharColaPendientes() {
        int procesadas = notificacionService.procesarColaPendientes();
        if (procesadas > 0) {
            log.info("RecordatorioScheduler proceso {} notificacion(es) de la cola PENDIENTE", procesadas);
        }
        return procesadas;
    }

    // Ejecuta bajo demanda las tres rutinas de recordatorios y devuelve el resumen consolidado.
    // Se expone via endpoint administrativo para demos y pruebas sin depender del reloj del cron.
    public ResumenEjecucionRecordatoriosDTO ejecutarTodoBajoDemanda() {
        int citasNotificadas = generarRecordatoriosCitas24h();
        int vacunasNotificadas = generarAlertasVacunas();
        int colaProcesada = despacharColaPendientes();

        return ResumenEjecucionRecordatoriosDTO.builder()
                .recordatoriosCitasGenerados(citasNotificadas)
                .alertasVacunasGeneradas(vacunasNotificadas)
                .notificacionesColaProcesadas(colaProcesada)
                .fechaEjecucion(LocalDateTime.now())
                .build();
    }
}
