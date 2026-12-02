package com.grupo1.turnera.service;

import com.grupo1.turnera.dto.paciente.PacienteCreateRequest;
import com.grupo1.turnera.dto.paciente.PacienteResponse;
import com.grupo1.turnera.dto.paciente.PacienteUpdateRequest;
import com.grupo1.turnera.exception.DniDuplicadoException;
import com.grupo1.turnera.exception.NumAfiliadoDuplicadoException;
import com.grupo1.turnera.exception.RecursoNoEncontradoException;
import com.grupo1.turnera.exception.TelefonoDuplicadoException;
import com.grupo1.turnera.model.BaseUsuario;
import com.grupo1.turnera.model.Paciente;
import com.grupo1.turnera.model.enums.Rol;
import com.grupo1.turnera.repository.PacienteRepository;
import com.grupo1.turnera.security.PasswordPolicyValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PacienteService {

    private final PacienteRepository pacienteRepository;
    private final EmailUnicidadService emailUnicidadService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final TurnoService turnoService;

    @Transactional
    public PacienteResponse registrarPaciente(PacienteCreateRequest request) {
        passwordPolicyValidator.validateForEncoding(request.password());

        String dni = request.dni().trim();
        String nombre = request.nombre().trim();
        String apellido = request.apellido().trim();
        String email = emailUnicidadService.normalizar(request.email());
        String telefono = normalizar(request.telefono());
        String obraSocial = normalizar(request.obraSocial());
        String numeroAfiliado = normalizar(request.numeroAfiliado());

        if (pacienteRepository.findByDni(dni).isPresent()) {
            throw new DniDuplicadoException(dni);
        }
        if (telefono != null && pacienteRepository.findByTelefono(telefono).isPresent()) {
            throw new TelefonoDuplicadoException(telefono);
        }
        if (numeroAfiliado != null && pacienteRepository.findByNumeroAfiliado(numeroAfiliado).isPresent()) {
            throw new NumAfiliadoDuplicadoException(numeroAfiliado);
        }

        emailUnicidadService.reservar(email);

        Paciente paciente = Paciente.builder()
                .dni(dni)
                .nombre(nombre)
                .apellido(apellido)
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                .telefono(telefono)
                .rol(Rol.PACIENTE)
                .activo(true)
                .fechaNacimiento(request.fechaNacimiento())
                .obraSocial(obraSocial)
                .numeroAfiliado(numeroAfiliado)
                .build();

        Paciente pacienteGuardado = pacienteRepository.save(paciente);

        return PacienteResponse.fromEntity(pacienteGuardado);
    }

    /**
     * Edita los datos del paciente. Lo puede hacer el propio paciente o un ADMIN.
     * El teléfono y el número de afiliado siguen siendo únicos, sin contar al propio paciente.
     */
    @Transactional
    public PacienteResponse actualizar(Long id, PacienteUpdateRequest request, BaseUsuario actor) {
        Paciente paciente = pacienteAutorizado(id, actor);

        String telefono = normalizar(request.telefono());
        String numeroAfiliado = normalizar(request.numeroAfiliado());

        if (telefono != null) {
            pacienteRepository.findByTelefono(telefono)
                    .filter(otro -> !otro.getId().equals(id))
                    .ifPresent(otro -> { throw new TelefonoDuplicadoException(telefono); });
        }
        if (numeroAfiliado != null) {
            pacienteRepository.findByNumeroAfiliado(numeroAfiliado)
                    .filter(otro -> !otro.getId().equals(id))
                    .ifPresent(otro -> { throw new NumAfiliadoDuplicadoException(numeroAfiliado); });
        }

        paciente.setNombre(request.nombre().trim());
        paciente.setApellido(request.apellido().trim());
        paciente.setTelefono(telefono);
        paciente.setFechaNacimiento(request.fechaNacimiento());
        paciente.setObraSocial(normalizar(request.obraSocial()));
        paciente.setNumeroAfiliado(numeroAfiliado);

        return PacienteResponse.fromEntity(pacienteRepository.save(paciente));
    }

    /**
     * Baja lógica: el paciente conserva su historial de turnos e historia clínica, pero
     * ya no puede iniciar sesión ni usar la sesión que tenía abierta. Sus turnos que
     * todavía no empezaron se cancelan (CANCELADO_PACIENTE) y esos horarios quedan libres.
     */
    @Transactional
    public void darDeBaja(Long id, BaseUsuario actor) {
        Paciente paciente = pacienteAutorizado(id, actor);
        paciente.setActivo(false);
        pacienteRepository.save(paciente);
        turnoService.cancelarTurnosFuturosDePaciente(id, actor);
    }

    /**
     * Un paciente solo opera sobre su propia cuenta (403 para cualquier otro id, exista o no,
     * así no se puede averiguar qué ids existen). Un ADMIN opera sobre cualquiera (404 si no existe).
     */
    private Paciente pacienteAutorizado(Long id, BaseUsuario actor) {
        boolean esAdmin = actor != null && actor.getRol() == Rol.ADMIN;
        boolean esElMismoPaciente = actor != null && actor.getRol() == Rol.PACIENTE && actor.getId().equals(id);
        if (!esAdmin && !esElMismoPaciente) {
            throw new AccessDeniedException("No tiene permisos para modificar este paciente");
        }
        return pacienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Paciente", id));
    }

    private String normalizar(String valor) {
        return Optional.ofNullable(valor)
                .map(texto -> texto.trim())
                .filter(texto -> !texto.isEmpty())
                .orElse(null);
    }
}
