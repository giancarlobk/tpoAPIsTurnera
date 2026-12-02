package com.grupo1.turnera;

import com.grupo1.turnera.model.Administrador;
import com.grupo1.turnera.model.BaseUsuario;
import com.grupo1.turnera.model.Doctor;
import com.grupo1.turnera.model.Especialidad;
import com.grupo1.turnera.model.HistorialEstadoTurno;
import com.grupo1.turnera.model.HorarioAtencion;
import com.grupo1.turnera.model.Paciente;
import com.grupo1.turnera.model.Turno;
import com.grupo1.turnera.model.enums.DiaSemana;
import com.grupo1.turnera.model.enums.EstadoTurno;
import com.grupo1.turnera.model.enums.Rol;
import com.grupo1.turnera.repository.TurnoRepository;
import com.grupo1.turnera.security.JwtUtil;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Edición (PUT) y baja (DELETE) de médicos, especialidades y pacientes:
 * caso feliz, 403 sin rol, 404 si no existe y 409 en conflictos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EdicionYBajaIntegrationTest {

    private static final long INEXISTENTE = 999_999L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private JwtUtil jwtUtil;
    @Autowired
    private Clock clock;
    @Autowired
    private TurnoRepository turnoRepository;

    private Especialidad cardiologia;
    private Especialidad pediatria;
    private Administrador admin;
    private Doctor doctor;
    private Doctor otroDoctor;
    private Paciente paciente;
    private Paciente otroPaciente;

    @BeforeEach
    void setUp() {
        cardiologia = persistir(Especialidad.builder().nombre("Cardiología").build());
        pediatria = persistir(Especialidad.builder().nombre("Pediatría").build());

        admin = persistir(Administrador.builder()
                .dni("20000001").nombre("Admin").apellido("Prueba").email("admin-abm@turnera.com")
                .password("x").rol(Rol.ADMIN).activo(true).build());
        doctor = persistir(Doctor.builder()
                .dni("25000001").nombre("Ana").apellido("Lopez").email("ana-abm@turnera.com")
                .password("x").rol(Rol.MEDICO).activo(true)
                .matriculaNacional("MN-ABM-1").telefono("1100000001").especialidad(cardiologia).build());
        otroDoctor = persistir(Doctor.builder()
                .dni("25000002").nombre("Bruno").apellido("Diaz").email("bruno-abm@turnera.com")
                .password("x").rol(Rol.MEDICO).activo(true)
                .matriculaNacional("MN-ABM-2").telefono("1100000002").especialidad(cardiologia).build());
        paciente = persistir(Paciente.builder()
                .dni("30000001").nombre("Carla").apellido("Gomez").email("carla-abm@turnera.com")
                .password("x").rol(Rol.PACIENTE).activo(true)
                .telefono("1100000003").numeroAfiliado("AF-1")
                .fechaNacimiento(LocalDate.of(1990, 1, 1)).build());
        otroPaciente = persistir(Paciente.builder()
                .dni("30000002").nombre("Diego").apellido("Ruiz").email("diego-abm@turnera.com")
                .password("x").rol(Rol.PACIENTE).activo(true)
                .telefono("1100000004").numeroAfiliado("AF-2")
                .fechaNacimiento(LocalDate.of(1985, 5, 5)).build());
        entityManager.flush();
    }

    @Nested
    class Medicos {

        private String body(String matricula, String telefono, long especialidadId) {
            return """
                    {"nombre":"Ana María","apellido":"López","telefono":%s,
                     "matriculaNacional":"%s","especialidadId":%d,
                     "fotoUrl":"https://example.com/ana.png","descripcion":"Cardióloga"}
                    """.formatted(telefono == null ? "null" : "\"" + telefono + "\"", matricula, especialidadId);
        }

        @Test
        void adminEditaMedico() throws Exception {
            mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("MN-ABM-1B", "1199999999", pediatria.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(doctor.getId()))
                    .andExpect(jsonPath("$.nombre").value("Ana María"))
                    .andExpect(jsonPath("$.matriculaNacional").value("MN-ABM-1B"))
                    .andExpect(jsonPath("$.especialidadId").value(pediatria.getId()))
                    .andExpect(jsonPath("$.especialidadNombre").value("Pediatría"))
                    .andExpect(jsonPath("$.descripcion").value("Cardióloga"));
        }

        @Test
        void conservarSuPropiaMatriculaYTelefonoNoEsConflicto() throws Exception {
            mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("MN-ABM-1", "1100000001", cardiologia.getId())))
                    .andExpect(status().isOk());
        }

        @Test
        void edicionRechazaMatriculaOTelefonoDeOtroMedico() throws Exception {
            mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("MN-ABM-2", null, cardiologia.getId())))
                    .andExpect(status().isConflict());

            mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("MN-ABM-1", "1100000002", cardiologia.getId())))
                    .andExpect(status().isConflict());
        }

        @Test
        void edicionResponde404SiNoExisteElMedicoOLaEspecialidad() throws Exception {
            mockMvc.perform(put("/api/admin/doctores/{id}", INEXISTENTE)
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("MN-X", null, cardiologia.getId())))
                    .andExpect(status().isNotFound());

            mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("MN-ABM-1", null, INEXISTENTE)))
                    .andExpect(status().isNotFound());
        }

        @Test
        void edicionValidaElCuerpo() throws Exception {
            mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"\",\"apellido\":\"X\",\"matriculaNacional\":\"MN\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.nombre").exists())
                    .andExpect(jsonPath("$.fieldErrors.especialidadId").exists());
        }

        @Test
        void soloAdminEditaYDaDeBajaMedicos() throws Exception {
            for (BaseUsuario sinRol : new BaseUsuario[]{paciente, doctor}) {
                mockMvc.perform(put("/api/admin/doctores/{id}", doctor.getId())
                                .header("Authorization", bearer(sinRol))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body("MN-ABM-1", null, cardiologia.getId())))
                        .andExpect(status().isForbidden());
                mockMvc.perform(delete("/api/admin/doctores/{id}", doctor.getId())
                                .header("Authorization", bearer(sinRol)))
                        .andExpect(status().isForbidden());
            }
            mockMvc.perform(delete("/api/admin/doctores/{id}", doctor.getId()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void bajaLogicaOcultaAlMedicoDeBusquedaYDisponibilidad() throws Exception {
            doctor.getHorariosAtencion().add(HorarioAtencion.builder()
                    .doctor(doctor).diaSemana(DiaSemana.LUNES)
                    .horaInicio(LocalTime.of(9, 0)).horaFin(LocalTime.of(10, 0))
                    .duracionTurnoMinutos(30).build());
            entityManager.flush();
            String doctorId = doctor.getId().toString();

            mockMvc.perform(get("/api/turnos/disponibles").param("doctorId", doctorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThan(0)));

            mockMvc.perform(delete("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNoContent());

            entityManager.flush();
            entityManager.clear();
            assertThat(entityManager.find(Doctor.class, doctor.getId()).getActivo()).isFalse();

            mockMvc.perform(get("/api/doctores"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + doctorId + ")]").isEmpty())
                    .andExpect(jsonPath("$[?(@.id == " + otroDoctor.getId() + ")]").isNotEmpty());
            mockMvc.perform(get("/api/doctores/{id}", doctor.getId()))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/turnos/disponibles").param("doctorId", doctorId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
            // La sesión que tenía abierta deja de servir.
            mockMvc.perform(get("/api/turnos").header("Authorization", bearer(doctor)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void bajaResponde404SiNoExiste() throws Exception {
            mockMvc.perform(delete("/api/admin/doctores/{id}", INEXISTENTE)
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    class Especialidades {

        @Test
        void adminEditaEspecialidad() throws Exception {
            mockMvc.perform(put("/api/admin/especialidades/{id}", pediatria.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\" Pediatría infantil \",\"descripcion\":\"Niños\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(pediatria.getId()))
                    .andExpect(jsonPath("$.nombre").value("Pediatría infantil"))
                    .andExpect(jsonPath("$.descripcion").value("Niños"));
        }

        @Test
        void cambiarSoloMayusculasDeSuPropioNombreNoEsConflicto() throws Exception {
            mockMvc.perform(put("/api/admin/especialidades/{id}", pediatria.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"PEDIATRÍA\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.nombre").value("PEDIATRÍA"));
        }

        @Test
        void edicionRechazaNombreDeOtraEspecialidad() throws Exception {
            mockMvc.perform(put("/api/admin/especialidades/{id}", pediatria.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"cardiología\"}"))
                    .andExpect(status().isConflict());
        }

        @Test
        void bajaBorraUnaEspecialidadSinMedicos() throws Exception {
            mockMvc.perform(delete("/api/admin/especialidades/{id}", pediatria.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNoContent());

            mockMvc.perform(get("/api/especialidades/{id}", pediatria.getId()))
                    .andExpect(status().isNotFound());
        }

        @Test
        void bajaResponde409SiTieneMedicosAsignadosAunqueEstenInactivos() throws Exception {
            mockMvc.perform(delete("/api/admin/especialidades/{id}", cardiologia.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("médicos asignados")));

            doctor.setActivo(false);
            otroDoctor.setActivo(false);
            entityManager.flush();
            mockMvc.perform(delete("/api/admin/especialidades/{id}", cardiologia.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isConflict());
        }

        @Test
        void edicionYBajaResponden404SiNoExiste() throws Exception {
            mockMvc.perform(put("/api/admin/especialidades/{id}", INEXISTENTE)
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"Neurología\"}"))
                    .andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/admin/especialidades/{id}", INEXISTENTE)
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNotFound());
        }

        @Test
        void soloAdminEditaYBorraEspecialidades() throws Exception {
            mockMvc.perform(put("/api/admin/especialidades/{id}", pediatria.getId())
                            .header("Authorization", bearer(paciente))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nombre\":\"Neurología\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/admin/especialidades/{id}", pediatria.getId())
                            .header("Authorization", bearer(doctor)))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    class Pacientes {

        private String body(String telefono, String numeroAfiliado) {
            return """
                    {"nombre":"Carla Inés","apellido":"Gómez","telefono":%s,
                     "fechaNacimiento":"1991-02-03","obraSocial":"OSDE","numeroAfiliado":%s}
                    """.formatted(
                    telefono == null ? "null" : "\"" + telefono + "\"",
                    numeroAfiliado == null ? "null" : "\"" + numeroAfiliado + "\"");
        }

        @Test
        void elPacienteEditaSusPropiosDatos() throws Exception {
            mockMvc.perform(put("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(paciente))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("1177777777", "AF-1")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(paciente.getId()))
                    .andExpect(jsonPath("$.nombre").value("Carla Inés"))
                    .andExpect(jsonPath("$.telefono").value("1177777777"))
                    .andExpect(jsonPath("$.fechaNacimiento").value("1991-02-03"))
                    .andExpect(jsonPath("$.obraSocial").value("OSDE"))
                    // El email y el DNI no cambian.
                    .andExpect(jsonPath("$.email").value("carla-abm@turnera.com"))
                    .andExpect(jsonPath("$.dni").value("30000001"))
                    .andExpect(jsonPath("$.password").doesNotExist());
        }

        @Test
        void elAdminEditaCualquierPaciente() throws Exception {
            mockMvc.perform(put("/api/pacientes/{id}", otroPaciente.getId())
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body(null, null)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.telefono").doesNotExist())
                    .andExpect(jsonPath("$.numeroAfiliado").doesNotExist());
        }

        @Test
        void unPacienteNoPuedeEditarNiDarDeBajaAOtro() throws Exception {
            mockMvc.perform(put("/api/pacientes/{id}", otroPaciente.getId())
                            .header("Authorization", bearer(paciente))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body(null, null)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/pacientes/{id}", otroPaciente.getId())
                            .header("Authorization", bearer(paciente)))
                    .andExpect(status().isForbidden());
            // Tampoco puede averiguar qué ids existen.
            mockMvc.perform(delete("/api/pacientes/{id}", INEXISTENTE)
                            .header("Authorization", bearer(paciente)))
                    .andExpect(status().isForbidden());
        }

        @Test
        void unMedicoNoPuedeEditarNiDarDeBajaPacientes() throws Exception {
            mockMvc.perform(put("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(doctor))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body(null, null)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(doctor)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/pacientes/{id}", paciente.getId()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void edicionRechazaTelefonoONumeroDeAfiliadoDeOtroPaciente() throws Exception {
            mockMvc.perform(put("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(paciente))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("1100000004", "AF-1")))
                    .andExpect(status().isConflict());
            mockMvc.perform(put("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(paciente))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("1100000003", "AF-2")))
                    .andExpect(status().isConflict());
        }

        @Test
        void adminRecibe404SiElPacienteNoExiste() throws Exception {
            mockMvc.perform(put("/api/pacientes/{id}", INEXISTENTE)
                            .header("Authorization", bearer(admin))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body(null, null)))
                    .andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/pacientes/{id}", INEXISTENTE)
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNotFound());
        }

        @Test
        void elPacienteSeDaDeBajaYSuSesionDejaDeServir() throws Exception {
            mockMvc.perform(delete("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(paciente)))
                    .andExpect(status().isNoContent());

            entityManager.flush();
            entityManager.clear();
            assertThat(entityManager.find(Paciente.class, paciente.getId()).getActivo()).isFalse();

            mockMvc.perform(get("/api/turnos").header("Authorization", bearer(paciente)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void elAdminDaDeBajaAUnPaciente() throws Exception {
            mockMvc.perform(delete("/api/pacientes/{id}", otroPaciente.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNoContent());
        }
    }

    @Nested
    class BajaCancelaTurnosFuturos {

        private LocalDateTime ahora;

        @BeforeEach
        void setUpReloj() {
            ahora = LocalDateTime.now(clock).withSecond(0).withNano(0);
        }

        @Test
        void bajaDeMedicoCancelaSoloSusTurnosQueTodaviaNoEmpezaron() throws Exception {
            Turno futuroReservado = turno(doctor, paciente, ahora.plusDays(2), EstadoTurno.RESERVADO);
            Turno futuroConfirmado = turno(doctor, otroPaciente, ahora.plusDays(3), EstadoTurno.CONFIRMADO);
            Turno enCurso = turno(doctor, paciente, ahora.minusMinutes(10), EstadoTurno.CONFIRMADO);
            Turno pasado = turno(doctor, paciente, ahora.minusDays(5), EstadoTurno.ATENDIDO);
            Turno yaCancelado = turno(doctor, paciente, ahora.plusDays(4), EstadoTurno.CANCELADO_PACIENTE);
            Turno deOtroMedico = turno(otroDoctor, paciente, ahora.plusDays(2), EstadoTurno.RESERVADO);
            entityManager.flush();

            mockMvc.perform(delete("/api/admin/doctores/{id}", doctor.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNoContent());
            entityManager.flush();
            entityManager.clear();

            java.util.Map<Turno, EstadoTurno> estadoOriginal = java.util.Map.of(
                    futuroReservado, EstadoTurno.RESERVADO, futuroConfirmado, EstadoTurno.CONFIRMADO);
            for (Turno cancelado : estadoOriginal.keySet()) {
                Turno recargado = recargar(cancelado);
                assertThat(recargado.getEstado()).isEqualTo(EstadoTurno.CANCELADO_MEDICO);
                assertThat(recargado.getOcupacionActiva()).isNull();
                HistorialEstadoTurno cambio = ultimoCambio(recargado);
                assertThat(cambio.getEstadoAnterior()).isEqualTo(estadoOriginal.get(cancelado));
                assertThat(cambio.getEstadoNuevo()).isEqualTo(EstadoTurno.CANCELADO_MEDICO);
                assertThat(cambio.getUsuarioIdModificador()).isEqualTo(admin.getId());
                assertThat(cambio.getRolUsuarioModificador()).isEqualTo(Rol.ADMIN);
                assertThat(cambio.getMotivo()).contains("médico fue dado de baja");
            }
            assertThat(recargar(enCurso).getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
            assertThat(recargar(pasado).getEstado()).isEqualTo(EstadoTurno.ATENDIDO);
            assertThat(recargar(yaCancelado).getEstado()).isEqualTo(EstadoTurno.CANCELADO_PACIENTE);
            assertThat(recargar(yaCancelado).getHistorialEstados()).isEmpty();
            assertThat(recargar(deOtroMedico).getEstado()).isEqualTo(EstadoTurno.RESERVADO);
        }

        @Test
        void bajaDePacienteCancelaSusTurnosFuturosYLiberaLosHorarios() throws Exception {
            Turno futuro = turno(doctor, paciente, ahora.plusDays(2), EstadoTurno.RESERVADO);
            Turno pasado = turno(doctor, paciente, ahora.minusDays(5), EstadoTurno.AUSENTE);
            Turno deOtroPaciente = turno(doctor, otroPaciente, ahora.plusDays(3), EstadoTurno.CONFIRMADO);
            entityManager.flush();

            mockMvc.perform(delete("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(paciente)))
                    .andExpect(status().isNoContent());
            entityManager.flush();
            entityManager.clear();

            Turno cancelado = recargar(futuro);
            assertThat(cancelado.getEstado()).isEqualTo(EstadoTurno.CANCELADO_PACIENTE);
            assertThat(cancelado.getOcupacionActiva()).isNull();
            HistorialEstadoTurno cambio = ultimoCambio(cancelado);
            assertThat(cambio.getUsuarioIdModificador()).isEqualTo(paciente.getId());
            assertThat(cambio.getRolUsuarioModificador()).isEqualTo(Rol.PACIENTE);
            assertThat(cambio.getMotivo()).contains("paciente fue dado de baja");

            assertThat(recargar(pasado).getEstado()).isEqualTo(EstadoTurno.AUSENTE);
            assertThat(recargar(deOtroPaciente).getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);

            // El horario liberado se puede volver a ocupar sin chocar con el índice único.
            entityManager.persist(Turno.builder()
                    .doctor(entityManager.find(Doctor.class, doctor.getId()))
                    .paciente(entityManager.find(Paciente.class, otroPaciente.getId()))
                    .fechaHoraInicio(futuro.getFechaHoraInicio()).fechaHoraFin(futuro.getFechaHoraFin())
                    .estado(EstadoTurno.RESERVADO).ocupacionActiva(true).build());
            entityManager.flush();
        }

        @Test
        void bajaHechaPorElAdminQuedaRegistradaConSuRol() throws Exception {
            Turno futuro = turno(doctor, paciente, ahora.plusDays(2), EstadoTurno.RESERVADO);
            entityManager.flush();

            mockMvc.perform(delete("/api/pacientes/{id}", paciente.getId())
                            .header("Authorization", bearer(admin)))
                    .andExpect(status().isNoContent());
            entityManager.flush();
            entityManager.clear();

            HistorialEstadoTurno cambio = ultimoCambio(recargar(futuro));
            assertThat(cambio.getEstadoNuevo()).isEqualTo(EstadoTurno.CANCELADO_PACIENTE);
            assertThat(cambio.getUsuarioIdModificador()).isEqualTo(admin.getId());
            assertThat(cambio.getRolUsuarioModificador()).isEqualTo(Rol.ADMIN);
        }

        private Turno turno(Doctor medico, Paciente titular, LocalDateTime inicio, EstadoTurno estado) {
            boolean cancelado = estado == EstadoTurno.CANCELADO_PACIENTE || estado == EstadoTurno.CANCELADO_MEDICO;
            return persistir(Turno.builder()
                    .doctor(medico).paciente(titular)
                    .fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(30))
                    .estado(estado).ocupacionActiva(cancelado ? null : true).build());
        }

        private Turno recargar(Turno turno) {
            return turnoRepository.findByIdWithHistorial(turno.getId()).orElseThrow();
        }

        private HistorialEstadoTurno ultimoCambio(Turno turno) {
            assertThat(turno.getHistorialEstados()).hasSize(1);
            return turno.getHistorialEstados().get(0);
        }
    }

    private <T> T persistir(T entidad) {
        entityManager.persist(entidad);
        return entidad;
    }

    private String bearer(BaseUsuario usuario) {
        return "Bearer " + jwtUtil.generateToken(usuario);
    }
}
