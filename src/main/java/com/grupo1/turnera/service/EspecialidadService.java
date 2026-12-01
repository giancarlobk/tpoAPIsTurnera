package com.grupo1.turnera.service;

import com.grupo1.turnera.dto.especialidad.EspecialidadCreateRequest;
import com.grupo1.turnera.dto.especialidad.EspecialidadResponse;
import com.grupo1.turnera.exception.EspecialidadConMedicosException;
import com.grupo1.turnera.exception.EspecialidadDuplicadaException;
import com.grupo1.turnera.exception.RecursoNoEncontradoException;
import com.grupo1.turnera.model.Especialidad;
import com.grupo1.turnera.repository.DoctorRepository;
import com.grupo1.turnera.repository.EspecialidadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class EspecialidadService {

    private final EspecialidadRepository especialidadRepository;
    private final DoctorRepository doctorRepository;

    @Transactional(readOnly = true)
    public List<EspecialidadResponse> obtenerTodas() {
        return especialidadRepository.findAll().stream()
                .map(EspecialidadResponse::fromEntity)
                .toList();
    }

    
/**
 * Obtiene una especialidad por su identificador.
 */
@Transactional(readOnly = true)
public EspecialidadResponse obtenerPorId(Long id) {
    Especialidad especialidad =
            especialidadRepository.findById(id)
                    .orElseThrow(() ->
                            new RecursoNoEncontradoException(
                                    "Especialidad", id
                            )
                    );

    return EspecialidadResponse.fromEntity(especialidad);
}


    @Transactional
    public EspecialidadResponse crear(EspecialidadCreateRequest request) {
        String nombre = request.nombre().trim();
        String descripcion = request.descripcion() == null
                ? null
                : request.descripcion().trim();

        if (especialidadRepository.existsByNombreIgnoreCase(nombre)) {
            throw new EspecialidadDuplicadaException(nombre);
        }

        Especialidad especialidad = Especialidad.builder()
                .nombre(nombre)
                .descripcion(descripcion == null || descripcion.isEmpty() ? null : descripcion)
                .build();

        return EspecialidadResponse.fromEntity(especialidadRepository.save(especialidad));
    }

    /**
     * Edita nombre y descripción. El nombre sigue siendo único sin distinguir
     * mayúsculas, sin contar a la propia especialidad.
     */
    @Transactional
    public EspecialidadResponse actualizar(Long id, EspecialidadCreateRequest request) {
        Especialidad especialidad = especialidadRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Especialidad", id));

        String nombre = request.nombre().trim();
        String descripcion = request.descripcion() == null || request.descripcion().isBlank()
                ? null
                : request.descripcion().trim();

        if (!especialidad.getNombre().equalsIgnoreCase(nombre)
                && especialidadRepository.existsByNombreIgnoreCase(nombre)) {
            throw new EspecialidadDuplicadaException(nombre);
        }

        especialidad.setNombre(nombre);
        especialidad.setDescripcion(descripcion);
        return EspecialidadResponse.fromEntity(especialidadRepository.save(especialidad));
    }

    /**
     * Borra la especialidad. Si tiene médicos asignados (activos o dados de baja)
     * responde 409: esos médicos la siguen referenciando.
     */
    @Transactional
    public void eliminar(Long id) {
        Especialidad especialidad = especialidadRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Especialidad", id));
        if (doctorRepository.existsByEspecialidadId(id)) {
            throw new EspecialidadConMedicosException(id);
        }
        especialidadRepository.delete(especialidad);
    }
}
