package com.grupo1.turnera.dto.turno;

import com.grupo1.turnera.model.BaseUsuario;
import com.grupo1.turnera.model.Doctor;
import com.grupo1.turnera.model.Turno;
import com.grupo1.turnera.model.enums.EstadoTurno;

import java.time.LocalDateTime;

/**
 * Incluye los nombres del médico, su especialidad y el paciente para que el front
 * no tenga que pedir esos recursos aparte. pacienteNombre es null si el turno no tiene paciente.
 */
public record TurnoResponse(
        Long id, UsuarioReferencia doctor, UsuarioReferencia paciente,
        String doctorNombre, String especialidad, String pacienteNombre,
        LocalDateTime fechaHoraInicio, LocalDateTime fechaHoraFin,
        EstadoTurno estado, Boolean esSobreturned, String justificacionSobreturned
) {
    public static TurnoResponse fromEntity(Turno turno) {
        Doctor doctor = turno.getDoctor();
        return new TurnoResponse(turno.getId(), new UsuarioReferencia(doctor.getId()),
                turno.getPaciente() == null ? null : new UsuarioReferencia(turno.getPaciente().getId()),
                nombreCompleto(doctor),
                doctor.getEspecialidad() == null ? null : doctor.getEspecialidad().getNombre(),
                nombreCompleto(turno.getPaciente()),
                turno.getFechaHoraInicio(), turno.getFechaHoraFin(), turno.getEstado(),
                turno.getEsSobreturned(), turno.getJustificacionSobreturned());
    }

    private static String nombreCompleto(BaseUsuario usuario) {
        if (usuario == null) {
            return null;
        }
        String nombre = ((usuario.getNombre() == null ? "" : usuario.getNombre()) + " "
                + (usuario.getApellido() == null ? "" : usuario.getApellido())).trim();
        return nombre.isEmpty() ? null : nombre;
    }
}
