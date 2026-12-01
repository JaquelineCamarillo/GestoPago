package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Pago;

import java.math.BigDecimal;

/**
 * Servicio de notificaciones por correo electrónico transaccional con Brevo (Sendinblue).
 */
public interface EmailService {

    /**
     * Envía el código de confirmación 2FA (6 dígitos) al correo del cliente.
     */
    void enviarCodigo2FA(Cliente cliente, Integer pagoId, String codigo, String nombreProducto, BigDecimal monto);

    /**
     * Envía el comprobante/ticket generado al correo en cuanto se realice la transferencia o movimiento,
     * ya sea completado, en proceso o rechazado (especificando el motivo del rechazo).
     */
    void enviarComprobantePago(Cliente cliente, Pago pago, String motivoRechazo);

    /**
     * Envía un correo de bienvenida y confirmación de alta con el número de cuenta generado.
     */
    void enviarBienvenida(Cliente cliente, String numeroCuenta);

    /**
     * Envía un código OTP de 6 dígitos para verificar un correo electrónico durante el registro.
     */
    void enviarCodigoVerificacionCorreo(String correoDestino, String codigo);

    /**
     * Envía un código OTP de 6 dígitos para iniciar sesión con 2FA en cualquier cuenta registrada.
     */
    void enviarCodigoLogin2FA(Cliente cliente, String codigo);
}
