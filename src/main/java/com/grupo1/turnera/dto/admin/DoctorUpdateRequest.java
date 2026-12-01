package com.grupo1.turnera.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Edición de un médico desde la administración (PUT: reemplaza todos los campos editables).
 * El DNI, el email y la contraseña no se modifican por acá: identifican la cuenta del médico.
 */
public record DoctorUpdateRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
        String nombre,

        @NotBlank(message = "El apellido es obligatorio")
        @Size(max = 100, message = "El apellido no puede superar los 100 caracteres")
        String apellido,

        @Pattern(regexp = "\\d{6,20}", message = "El teléfono debe tener entre 6 y 20 dígitos numéricos")
        String telefono,

        @NotBlank(message = "La matrícula nacional es obligatoria")
        @Size(max = 50, message = "La matrícula no puede superar los 50 caracteres")
        String matriculaNacional,

        @NotNull(message = "La especialidad es obligatoria")
        @Positive(message = "La especialidad debe ser un identificador válido")
        Long especialidadId,

        @Size(max = 500, message = "La URL de la foto no puede superar los 500 caracteres")
        @Pattern(regexp = "^https://\\S+$", message = "La foto debe tener una URL HTTPS válida")
        String fotoUrl,

        @Size(max = 1000, message = "La descripción no puede superar los 1000 caracteres")
        String descripcion
) {
}
