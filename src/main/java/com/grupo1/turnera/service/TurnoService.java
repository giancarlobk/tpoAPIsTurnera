package com.grupo1.turnera.service;

import com.grupo1.turnera.dto.turno.*;
import com.grupo1.turnera.exception.RecursoNoEncontradoException;
import com.grupo1.turnera.exception.TurnoFueraDeHorarioException;
import com.grupo1.turnera.exception.TurnoNoDisponibleException;
import com.grupo1.turnera.exception.TransicionEstadoTurnoInvalidaException;
import com.grupo1.turnera.model.*;
import com.grupo1.turnera.model.enums.DiaSemana;
import com.grupo1.turnera.model.enums.EstadoTurno;
import com.grupo1.turnera.model.enums.Rol;
import com.grupo1.turnera.repository.*;
import com.grupo1.turnera.exception.ArgumentoInvalidoException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.grupo1.turnera.exception.ConflictoHorarioPacienteException;
import org.springframework.transaction.annotation.Isolation;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.time.Clock;



@Service
@RequiredArgsConstructor
public class TurnoService {
    private static final List<String> CAMPOS_ORDENAMIENTO = List.of(
            "id", "fechaHoraInicio", "fechaHoraFin", "estado", "esSobreturned");

    private final TurnoRepository turnoRepository;
    private final DoctorRepository doctorRepository;
    private final PacienteRepository pacienteRepository;
    private final Clock clock;

    public void validarDisponibilidadPaciente(
        Long pacienteId,
        LocalDateTime inicio,
        LocalDateTime fin
) {
    if (turnoRepository.existsSolapamientoPaciente(
            pacienteId, inicio, fin)) {

        throw new ConflictoHorarioPacienteException(
                "Ya existe otro turno del paciente "
                + "que se superpone con el horario seleccionado."
        );
    }
}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TurnoResponse reservarTurno(
            ReservaTurnoRequest request, BaseUsuario actor) {

        exigirRol(actor, Rol.PACIENTE);

        Paciente paciente = pacienteRepository
                .findByIdForUpdate(actor.getId())
                .filter(p -> p.isEnabled() && p.getRol() == Rol.PACIENTE)
                .orElseThrow(() -> new AccessDeniedException("Paciente no habilitado"));

        Doctor doctor = doctorRepository
                .findByIdForUpdate(request.doctor().id())
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Médico", request.doctor().id()));

        if (!doctor.isEnabled() || doctor.getRol() != Rol.MEDICO) {
            throw new RecursoNoEncontradoException(
                    "Médico", request.doctor().id());
        }

        LocalDateTime inicio = request.fechaHoraInicio();
        LocalDateTime fin = validarSlotDisponible(doctor, inicio);

        // Validar que el paciente no tenga otro turno superpuesto.
        validarDisponibilidadPaciente(
                paciente.getId(),
                inicio,
                fin
        );

        turnoRepository.findLegacyDisponible(doctor.getId(), inicio)
                .ifPresent(legacy -> {
                    turnoRepository.delete(legacy);
                    turnoRepository.flush();
                });

        Turno turno = nuevoTurno(doctor, paciente, inicio, fin);

        turno.getHistorialEstados().add(HistorialEstadoTurno.builder()
                .turno(turno)
                .estadoAnterior(EstadoTurno.RESERVADO)
                .estadoNuevo(EstadoTurno.RESERVADO)
                .fechaCambio(LocalDateTime.now(clock))
                .usuarioIdModificador(paciente.getId())
                .rolUsuarioModificador(Rol.PACIENTE)
                .build());

        try {
            return TurnoResponse.fromEntity(
                    turnoRepository.saveAndFlush(turno));
        } catch (DataIntegrityViolationException exception) {
            throw new TurnoNoDisponibleException(doctor.getId(), inicio);
        }
    }


    /**
     * Valida que el inicio sea un slot de la agenda del médico y que esté libre; devuelve el fin del turno.
     * La usan la reserva y el carrito, así los dos aplican las mismas reglas.
     */
    
    public LocalDateTime validarSlotDisponible(
            Doctor doctor, LocalDateTime inicio) {

        // Validar que el horario todavía sea futuro.
        if (inicio == null ||
                !inicio.isAfter(LocalDateTime.now(clock))) {

            throw new ArgumentoInvalidoException(
                    "La fecha y hora del turno deben ser futuras."
            );
        }

        HorarioAtencion horario = buscarHorario(doctor, inicio)
                .orElseThrow(() -> new TurnoFueraDeHorarioException(
                        doctor.getId(), inicio.toString()));

        LocalDateTime fin =
                inicio.plusMinutes(horario.getDuracionTurnoMinutos());

        if (turnoRepository.existsSolapamiento(
                doctor.getId(), inicio, fin)) {

            throw new TurnoNoDisponibleException(
                    doctor.getId(), inicio);
        }

        return fin;
    }



    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TurnoResponse crearSobreturno(
            SobreturnoRequest request, BaseUsuario actor) {

        exigirRol(actor, Rol.MEDICO, Rol.ADMIN);

        Long doctorId;

        if (actor.getRol() == Rol.MEDICO) {
            if (request.doctor() != null &&
                    !actor.getId().equals(request.doctor().id())) {

                throw new AccessDeniedException(
                        "Solo puede crear sobreturnos en su propia agenda");
            }

            doctorId = actor.getId();

        } else {
            if (request.doctor() == null) {
                throw new ArgumentoInvalidoException(
                        "El administrador debe indicar el doctor");
            }

            doctorId = request.doctor().id();
        }

        Paciente paciente = pacienteRepository
                .findByIdForUpdate(request.paciente().id())
                .filter(p -> p.isEnabled() && p.getRol() == Rol.PACIENTE)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Paciente", request.paciente().id()));

        Doctor doctor = doctorRepository
                .findByIdForUpdate(doctorId)
                .filter(d -> d.isEnabled() && d.getRol() == Rol.MEDICO)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Médico", doctorId));

        if (!request.fechaHoraInicio().isAfter(LocalDateTime.now(clock))) {
            throw new ArgumentoInvalidoException(
                    "La fecha y hora de inicio deben ser futuras");
        }

        if (!request.fechaHoraFin().isAfter(request.fechaHoraInicio())) {
            throw new ArgumentoInvalidoException(
                    "La fecha de fin debe ser posterior al inicio");
        }

        String justificacion =
                request.justificacionSobreturned().trim();

        if (justificacion.isEmpty()) {
            throw new ArgumentoInvalidoException(
                    "La justificación es obligatoria");
        }

        // Evitar que el paciente tenga otro turno superpuesto.
        validarDisponibilidadPaciente(
                paciente.getId(),
                request.fechaHoraInicio(),
                request.fechaHoraFin()
        );

        Turno turno = nuevoTurno(
                doctor,
                paciente,
                request.fechaHoraInicio(),
                request.fechaHoraFin()
        );

        turno.setEsSobreturned(true);
        turno.setJustificacionSobreturned(justificacion);

        turno.getHistorialEstados().add(HistorialEstadoTurno.builder()
                .turno(turno)
                .estadoAnterior(EstadoTurno.RESERVADO)
                .estadoNuevo(EstadoTurno.RESERVADO)
                .fechaCambio(LocalDateTime.now(clock))
                .usuarioIdModificador(actor.getId())
                .rolUsuarioModificador(actor.getRol())
                .motivo(justificacion)
                .build());

        return TurnoResponse.fromEntity(
                turnoRepository.saveAndFlush(turno));
    }



    @Transactional
    public TurnoResponse cambiarEstado(Long turnoId, CambioEstadoTurnoRequest request, BaseUsuario actor) {
        // 1. Validar el rol del usuario.
        exigirRol(actor, Rol.PACIENTE, Rol.MEDICO, Rol.ADMIN);

        // 2. Buscar el turno con bloqueo de escritura.
        Turno turno = turnoRepository.findByIdForUpdate(turnoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Turno", turnoId));
        EstadoTurno estadoAnterior = turno.getEstado();
        EstadoTurno estadoNuevo = request.estadoDestino();

        // 3. Validar permisos del usuario.
        validarActorSobreTurno(turno, actor, estadoNuevo);

        // 4. Comprobar la transición entre estados.
        if (!transicionPermitida(estadoAnterior, estadoNuevo)) {
            throw new TransicionEstadoTurnoInvalidaException(
                    "No se permite cambiar el turno de " + estadoAnterior + " a " + estadoNuevo);
        }

        // 5. Validar las reglas temporales.
        validarReglasTemporales(turno, estadoNuevo);

        // 6. Validar el motivo.
        String motivo = request.motivo() == null ? null : request.motivo().trim();
        if ((estadoNuevo == EstadoTurno.AUSENTE
                || estadoNuevo == EstadoTurno.CANCELADO_PACIENTE
                || estadoNuevo == EstadoTurno.CANCELADO_MEDICO)
                && (motivo == null || motivo.isEmpty())) {
            throw new ArgumentoInvalidoException(
                    "El motivo es obligatorio para ausencias y cancelaciones");
        }

        // 7. Modificar el estado solo después de validar.
        turno.setEstado(estadoNuevo);
        if (estadoNuevo == EstadoTurno.CANCELADO_PACIENTE
                || estadoNuevo == EstadoTurno.CANCELADO_MEDICO) {
            turno.setOcupacionActiva(null);
        }

        // 8. Registrar el cambio en el historial.
        turno.getHistorialEstados().add(HistorialEstadoTurno.builder()
                .turno(turno).estadoAnterior(estadoAnterior).estadoNuevo(estadoNuevo)
                .fechaCambio(LocalDateTime.now(clock)).usuarioIdModificador(actor.getId())
                .rolUsuarioModificador(actor.getRol()).motivo(motivo).build());

        // 9. Guardar y devolver la respuesta.
        return TurnoResponse.fromEntity(turnoRepository.saveAndFlush(turno));
    }

    /**
     * Al dar de baja a un médico, cancela sus turnos que todavía no empezaron
     * (CANCELADO_MEDICO). Los turnos en curso o terminados no se tocan.
     * Devuelve cuántos turnos se cancelaron.
     */
    @Transactional
    public int cancelarTurnosFuturosDeDoctor(Long doctorId, BaseUsuario actor) {
        List<Turno> turnos = turnoRepository.findByDoctorIdAndEstadoInAndFechaHoraInicioAfter(
                doctorId, ESTADOS_CANCELABLES, LocalDateTime.now(clock));
        turnos.forEach(turno -> cancelarPorBaja(turno, EstadoTurno.CANCELADO_MEDICO, actor,
                "Cancelado automáticamente: el médico fue dado de baja"));
        return turnos.size();
    }

    /**
     * Al dar de baja a un paciente, cancela sus turnos que todavía no empezaron
     * (CANCELADO_PACIENTE) y libera esos horarios para otros pacientes.
     * Devuelve cuántos turnos se cancelaron.
     */
    @Transactional
    public int cancelarTurnosFuturosDePaciente(Long pacienteId, BaseUsuario actor) {
        List<Turno> turnos = turnoRepository.findByPacienteIdAndEstadoInAndFechaHoraInicioAfter(
                pacienteId, ESTADOS_CANCELABLES, LocalDateTime.now(clock));
        turnos.forEach(turno -> cancelarPorBaja(turno, EstadoTurno.CANCELADO_PACIENTE, actor,
                "Cancelado automáticamente: el paciente fue dado de baja"));
        return turnos.size();
    }

    private static final List<EstadoTurno> ESTADOS_CANCELABLES =
            List.of(EstadoTurno.RESERVADO, EstadoTurno.CONFIRMADO);

    // Misma forma que una cancelación manual: libera el horario y deja el cambio en el historial.
    private void cancelarPorBaja(Turno turno, EstadoTurno estadoNuevo, BaseUsuario actor, String motivo) {
        EstadoTurno estadoAnterior = turno.getEstado();
        turno.setEstado(estadoNuevo);
        turno.setOcupacionActiva(null);
        turno.getHistorialEstados().add(HistorialEstadoTurno.builder()
                .turno(turno).estadoAnterior(estadoAnterior).estadoNuevo(estadoNuevo)
                .fechaCambio(LocalDateTime.now(clock)).usuarioIdModificador(actor.getId())
                .rolUsuarioModificador(actor.getRol()).motivo(motivo).build());
        turnoRepository.save(turno);
    }

    private boolean transicionPermitida(EstadoTurno anterior, EstadoTurno nuevo) {
        return switch (anterior) {
            case RESERVADO -> nuevo == EstadoTurno.CONFIRMADO
                    || nuevo == EstadoTurno.CANCELADO_PACIENTE
                    || nuevo == EstadoTurno.CANCELADO_MEDICO;
            case CONFIRMADO -> nuevo == EstadoTurno.ATENDIDO
                    || nuevo == EstadoTurno.AUSENTE
                    || nuevo == EstadoTurno.CANCELADO_PACIENTE
                    || nuevo == EstadoTurno.CANCELADO_MEDICO;
            default -> false;
        };
    }

    private void validarActorSobreTurno(Turno turno, BaseUsuario actor, EstadoTurno estadoNuevo) {
        if (actor.getRol() == Rol.ADMIN) {
            return;
        }
        if (actor.getRol() == Rol.PACIENTE) {
            if (!turno.getPaciente().getId().equals(actor.getId())
                    || estadoNuevo != EstadoTurno.CANCELADO_PACIENTE) {
                throw new AccessDeniedException("El paciente solo puede cancelar sus propios turnos");
            }
            return;
        }
        if (!turno.getDoctor().getId().equals(actor.getId())) {
            throw new AccessDeniedException("El médico solo puede modificar su propia agenda");
        }
        if (estadoNuevo == EstadoTurno.CANCELADO_PACIENTE) {
            throw new AccessDeniedException("El médico no puede cancelar como paciente");
        }
    }

    private void validarReglasTemporales(Turno turno, EstadoTurno estadoNuevo) {
        LocalDateTime ahora = LocalDateTime.now(clock);
        LocalDateTime inicio = turno.getFechaHoraInicio();
        LocalDateTime fin = turno.getFechaHoraFin();

        // Verificar que el intervalo sea válido.
        if (inicio == null || fin == null || !fin.isAfter(inicio)) {
            throw new TransicionEstadoTurnoInvalidaException("El turno tiene un intervalo horario inválido");
        }

        boolean antesDelInicio = ahora.isBefore(inicio);
        boolean finalizado = !ahora.isBefore(fin);

        switch (estadoNuevo) {
            case CONFIRMADO -> {
                // Solo se puede confirmar antes del inicio.
                if (!antesDelInicio) {
                    throw new TransicionEstadoTurnoInvalidaException(
                            "No se puede confirmar un turno que ya comenzó");
                }
            }
            case ATENDIDO -> {
                // Debe haber terminado el turno.
                if (!finalizado) {
                    throw new TransicionEstadoTurnoInvalidaException(
                            "No se puede marcar ATENDIDO antes de finalizar el turno");
                }
            }
            case AUSENTE -> {
                // No se puede registrar ausencia antes del fin.
                if (!finalizado) {
                    throw new TransicionEstadoTurnoInvalidaException(
                            "No se puede marcar AUSENTE antes de finalizar el turno");
                }
            }
            case CANCELADO_PACIENTE, CANCELADO_MEDICO -> {
                // La cancelación solo se admite antes del inicio.
                if (!antesDelInicio) {
                    throw new TransicionEstadoTurnoInvalidaException(
                            "No se puede cancelar un turno que ya comenzó o finalizó");
                }
            }
            default -> {
                // Los demás estados no tienen reglas temporales adicionales.
            }
        }
    }

    @Transactional(readOnly = true)
    public List<TurnoDisponibleResponse> obtenerDisponibles(Long doctorId, LocalDate fecha) {
        LocalDate desde = fecha == null ? LocalDate.now(clock) : fecha;
        LocalDate hasta = fecha == null ? desde.plusDays(30) : desde.plusDays(1);
        LocalDateTime ahora = LocalDateTime.now(clock);
        List<Doctor> doctores = doctorId == null
                ? doctorRepository.findAll()
                : doctorRepository.findById(doctorId).map(List::of).orElse(List.of());
        List<TurnoDisponibleResponse> disponibles = new ArrayList<>();

        for (Doctor doctor : doctores) {
            if (!doctor.isEnabled() || doctor.getRol() != Rol.MEDICO) {
                continue;
            }
            List<Turno> ocupados = turnoRepository.findActivosEnRango(
                    doctor.getId(), desde.atStartOfDay(), hasta.atStartOfDay());
            for (LocalDate dia = desde; dia.isBefore(hasta); dia = dia.plusDays(1)) {
                for (HorarioAtencion horario : doctor.getHorariosAtencion()) {
                    if (horario.getDiaSemana() != convertirDia(dia.getDayOfWeek())
                            || !franjaValida(horario)) {
                        continue;
                    }
                    for (LocalTime hora = horario.getHoraInicio();
                         !hora.plusMinutes(horario.getDuracionTurnoMinutos()).isAfter(horario.getHoraFin());
                         hora = hora.plusMinutes(horario.getDuracionTurnoMinutos())) {
                        LocalDateTime inicio = LocalDateTime.of(dia, hora);
                        LocalDateTime fin = inicio.plusMinutes(horario.getDuracionTurnoMinutos());
                        if (inicio.isBefore(ahora) || tieneSolapamiento(ocupados, inicio, fin)) {
                            continue;
                        }
                        disponibles.add(new TurnoDisponibleResponse(
                                null, new UsuarioReferencia(doctor.getId()), inicio, fin));
                    }
                }
            }
        }
        return disponibles;
    }

    private boolean tieneSolapamiento(List<Turno> ocupados, LocalDateTime inicio, LocalDateTime fin) {
        return ocupados.stream().anyMatch(turno ->
                turno.getFechaHoraInicio().isBefore(fin) && turno.getFechaHoraFin().isAfter(inicio));
    }


    
/**
 * Busca un turno por ID y valida que el usuario
 * autenticado tenga permiso para consultarlo.
 *
 * PACIENTE: solo sus turnos.
 * MEDICO: solo su agenda.
 * ADMIN: cualquier turno.
 */
@Transactional(readOnly = true)
public TurnoResponse obtenerPorId(Long id, BaseUsuario actor) {

    // Verificar que el usuario tenga un rol permitido.
    exigirRol(actor, Rol.PACIENTE, Rol.MEDICO, Rol.ADMIN);

    // Buscar el turno en la base de datos.
    Turno turno = turnoRepository.findById(id)
            .orElseThrow(() ->
                    new RecursoNoEncontradoException("Turno", id)
            );

    // El administrador puede consultar cualquier turno.
    if (actor.getRol() == Rol.ADMIN) {
        return TurnoResponse.fromEntity(turno);
    }

    // El paciente solo puede consultar sus turnos.
    if (actor.getRol() == Rol.PACIENTE) {

        if (turno.getPaciente() == null ||
                !turno.getPaciente().getId().equals(actor.getId())) {

            throw new AccessDeniedException(
                    "El paciente solo puede consultar sus propios turnos"
            );
        }

        return TurnoResponse.fromEntity(turno);
    }

    // El médico solo puede consultar turnos de su agenda.
    if (actor.getRol() == Rol.MEDICO) {

        if (!turno.getDoctor().getId().equals(actor.getId())) {

            throw new AccessDeniedException(
                    "El médico solo puede consultar su propia agenda"
            );
        }

        return TurnoResponse.fromEntity(turno);
    }

    // Defensa adicional ante roles no contemplados.
    throw new AccessDeniedException(
            "No tiene permisos para consultar este turno"
    );
}

    @Transactional(readOnly = true)
    public Page<TurnoResponse> buscarTurnosConFiltros(
            Long pacienteId, Long doctorId, EstadoTurno estado,
            LocalDateTime fechaDesde, LocalDateTime fechaHasta, Pageable pageable, BaseUsuario actor) {
        exigirRol(actor, Rol.PACIENTE, Rol.MEDICO, Rol.ADMIN);
        // PACIENTE solo ve sus turnos y MEDICO solo su agenda; ADMIN puede filtrar libremente.
        if (actor.getRol() == Rol.PACIENTE) {
            if (pacienteId != null && !pacienteId.equals(actor.getId())) {
                throw new AccessDeniedException("El paciente solo puede consultar sus propios turnos");
            }
            pacienteId = actor.getId();
        } else if (actor.getRol() == Rol.MEDICO) {
            if (doctorId != null && !doctorId.equals(actor.getId())) {
                throw new AccessDeniedException("El médico solo puede consultar su propia agenda");
            }
            doctorId = actor.getId();
        }
        pageable.getSort().forEach(order -> {
            if (!CAMPOS_ORDENAMIENTO.contains(order.getProperty())) {
                throw new ArgumentoInvalidoException(
                        "Campo de ordenamiento no permitido: " + order.getProperty()
                                + ". Campos permitidos: " + String.join(", ", CAMPOS_ORDENAMIENTO));
            }
        });
        return turnoRepository.buscarConFiltros(
                pacienteId, doctorId, estado, fechaDesde, fechaHasta, pageable)
                .map(TurnoResponse::fromEntity);
    }

    private Optional<HorarioAtencion> buscarHorario(Doctor doctor,LocalDateTime inicio) {

    DiaSemana dia = convertirDia(inicio.getDayOfWeek());

    return doctor.getHorariosAtencion()
            .stream()

            // Debe corresponder al mismo día de la semana.
            .filter(horario ->horario.getDiaSemana() == dia)

            // La configuración de la franja debe ser válida.
            .filter(this::franjaValida)

            // El turno debe entrar completamente
            // dentro de ESA franja.
            .filter(horario -> turnoDentroDeFranja(horario,inicio))

            // El inicio debe coincidir con la grilla.
            .filter(horario ->inicioAlineadoConGrilla(horario,inicio)).findFirst();
    }

    private boolean franjaValida(HorarioAtencion horario) {

    if (horario.getHoraInicio() == null
            || horario.getHoraFin() == null
            || horario.getDuracionTurnoMinutos() == null) {

        return false;
    }

    /*
     * La duración siempre tiene que ser positiva.
     */
    if (horario.getDuracionTurnoMinutos() <= 0) {
        return false;
    }

    /*
     * Decisión tomada para este sistema:
     *
     * NO se permiten franjas que crucen medianoche.
     *
     * Por ejemplo:
     * 23:45 - 00:30
     *
     * se considera una configuración inválida.
     */
    return horario.getHoraFin().isAfter(horario.getHoraInicio());
    }
    private boolean turnoDentroDeFranja(HorarioAtencion horario,LocalDateTime inicioTurno) {

    LocalDateTime inicioFranja =LocalDateTime.of(inicioTurno.toLocalDate(),horario.getHoraInicio());

    LocalDateTime finFranja = LocalDateTime.of(inicioTurno.toLocalDate(),horario.getHoraFin());

    LocalDateTime finTurno =inicioTurno.plusMinutes(horario.getDuracionTurnoMinutos());

    /*
     * Debe cumplirse:
     *
     * inicio >= inicioFranja
     * fin    <= finFranja
     */
    return !inicioTurno.isBefore(inicioFranja)
            && !finTurno.isAfter(finFranja);
    }

    private boolean inicioAlineadoConGrilla(HorarioAtencion horario,LocalDateTime inicioTurno) {

    LocalDateTime inicioFranja =LocalDateTime.of(inicioTurno.toLocalDate(),horario.getHoraInicio());

    long minutosDesdeInicio = Duration.between(inicioFranja,inicioTurno).toMinutes();

    int duracion = horario.getDuracionTurnoMinutos();

    /*
     * Ejemplo:
     *
     * franja 09:00
     * duración 30
     *
     * válidos:
     * 09:00
     * 09:30
     * 10:00
     *
     * inválido:
     * 09:07
     */
    return minutosDesdeInicio >= 0
            && minutosDesdeInicio % duracion == 0;
}

    private DiaSemana convertirDia(java.time.DayOfWeek dia) {
        return switch (dia) {
            case MONDAY -> DiaSemana.LUNES;
            case TUESDAY -> DiaSemana.MARTES;
            case WEDNESDAY -> DiaSemana.MIERCOLES;
            case THURSDAY -> DiaSemana.JUEVES;
            case FRIDAY -> DiaSemana.VIERNES;
            case SATURDAY -> DiaSemana.SABADO;
            case SUNDAY -> DiaSemana.DOMINGO;
        };
    }

    private Doctor doctorActivo(Long id) {
        return doctorRepository.findById(id).filter(d -> d.isEnabled()&& d.getRol() == Rol.MEDICO)
            .orElseThrow(() ->new RecursoNoEncontradoException("Médico", id));
    }

    private Turno nuevoTurno(Doctor doctor,Paciente paciente,LocalDateTime inicio,LocalDateTime fin) {

    if (!fin.isAfter(inicio)) {
        throw new ArgumentoInvalidoException("La fecha de fin debe ser posterior al inicio");
    }

    return Turno.builder()
            .doctor(doctor)
            .paciente(paciente)
            .fechaHoraInicio(inicio)
            .fechaHoraFin(fin)
            .estado(EstadoTurno.RESERVADO)
            .esSobreturned(false)
            .ocupacionActiva(true)
            .build();
    }

    private void exigirRol(BaseUsuario actor, Rol... permitidos) {
        if (actor == null || !actor.isEnabled() || !List.of(permitidos).contains(actor.getRol())) {
            throw new AccessDeniedException("No tiene permisos para esta operación");
        }
    }
}
