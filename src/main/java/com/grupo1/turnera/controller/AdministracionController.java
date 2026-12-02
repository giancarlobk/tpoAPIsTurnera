package com.grupo1.turnera.controller;

import com.grupo1.turnera.dto.admin.DoctorCreateRequest;
import com.grupo1.turnera.dto.admin.DoctorUpdateRequest;
import com.grupo1.turnera.dto.admin.HorarioRequest;
import com.grupo1.turnera.dto.admin.HorarioResponse;
import com.grupo1.turnera.dto.doctor.DoctorSummaryResponse;
import com.grupo1.turnera.dto.especialidad.EspecialidadCreateRequest;
import com.grupo1.turnera.dto.especialidad.EspecialidadResponse;
import com.grupo1.turnera.exception.ApiErrorResponse;
import com.grupo1.turnera.model.BaseUsuario;
import com.grupo1.turnera.service.AdministracionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Administración", description = "Alta, edición y baja de médicos y especialidades, y configuración de agendas")
public class AdministracionController {

    private final AdministracionService administracionService;

    @PostMapping("/especialidades")
    @Operation(summary = "Crear especialidad", description = "Requiere autenticación con rol ADMIN.")
    public ResponseEntity<EspecialidadResponse> crearEspecialidad(@Valid @RequestBody EspecialidadCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(administracionService.crearEspecialidad(request));
    }

    @PutMapping("/especialidades/{especialidadId}")
    @Operation(summary = "Editar especialidad", description = "Reemplaza nombre y descripción. Requiere rol ADMIN.")
    @ApiResponse(responseCode = "200", description = "Especialidad actualizada",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = EspecialidadResponse.class)))
    @ApiResponse(responseCode = "400", description = "Datos inválidos",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Especialidad inexistente",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Ya existe otra especialidad con ese nombre",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    public EspecialidadResponse actualizarEspecialidad(
            @PathVariable Long especialidadId,
            @Valid @RequestBody EspecialidadCreateRequest request
    ) {
        return administracionService.actualizarEspecialidad(especialidadId, request);
    }

    @DeleteMapping("/especialidades/{especialidadId}")
    @Operation(summary = "Eliminar especialidad",
            description = "Borra la especialidad si no tiene médicos asignados. Requiere rol ADMIN.")
    @ApiResponse(responseCode = "204", description = "Especialidad eliminada")
    @ApiResponse(responseCode = "404", description = "Especialidad inexistente",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "La especialidad tiene médicos asignados",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<Void> eliminarEspecialidad(@PathVariable Long especialidadId) {
        administracionService.eliminarEspecialidad(especialidadId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/doctores")
    @Operation(summary = "Crear médico", description = "Requiere autenticación con rol ADMIN.")
    public ResponseEntity<DoctorSummaryResponse> crearDoctor(@Valid @RequestBody DoctorCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(administracionService.crearDoctor(request));
    }

    @PutMapping("/doctores/{doctorId}")
    @Operation(summary = "Editar médico",
            description = "Reemplaza los datos editables del médico (no DNI, email ni contraseña). Requiere rol ADMIN.")
    @ApiResponse(responseCode = "200", description = "Médico actualizado",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = DoctorSummaryResponse.class)))
    @ApiResponse(responseCode = "400", description = "Datos inválidos",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Médico o especialidad inexistente",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Matrícula o teléfono de otro médico",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    public DoctorSummaryResponse actualizarDoctor(
            @PathVariable Long doctorId,
            @Valid @RequestBody DoctorUpdateRequest request
    ) {
        return administracionService.actualizarDoctor(doctorId, request);
    }

    @DeleteMapping("/doctores/{doctorId}")
    @Operation(summary = "Dar de baja médico",
            description = "Baja lógica (activo = false): deja de aparecer en la búsqueda y en la disponibilidad "
                    + "y no puede iniciar sesión. Sus turnos que todavía no empezaron pasan a CANCELADO_MEDICO; "
                    + "el resto queda como historial. Requiere rol ADMIN.")
    @ApiResponse(responseCode = "204", description = "Médico dado de baja")
    @ApiResponse(responseCode = "404", description = "Médico inexistente",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<Void> darDeBajaDoctor(@PathVariable Long doctorId,
                                                @AuthenticationPrincipal BaseUsuario actor) {
        administracionService.darDeBajaDoctor(doctorId, actor);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/doctores/{doctorId}/horarios")
    @Operation(summary = "Reemplazar agenda del médico", description = "Reemplaza de forma idempotente todas las franjas del médico.")
    public List<HorarioResponse> reemplazarHorarios(
            @PathVariable Long doctorId,
            @RequestBody @NotNull List<@Valid HorarioRequest> request
    ) {
        return administracionService.reemplazarHorarios(doctorId, request);
    }
}
