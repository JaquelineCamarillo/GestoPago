package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.NotificadorCodigo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Notificador de códigos 2FA de confirmación:
 * Envía el código por correo electrónico mediante Brevo (Sendinblue)
 * y lo registra en bitácora para depuración / Swagger UI.
 */
@Component
@Slf4j
public class NotificadorCodigoDemo implements NotificadorCodigo {

    private final EmailService emailService;

    public NotificadorCodigoDemo(EmailService emailService) {
        this.emailService = emailService;
    }

    @Override
    public String enviarCodigoConfirmacion(Cliente cliente, Integer pagoId, String codigo) {
        return enviarCodigoConfirmacion(cliente, pagoId, codigo, "Servicio o Recarga", null);
    }

    @Override
    public String enviarCodigoConfirmacion(Cliente cliente, Integer pagoId, String codigo, String nombreProducto, java.math.BigDecimal monto) {
        log.info("====================================================================");
        log.info("📧 [2FA - Correo Electrónico] Notificación de seguridad enviada vía Brevo");
        log.info("   Destinatario : {}", cliente.getCorreoElectronico());
        log.info("   Titular      : {} {}", cliente.getNombre(), cliente.getApellidoPaterno());
        log.info("   CÓDIGO 2FA   : >>> {} <<< (Válido por 5 minutos)", codigo);
        log.info("   Producto     : {}", nombreProducto);
        log.info("   Monto        : {}", monto != null ? "$" + monto + " MXN" : "N/A");
        log.info("   Pago ID      : {}", pagoId);
        log.info("====================================================================");

        try {
            emailService.enviarCodigo2FA(cliente, pagoId, codigo, nombreProducto, monto);
        } catch (Exception e) {
            log.warn("No se pudo despachar el correo 2FA: {}", e.getMessage());
        }

        return codigo;
    }
}
