package com.grupo1.turnera.repository;

import com.grupo1.turnera.model.Doctor;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DoctorRepository extends JpaRepository<Doctor, Long> {

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT d FROM Doctor d WHERE d.id = :doctorId")
        Optional<Doctor> findByIdForUpdate(@Param("doctorId") Long doctorId);

    Optional<Doctor> findByEmailIgnoreCase(String email);

        Optional<Doctor> findByDni(String dni);

        Optional<Doctor> findByMatriculaNacional(String matriculaNacional);

        Optional<Doctor> findByTelefono(String telefono);

        boolean existsByEspecialidadId(Long especialidadId);

    @Query("""
            SELECT d
            FROM Doctor d
            JOIN FETCH d.especialidad e
            WHERE d.activo = true
              AND (:especialidadId IS NULL OR e.id = :especialidadId)
              AND (:nombre IS NULL OR LOWER(d.nombre) LIKE LOWER(CONCAT('%', :nombre, '%')))
            ORDER BY d.apellido ASC, d.nombre ASC, d.id ASC
            """)
    List<Doctor> buscar(
            @Param("especialidadId") Long especialidadId,
            @Param("nombre") String nombre
    );
}
