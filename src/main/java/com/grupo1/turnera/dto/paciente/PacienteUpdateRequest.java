package com.grupo1.turnera.dto.paciente;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Edición de los datos del paciente (PUT: reemplaza todos los campos editables).
 * El DNI, el email y la contraseña no se modifican por acá: identifican la cuenta.
 */
public record PacienteUpdateRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
        String nombre,

        @NotBlank(message = "El apellido es obligatorio")
        @Size(max = 100, message = "El apellido no puede superar los 100 caracteres")
        String apellido,

        @Pattern(regexp = "\\d{6,20}", message = "El teléfono debe tener entre 6 y 20 dígitos numéricos")
        String telefono,

        @NotNull(message = "La fecha de nacimiento es obligatoria")
        @Past(message = "La fecha de nacimiento debe ser anterior a hoy")
        LocalDate fechaNacimiento,

        @Size(max = 100, message = "La obra social no puede superar los 100 caracteres")
        String obraSocial,

        @Size(max = 50, message = "El número de afiliado no puede superar los 50 caracteres")
        String numeroAfiliado
) {
}
