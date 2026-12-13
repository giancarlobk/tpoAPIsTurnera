package com.grupo1.turnera.repository;

import com.grupo1.turnera.model.Turno;
import com.grupo1.turnera.model.enums.EstadoTurno;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface TurnoRepository extends JpaRepository<Turno, Long> {
    @Query("select distinct t from Turno t left join fetch t.historialEstados where t.id = :id")
    Optional<Turno> findByIdWithHistorial(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Turno t where t.id = :id")
    Optional<Turno> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END
            FROM Turno t
            WHERE t.doctor.id = :doctorId
              AND t.estado NOT IN (
                  com.grupo1.turnera.model.enums.EstadoTurno.DISPONIBLE,
                  com.grupo1.turnera.model.enums.EstadoTurno.CANCELADO_PACIENTE,
                  com.grupo1.turnera.model.enums.EstadoTurno.CANCELADO_MEDICO
              )
              AND t.fechaHoraInicio < :fechaHoraFin
              AND t.fechaHoraFin > :fechaHoraInicio
            """)
    boolean existsSolapamiento(
        @Param("doctorId") Long doctorId,
        @Param("fechaHoraInicio") LocalDateTime fechaHoraInicio,
        @Param("fechaHoraFin") LocalDateTime fechaHoraFin
    );

        @Query("""
            SELECT t
            FROM Turno t
            WHERE t.doctor.id = :doctorId
              AND t.fechaHoraInicio = :fechaHoraInicio
              AND t.estado = com.grupo1.turnera.model.enums.EstadoTurno.DISPONIBLE
            """)
        Optional<Turno> findLegacyDisponible(
            @Param("doctorId") Long doctorId,
            @Param("fechaHoraInicio") LocalDateTime fechaHoraInicio
        );

        @Query("""
            SELECT t
            FROM Turno t
            WHERE t.doctor.id = :doctorId
              AND t.estado NOT IN (
              com.grupo1.turnera.model.enums.EstadoTurno.DISPONIBLE,
              com.grupo1.turnera.model.enums.EstadoTurno.CANCELADO_PACIENTE,
              com.grupo1.turnera.model.enums.EstadoTurno.CANCELADO_MEDICO
              )
              AND t.fechaHoraInicio < :fechaHasta
              AND t.fechaHoraFin > :fechaDesde
            ORDER BY t.fechaHoraInicio
            """)
        List<Turno> findActivosEnRango(
            @Param("doctorId") Long doctorId,
            @Param("fechaDesde") LocalDateTime fechaDesde,
            @Param("fechaHasta") LocalDateTime fechaHasta
        );

    // Turnos que todavía no empezaron (RESERVADO o CONFIRMADO), para cancelarlos al dar de baja a alguien.
    List<Turno> findByDoctorIdAndEstadoInAndFechaHoraInicioAfter(
            Long doctorId, List<EstadoTurno> estados, LocalDateTime ahora);

    List<Turno> findByPacienteIdAndEstadoInAndFechaHoraInicioAfter(
            Long pacienteId, List<EstadoTurno> estados, LocalDateTime ahora);

    // Obtener todos los turnos por estado
    List<Turno> findByEstado(EstadoTurno estado);
    // Obtener turnos por estado y doctor
    List<Turno> findByEstadoAndDoctorId(EstadoTurno estado, Long doctorId);

    // Trae médico, especialidad y paciente en la misma consulta: TurnoResponse usa sus nombres.
    @EntityGraph(attributePaths = {"doctor", "doctor.especialidad", "paciente"})
    @Query("SELECT t FROM Turno t WHERE " +
           "(:pacienteId IS NULL OR t.paciente.id = :pacienteId) AND " +
           "(:doctorId IS NULL OR t.doctor.id = :doctorId) AND " +
           "(:estado IS NULL OR t.estado = :estado) AND " +
           "(:fechaDesde IS NULL OR t.fechaHoraInicio >= :fechaDesde) AND " +
           "(:fechaHasta IS NULL OR t.fechaHoraInicio <= :fechaHasta)")
    Page<Turno> buscarConFiltros(
            @Param("pacienteId") Long pacienteId,
            @Param("doctorId") Long doctorId,
            @Param("estado") EstadoTurno estado,
            @Param("fechaDesde") LocalDateTime fechaDesde,
            @Param("fechaHasta") LocalDateTime fechaHasta,
            Pageable pageable);
@Query("""
    SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END
    FROM Turno t
    WHERE t.paciente.id = :pacienteId
      AND t.estado IN (
          com.grupo1.turnera.model.enums.EstadoTurno.RESERVADO,
          com.grupo1.turnera.model.enums.EstadoTurno.CONFIRMADO
      )
      AND t.fechaHoraInicio < :fechaHoraFin
      AND t.fechaHoraFin > :fechaHoraInicio
    """)
boolean existsSolapamientoPaciente(
        @Param("pacienteId") Long pacienteId,
        @Param("fechaHoraInicio") LocalDateTime fechaHoraInicio,
        @Param("fechaHoraFin") LocalDateTime fechaHoraFin
);

}
