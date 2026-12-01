package com.grupo1.turnera.service;

import com.grupo1.turnera.dto.doctor.DoctorSummaryResponse;
import com.grupo1.turnera.dto.doctor.DoctorCreateRequest;
import com.grupo1.turnera.dto.admin.DoctorUpdateRequest;
import com.grupo1.turnera.exception.DniDuplicadoException;
import com.grupo1.turnera.exception.MatriculaDuplicadaException;
import com.grupo1.turnera.exception.RecursoNoEncontradoException;
import com.grupo1.turnera.exception.TelefonoDuplicadoException;
import com.grupo1.turnera.model.BaseUsuario;
import com.grupo1.turnera.model.Doctor;
import com.grupo1.turnera.model.Especialidad;
import com.grupo1.turnera.model.enums.Rol;
import com.grupo1.turnera.repository.DoctorRepository;
import com.grupo1.turnera.repository.EspecialidadRepository;
import com.grupo1.turnera.security.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DoctorService {

    private final DoctorRepository doctorRepository;
    private final EspecialidadRepository especialidadRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailUnicidadService emailUnicidadService;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final TurnoService turnoService;

    @Transactional(readOnly = true)
    public List<DoctorSummaryResponse> buscar(Long especialidadId, String nombre) {
        String nombreNormalizado = nombre == null ? null : nombre.trim();

        return doctorRepository.buscar(especialidadId, nombreNormalizado)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    
/**
 * Busca un médico activo por su ID.
 * Devuelve 404 cuando el profesional no existe
 * o se encuentra inactivo.
 */
@Transactional(readOnly = true)
public DoctorSummaryResponse buscarPorId(Long id) {
    Doctor doctor = doctorRepository.findById(id)
            .filter(d -> d.isEnabled() && d.getRol() == Rol.MEDICO)
            .orElseThrow(() ->
                    new RecursoNoEncontradoException("Médico", id)
            );

    return toSummary(doctor);
}


    @Transactional
    public DoctorSummaryResponse registrar(DoctorCreateRequest request) {
        return crear(
            request.dni(),
            request.nombre(),
            request.apellido(),
            request.email(),
            request.password(),
            null,
            request.matriculaNacional(),
            request.especialidadId(),
            request.fotoUrl(),
            request.descripcion()
    );
}



@Transactional
public DoctorSummaryResponse registrarDesdeAdministracion(
        com.grupo1.turnera.dto.admin.DoctorCreateRequest request) {

    return crear(
            request.dni(),
            request.nombre(),
            request.apellido(),
            request.email(),
            request.password(),
            request.telefono(),
            request.matriculaNacional(),
            request.especialidadId(),
            request.fotoUrl(),
            request.descripcion()
    );
}


   
private DoctorSummaryResponse crear(
        String dniRecibido,
        String nombre,
        String apellido,
        String emailRecibido,
        String password,
        String telefonoRecibido,
        String matriculaRecibida,
        Long especialidadId,
        String fotoUrlRecibida,
        String descripcionRecibida
) {

        passwordPolicyValidator.validateForEncoding(password);

        String dni = dniRecibido.trim();
        String email = emailUnicidadService.normalizar(emailRecibido);
        String matricula = matriculaRecibida.trim();
        String telefono = telefonoRecibido == null || telefonoRecibido.isBlank() ? null : telefonoRecibido.trim();
        String fotoUrl = fotoUrlRecibida == null || fotoUrlRecibida.isBlank()
                ? null
                : fotoUrlRecibida.trim();
    String descripcion =
        descripcionRecibida == null || descripcionRecibida.isBlank()
                ? null
                : descripcionRecibida.trim();


        if (doctorRepository.findByDni(dni).isPresent()) {
            throw new DniDuplicadoException(dni);
        }
        if (doctorRepository.findByMatriculaNacional(matricula).isPresent()) {
            throw new MatriculaDuplicadaException(matricula);
        }
        if (telefono != null && doctorRepository.findByTelefono(telefono).isPresent()) {
            throw new TelefonoDuplicadoException(telefono);
        }

        Especialidad especialidad = especialidadRepository.findById(especialidadId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Especialidad", especialidadId));

        emailUnicidadService.reservar(email);

        Doctor doctor = Doctor.builder()
                .dni(dni)
                .nombre(nombre.trim())
                .apellido(apellido.trim())
                .email(email)
                .password(passwordEncoder.encode(password))
                .telefono(telefono)
                .rol(Rol.MEDICO)
                .activo(true)
                .matriculaNacional(matricula)
                .especialidad(especialidad)
                .fotoUrl(fotoUrl)
                .descripcion(descripcion)
                .build();

        return toSummary(doctorRepository.save(doctor));
    }


    /**
     * Edita los datos de un médico (activo o no). La matrícula y el teléfono
     * siguen siendo únicos, sin contar al propio médico.
     */
    @Transactional
    public DoctorSummaryResponse actualizar(Long id, DoctorUpdateRequest request) {
        Doctor doctor = doctorRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Médico", id));

        String matricula = request.matriculaNacional().trim();
        String telefono = normalizar(request.telefono());

        doctorRepository.findByMatriculaNacional(matricula)
                .filter(otro -> !otro.getId().equals(id))
                .ifPresent(otro -> { throw new MatriculaDuplicadaException(matricula); });
        if (telefono != null) {
            doctorRepository.findByTelefono(telefono)
                    .filter(otro -> !otro.getId().equals(id))
                    .ifPresent(otro -> { throw new TelefonoDuplicadoException(telefono); });
        }

        Especialidad especialidad = especialidadRepository.findById(request.especialidadId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Especialidad", request.especialidadId()));

        doctor.setNombre(request.nombre().trim());
        doctor.setApellido(request.apellido().trim());
        doctor.setTelefono(telefono);
        doctor.setMatriculaNacional(matricula);
        doctor.setEspecialidad(especialidad);
        doctor.setFotoUrl(normalizar(request.fotoUrl()));
        doctor.setDescripcion(normalizar(request.descripcion()));

        return toSummary(doctorRepository.save(doctor));
    }

    /**
     * Baja lógica: el médico tiene turnos asociados, así que no se borra.
     * Al quedar inactivo deja de aparecer en la búsqueda y en la disponibilidad,
     * y no puede iniciar sesión. Sus turnos que todavía no empezaron se cancelan
     * (CANCELADO_MEDICO). Repetir la baja no cambia nada.
     */
    @Transactional
    public void darDeBaja(Long id, BaseUsuario actor) {
        Doctor doctor = doctorRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Médico", id));
        doctor.setActivo(false);
        doctorRepository.save(doctor);
        turnoService.cancelarTurnosFuturosDeDoctor(id, actor);
    }

    private String normalizar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

private DoctorSummaryResponse toSummary(Doctor doctor) {
    return new DoctorSummaryResponse(
            doctor.getId(),
            doctor.getNombre(),
            doctor.getApellido(),
            doctor.getMatriculaNacional(),
            doctor.getEspecialidad().getId(),
            doctor.getEspecialidad().getNombre(),
            doctor.getFotoUrl(),
            doctor.getDescripcion()
    );
}

}
