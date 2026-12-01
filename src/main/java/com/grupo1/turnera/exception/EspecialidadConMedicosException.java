package com.grupo1.turnera.exception;

public class EspecialidadConMedicosException extends RuntimeException {

    public EspecialidadConMedicosException(Long especialidadId) {
        super("La especialidad con id " + especialidadId
                + " tiene médicos asignados y no se puede dar de baja");
    }
}
