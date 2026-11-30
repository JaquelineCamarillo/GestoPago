package com.proyecto.servicios.exception.clientes;

public class TelefonoDuplicadoException extends RuntimeException {
    public TelefonoDuplicadoException(String telefono) {
        super("Ya existe un cliente registrado con el telefono movil: " + telefono);
    }
}
