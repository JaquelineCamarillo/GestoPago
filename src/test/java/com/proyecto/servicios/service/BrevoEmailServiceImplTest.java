package com.proyecto.servicios.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.sf.Pago;
import com.proyecto.servicios.enums.EstadoPago;
import com.proyecto.servicios.enums.TipoPago;
import com.proyecto.servicios.service.Impl.BrevoEmailServiceImpl;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrevoEmailServiceImplTest {

    @Test
    void generarPdfTicket_generaPdfValidoConLeyendaYCodigoDeBarras() throws Exception {
        BrevoEmailServiceImpl service = new BrevoEmailServiceImpl(
                "https://api.brevo.com/v3/smtp/email", "", "GestoPago", "test@gestopago.mx", new ObjectMapper());

        Pago pago = new Pago();
        pago.setId(12);
        pago.setIdServicio(115);
        pago.setIdProducto(577);
        pago.setTipoPago(TipoPago.RECARGA);
        pago.setEstado(EstadoPago.COMPLETADO);
        pago.setMonto(new BigDecimal("10.00"));
        pago.setNumeroCuenta("3855800084364170");
        pago.setTrace("KJCZ7E10MY3G");

        var method = BrevoEmailServiceImpl.class.getDeclaredMethod(
                "generarPdfTicket",
                Pago.class, String.class, String.class, String.class, String.class,
                String.class, String.class, double.class, String.class, String.class,
                String.class, String.class, String.class, String.class, String.class);
        method.setAccessible(true);

        byte[] pdf = (byte[]) method.invoke(
                service,
                pago,
                "Juana Camarillo",
                "OPERACIÓN EXITOSA / APROBADA",
                "El pago fue procesado y aplicado exitosamente ante el proveedor.",
                "KJCZ7E10MY3G",
                "AT-T",
                "Recarga $10",
                10.00,
                "100302780",
                "291428168",
                null,
                "4156879188",
                "01/12/2026 00:23:18",
                "3855 **** **** 4170",
                "Estimado cliente en caso de presentar algún inconveniente con tu compra de tiempo aire por favor comunícate al *611 o al 800 333 0611. Conserva tu comprobante de pago."
        );

        assertNotNull(pdf);
        assertTrue(pdf.length > 1500, "El PDF bancario generado con OpenPDF debe tener contenido completo");
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertTrue(header.startsWith("%PDF-"), "El archivo generado debe tener cabecera PDF válida");
    }
}
