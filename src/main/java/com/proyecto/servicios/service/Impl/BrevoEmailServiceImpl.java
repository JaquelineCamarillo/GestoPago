package com.proyecto.servicios.service.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Pago;
import com.proyecto.servicios.enums.EstadoPago;
import com.proyecto.servicios.enums.TipoPago;
import com.proyecto.servicios.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Implementación de EmailService integrada con la API REST v3 de Brevo (Sendinblue).
 * Si BREVO_API_KEY no está configurada (modo local), simula el envío y registra el contenido
 * detallado en el log de la aplicación.
 */
@Service
@Slf4j
public class BrevoEmailServiceImpl implements EmailService {

    private final String brevoApiUrl;
    private final String brevoApiKey;
    private final String senderName;
    private final String senderEmail;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final ExecutorService executorService;

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    public BrevoEmailServiceImpl(
            @Value("${brevo.api.url:${BREVO_API_URL:https://api.brevo.com/v3/smtp/email}}") String brevoApiUrl,
            @Value("${brevo.api.key:${BREVO_API_KEY:}}") String brevoApiKey,
            @Value("${brevo.sender.name:${BREVO_SENDER_NAME:GestoPago Notificaciones}}") String senderName,
            @Value("${brevo.sender.email:${BREVO_SENDER_EMAIL:juanaolaez95@gmail.com}}") String senderEmail,
            ObjectMapper objectMapper) {
        this.brevoApiUrl = brevoApiUrl;
        this.brevoApiKey = brevoApiKey != null ? brevoApiKey.trim() : "";
        this.senderName = (senderName != null && !senderName.isBlank()) ? senderName.trim() : "GestoPago Notificaciones";
        this.senderEmail = (senderEmail != null && !senderEmail.isBlank()) ? senderEmail.trim() : "juanaolaez95@gmail.com";
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
        this.executorService = Executors.newCachedThreadPool();
    }

    @Override
    public void enviarCodigo2FA(Cliente cliente, Integer pagoId, String codigo, String nombreProducto, BigDecimal monto) {
        String correo = cliente.getCorreoElectronico();
        String titular = (cliente.getNombre() + " " + cliente.getApellidoPaterno()).trim();
        String asunto = "Tu código de confirmación GestoPago: " + codigo;

        String montoStr = monto != null ? String.format("$%.2f MXN", monto.doubleValue()) : "$0.00 MXN";
        String productoStr = (nombreProducto != null && !nombreProducto.isBlank()) ? nombreProducto : "Servicio o Recarga";

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Código de Seguridad 2FA</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #0d1117; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e6edf3;">
                    <table width="100%%" cellpadding="0" cellspacing="0" style="padding: 24px;">
                        <tr>
                            <td align="center">
                                <table width="600" cellpadding="0" cellspacing="0" style="background-color: #161b22; border: 1px solid #30363d; border-radius: 12px; overflow: hidden;">
                                    <tr>
                                        <td style="background-color: #0052cc; padding: 20px; text-align: center;">
                                            <h1 style="margin: 0; color: #ffffff; font-size: 22px; font-weight: 700; letter-spacing: 1px;">GESTOPAGO DIGITAL</h1>
                                            <p style="margin: 4px 0 0 0; color: #dbeafe; font-size: 13px;">Notificación de Seguridad Bancaria</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 28px;">
                                            <p style="font-size: 16px; margin-top: 0;">Hola, <strong>%s</strong>:</p>
                                            <p style="font-size: 14px; color: #8b949e; line-height: 1.5;">
                                                Has iniciado una solicitud de pago por <strong>%s</strong> para el producto <strong>%s</strong>.
                                                Utiliza el siguiente código de confirmación de 6 dígitos para autorizar el movimiento:
                                            </p>
                                            <div style="background-color: #0d1117; border: 2px dashed #388bfd; border-radius: 10px; padding: 18px; text-align: center; margin: 24px 0;">
                                                <span style="font-size: 36px; font-weight: 800; letter-spacing: 12px; color: #58a6ff; font-family: monospace;">%s</span>
                                                <p style="margin: 8px 0 0 0; font-size: 12px; color: #8b949e;">Válido únicamente durante los próximos 5 minutos</p>
                                            </div>
                                            <p style="font-size: 12px; color: #f85149; margin-bottom: 0;">
                                                ⚠️ <em>Importante: Nunca compartas este código con nadie. El personal de soporte de GestoPago jamás te solicitará tu código por teléfono o mensaje.</em>
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="background-color: #0d1117; border-top: 1px solid #30363d; padding: 16px; text-align: center; font-size: 11px; color: #8b949e;">
                                            Pago ID: %d • GestoPago Servicios S.A. de C.V. • Este es un correo automático, no responder.
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(titular, montoStr, productoStr, codigo, pagoId);

        enviarCorreo(correo, titular, asunto, html);
    }

    @Override
    public void enviarComprobantePago(Cliente cliente, Pago pago, String motivoRechazo) {
        String correo = cliente.getCorreoElectronico();
        String titular = (cliente.getNombre() + " " + cliente.getApellidoPaterno()).trim();
        String upc = (pago.getTrace() != null && !pago.getTrace().isBlank())
                ? pago.getTrace()
                : (pago.getId() != null ? String.valueOf(pago.getId()) : "N/A");
        String numAut = (pago.getNumAutorizacion() != null && !pago.getNumAutorizacion().isBlank())
                ? pago.getNumAutorizacion()
                : "-1";

        EstadoPago estado = pago.getEstado();
        String estadoTexto;
        String colorEstado;
        String asunto;

        if (estado == EstadoPago.COMPLETADO) {
            estadoTexto = "OPERACIÓN EXITOSA / APROBADA";
            colorEstado = "#10b981";
            asunto = "✓ Comprobante de Pago Exitoso - GestoPago [UPC: " + upc + "]";
        } else if (estado == EstadoPago.EN_REVISION) {
            estadoTexto = "OPERACIÓN EN PROCESO / EN REVISIÓN";
            colorEstado = "#f59e0b";
            asunto = "⏳ Notificación: Operación en Revisión - GestoPago [UPC: " + upc + "]";
        } else {
            estadoTexto = "OPERACIÓN RECHAZADA";
            colorEstado = "#ef4444";
            asunto = "⚠️ Notificación: Operación Rechazada - GestoPago [UPC: " + upc + "]";
        }

        String fechaStr = pago.getFechaConfirmacion() != null
                ? pago.getFechaConfirmacion().format(FORMATO_FECHA)
                : (pago.getFechaCreacion() != null ? pago.getFechaCreacion().format(FORMATO_FECHA) : LocalDateTime.now().format(FORMATO_FECHA));

        String destino = pago.getTipoPago() == TipoPago.RECARGA
                ? (pago.getTelefono() != null ? pago.getTelefono() : "N/A")
                : (pago.getReferencia() != null ? pago.getReferencia() : "N/A");

        String leyenda = pago.getLeyendaProveedor() != null ? pago.getLeyendaProveedor() : "";

        // Caja de aviso contextual según el estado (Éxito, En Revisión / Amarillo, o Rechazo / Rojo)
        String bloqueEstado;
        if (estado == EstadoPago.COMPLETADO) {
            bloqueEstado = """
                    <div style="background-color: #064e3b; border: 1px solid #10b981; border-radius: 8px; padding: 14px; margin: 18px 0;">
                        <strong style="color: #6ee7b7; font-size: 14px;">✓ Transacción Confirmada:</strong>
                        <p style="margin: 6px 0 0 0; color: #f0fdf4; font-size: 13px;">El pago fue procesado y aplicado exitosamente por el proveedor.</p>
                    </div>
                    """;
        } else if (estado == EstadoPago.EN_REVISION) {
            bloqueEstado = """
                    <div style="background-color: #451a03; border: 1px solid #f59e0b; border-radius: 8px; padding: 14px; margin: 18px 0;">
                        <strong style="color: #fde68a; font-size: 14px;">⏳ Operación en Revisión / Pendiente de Confirmación:</strong>
                        <p style="margin: 6px 0 0 0; color: #fef3c7; font-size: 13px;">El proveedor aún no confirma la transacción. Tu saldo permanece retenido en resguardo hasta la conciliación automática periódica.</p>
                    </div>
                    """;
        } else {
            String motivo = (motivoRechazo != null && !motivoRechazo.isBlank())
                    ? motivoRechazo
                    : (pago.getMensajeProveedor() != null ? pago.getMensajeProveedor() : "Rechazo por validación del proveedor.");

            bloqueEstado = """
                    <div style="background-color: #450a0a; border: 1px solid #ef4444; border-radius: 8px; padding: 14px; margin: 18px 0;">
                        <strong style="color: #fca5a5; font-size: 14px;">⚠️ Motivo del rechazo de la operación:</strong>
                        <p style="margin: 6px 0 0 0; color: #fef2f2; font-size: 13px;">%s</p>
                        <p style="margin: 6px 0 0 0; color: #94a3b8; font-size: 12px;">El saldo retenido fue reintegrado de inmediato a tu cuenta bancaria.</p>
                    </div>
                    """.formatted(motivo);
        }

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Comprobante de Transacción</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #0d1117; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e6edf3;">
                    <table width="100%%" cellpadding="0" cellspacing="0" style="padding: 24px;">
                        <tr>
                            <td align="center">
                                <table width="600" cellpadding="0" cellspacing="0" style="background-color: #161b22; border: 1px solid #30363d; border-radius: 12px; overflow: hidden;">
                                    <tr>
                                        <td style="background-color: #0052cc; padding: 20px; text-align: center;">
                                            <h1 style="margin: 0; color: #ffffff; font-size: 20px; font-weight: 700;">COMPROBANTE OFICIAL DE OPERACIÓN</h1>
                                            <p style="margin: 4px 0 0 0; color: #dbeafe; font-size: 12px;">GestoPago Servicios Digitales S.A. de C.V.</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 24px;">
                                            <div style="text-align: center; margin-bottom: 20px;">
                                                <span style="display: inline-block; padding: 6px 14px; border-radius: 20px; font-weight: 700; font-size: 13px; color: #ffffff; background-color: %s;">
                                                    %s
                                                </span>
                                            </div>

                                            %s

                                            <table width="100%%" cellpadding="8" cellspacing="0" style="border: 1px solid #30363d; border-radius: 8px; font-size: 13px; margin-bottom: 18px;">
                                                <tr style="background-color: #0d1117;">
                                                    <td style="color: #8b949e; width: 45%%;">Producto Solicitado:</td>
                                                    <td style="font-weight: 700; color: #ffffff;">%s %s</td>
                                                </tr>
                                                <tr>
                                                    <td style="color: #8b949e;">ID Servicio / ID Producto:</td>
                                                    <td style="color: #ffffff;">%d / %d</td>
                                                </tr>
                                                <tr style="background-color: #0d1117;">
                                                    <td style="color: #8b949e;">Destino (Teléfono/Ref):</td>
                                                    <td style="font-family: monospace; color: #58a6ff;">%s</td>
                                                </tr>
                                                <tr>
                                                    <td style="color: #8b949e;">Monto de la Operación:</td>
                                                    <td style="font-weight: 800; font-size: 15px; color: #ffffff;">$%.2f MXN</td>
                                                </tr>
                                                <tr style="background-color: #0d1117;">
                                                    <td style="color: #8b949e;">Número de Autorización:</td>
                                                    <td style="font-family: monospace; font-weight: 700; color: #e6edf3;">%s</td>
                                                </tr>
                                                <tr>
                                                    <td style="color: #8b949e;">Código Único (UPC):</td>
                                                    <td style="font-family: monospace; font-weight: 700; color: #58a6ff;">%s</td>
                                                </tr>
                                                <tr style="background-color: #0d1117;">
                                                    <td style="color: #8b949e;">Fecha y Hora:</td>
                                                    <td style="color: #ffffff;">%s</td>
                                                </tr>
                                                <tr>
                                                    <td style="color: #8b949e;">Cuenta Origen:</td>
                                                    <td style="font-family: monospace; color: #8b949e;">%s</td>
                                                </tr>
                                            </table>

                                            %s

                                            <div style="border-top: 1px dashed #30363d; padding-top: 14px; text-align: center; color: #8b949e; font-size: 11px;">
                                                Conserva este correo o comprobante digital para cualquier consulta o aclaración.
                                            </div>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="background-color: #0d1117; border-top: 1px solid #30363d; padding: 14px; text-align: center; font-size: 11px; color: #8b949e;">
                                            Folio: %s • GestoPago México • Titular: %s
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(
                colorEstado,
                estadoTexto,
                bloqueEstado,
                pago.getNombreServicio() != null ? pago.getNombreServicio() : "",
                pago.getNombreProducto() != null ? pago.getNombreProducto() : "",
                pago.getIdServicio() != null ? pago.getIdServicio() : 0,
                pago.getIdProducto() != null ? pago.getIdProducto() : 0,
                destino,
                pago.getMonto() != null ? pago.getMonto().doubleValue() : 0.0,
                numAut,
                upc,
                fechaStr,
                enmascararCuenta(pago.getNumeroCuenta()),
                leyenda.isEmpty() ? "" : "<div style='background-color: #0d1117; padding: 10px; border-radius: 6px; font-size: 11px; color: #8b949e; margin-bottom: 14px;'><strong>Leyenda del Servicio:</strong> " + leyenda + "</div>",
                upc,
                titular
        );

        byte[] pdfBytes = generarPdfTicket(
                titular,
                estadoTexto,
                upc,
                ((pago.getNombreServicio() != null ? pago.getNombreServicio() : "") + " " + (pago.getNombreProducto() != null ? pago.getNombreProducto() : "")).trim(),
                pago.getMonto() != null ? pago.getMonto().doubleValue() : 0.0,
                numAut,
                destino,
                fechaStr,
                enmascararCuenta(pago.getNumeroCuenta())
        );

        enviarCorreo(correo, titular, asunto, html, pdfBytes, "Comprobante_GestoPago_" + upc + ".pdf");
    }

    private String sanitizarPdf(String texto) {
        if (texto == null) return "";
        return texto.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                .replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")
                .replace("Á", "A").replace("É", "E").replace("Í", "I").replace("Ó", "O").replace("Ú", "U")
                .replace("ñ", "n").replace("Ñ", "N");
    }

    private byte[] generarPdfTicket(String titular, String estadoTexto, String upc, String producto,
                                    double monto, String autorizacion, String destino, String fecha, String cuenta) {
        StringBuilder stream = new StringBuilder();
        stream.append("BT\n");
        stream.append("/F1 16 Tf\n");
        stream.append("50 780 Td (GESTOPAGO SERVICIOS DIGITALES) Tj\n");
        stream.append("/F1 11 Tf\n");
        stream.append("0 -24 Td (COMPROBANTE OFICIAL DE OPERACION) Tj\n");
        stream.append("0 -20 Td (================================================================) Tj\n");
        stream.append("/F1 12 Tf\n");
        stream.append("0 -24 Td (ESTADO: ").append(sanitizarPdf(estadoTexto)).append(") Tj\n");
        stream.append("0 -20 Td (CODIGO UNICO / UPC: ").append(sanitizarPdf(upc)).append(") Tj\n");
        stream.append("0 -20 Td (NUMERO DE AUTORIZACION: ").append(sanitizarPdf(autorizacion)).append(") Tj\n");
        stream.append("0 -20 Td (PRODUCTO: ").append(sanitizarPdf(producto)).append(") Tj\n");
        stream.append("0 -20 Td (MONTO: $").append(String.format(java.util.Locale.US, "%.2f", monto)).append(" MXN) Tj\n");
        stream.append("0 -20 Td (DESTINO: ").append(sanitizarPdf(destino)).append(") Tj\n");
        stream.append("0 -20 Td (FECHA: ").append(sanitizarPdf(fecha)).append(") Tj\n");
        stream.append("0 -20 Td (TITULAR: ").append(sanitizarPdf(titular)).append(") Tj\n");
        stream.append("0 -20 Td (CUENTA: ").append(sanitizarPdf(cuenta)).append(") Tj\n");
        stream.append("0 -24 Td (================================================================) Tj\n");
        stream.append("/F1 9 Tf\n");
        stream.append("0 -18 Td (Conserve este comprobante como prueba oficial de la transaccion.) Tj\n");
        stream.append("0 -14 Td (GestoPago Mexico - Operacion procesada mediante API bancaria segura.) Tj\n");
        stream.append("ET\n");

        byte[] streamBytes = stream.toString().getBytes(StandardCharsets.ISO_8859_1);

        String pdf =
                "%PDF-1.4\n" +
                "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n" +
                "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n" +
                "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n" +
                "4 0 obj << /Length " + streamBytes.length + " >>\nstream\n" +
                new String(streamBytes, StandardCharsets.ISO_8859_1) + "\nendstream\nendobj\n" +
                "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n" +
                "xref\n0 6\n" +
                "0000000000 65535 f \n" +
                "0000000009 00000 n \n" +
                "0000000058 00000 n \n" +
                "0000000115 00000 n \n" +
                "0000000225 00000 n \n" +
                "0000000300 00000 n \n" +
                "trailer << /Size 6 /Root 1 0 R >>\nstartxref\n380\n%%EOF\n";

        return pdf.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Override
    public void enviarBienvenida(Cliente cliente, String numeroCuenta) {
        String correo = cliente.getCorreoElectronico();
        String titular = (cliente.getNombre() + " " + cliente.getApellidoPaterno()).trim();
        String asunto = "¡Bienvenida a GestoPago! Tu cuenta bancaria está activa";

        String html = """
                <!DOCTYPE html>
                <html>
                <body style="background-color: #0d1117; font-family: sans-serif; color: #e6edf3; padding: 20px;">
                    <div style="max-width: 600px; margin: 0 auto; background-color: #161b22; border: 1px solid #30363d; border-radius: 12px; padding: 24px;">
                        <h2 style="color: #58a6ff; margin-top: 0;">¡Bienvenida a GestoPago, %s!</h2>
                        <p style="font-size: 14px; color: #8b949e;">Tu registro se ha completado satisfactoriamente. Ya puedes realizar pagos de servicios y recargas telefónicas en tiempo real.</p>
                        <div style="background-color: #0d1117; padding: 16px; border-radius: 8px; border: 1px solid #30363d; margin: 18px 0;">
                            <p style="margin: 0; color: #8b949e; font-size: 12px;">NÚMERO DE CUENTA:</p>
                            <p style="margin: 4px 0 0 0; font-size: 18px; font-weight: bold; font-family: monospace; color: #58a6ff;">%s</p>
                            <p style="margin: 8px 0 0 0; color: #8b949e; font-size: 12px;">CORREO REGISTRADO:</p>
                            <p style="margin: 2px 0 0 0; font-size: 14px; color: #ffffff;">%s</p>
                        </div>
                        <p style="font-size: 12px; color: #8b949e;">Inicia sesión en el portal para consultar tu saldo y realizar movimientos.</p>
                    </div>
                </body>
                </html>
                """.formatted(titular, numeroCuenta, correo);

        enviarCorreo(correo, titular, asunto, html, null, null);
    }

    private void enviarCorreo(String destinatario, String nombreDestinatario, String asunto, String htmlContent) {
        enviarCorreo(destinatario, nombreDestinatario, asunto, htmlContent, null, null);
    }

    private void enviarCorreo(String destinatario, String nombreDestinatario, String asunto, String htmlContent, byte[] pdfAdjunto, String nombreArchivoPdf) {
        CompletableFuture.runAsync(() -> {
            log.info("====================================================================");
            log.info("📧 [NOTIFICACIÓN BREVO] Preparando envío de correo");
            log.info("   Destinatario : {} ({})", destinatario, nombreDestinatario);
            log.info("   Asunto       : {}", asunto);
            log.info("   Remitente    : {} <{}>", senderName, senderEmail);

            if (brevoApiKey.isBlank()) {
                log.warn("⚠️ [BREVO NO CONFIGURADO] BREVO_API_KEY está vacía.");
                log.warn("   Para que los correos lleguen a tu Gmail real, debes iniciar con:");
                log.warn("   $env:BREVO_API_KEY=\"xkeysib-tu_clave\"");
                log.warn("   $env:BREVO_SENDER_EMAIL=\"{}\"", senderEmail);
                log.info("====================================================================");
                return;
            }

            try {
                Map<String, Object> bodyMap = new HashMap<>();
                bodyMap.put("sender", Map.of("name", senderName, "email", senderEmail));
                bodyMap.put("to", List.of(Map.of("email", destinatario, "name", nombreDestinatario)));
                bodyMap.put("subject", asunto);
                bodyMap.put("htmlContent", htmlContent);

                if (pdfAdjunto != null && pdfAdjunto.length > 0) {
                    bodyMap.put("attachment", List.of(Map.of(
                            "name", nombreArchivoPdf != null ? nombreArchivoPdf : "Ticket_GestoPago.pdf",
                            "content", java.util.Base64.getEncoder().encodeToString(pdfAdjunto)
                    )));
                }

                String jsonBody = objectMapper.writeValueAsString(bodyMap);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(brevoApiUrl))
                        .header("accept", "application/json")
                        .header("api-key", brevoApiKey)
                        .header("content-type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(12))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    log.info("✅ [BREVO OK - CORREO ENVIADO] Entregado a Brevo con status {}: {}", response.statusCode(), response.body());
                } else {
                    log.error("❌ [BREVO RECHAZADO] Brevo respondió con HTTP {}: {}", response.statusCode(), response.body());
                    log.error("   Asegúrate de que el remitente '{}' esté dado de alta y verificado en https://app.brevo.com/senders", senderEmail);
                }
            } catch (Exception e) {
                log.error("❌ [BREVO EXCEPCIÓN] Fallo de conexión hacia Brevo para {}: {}", destinatario, e.getMessage());
            }
            log.info("====================================================================");
        }, executorService);
    }

    private String enmascararCuenta(String cuenta) {
        if (cuenta == null || cuenta.length() < 8) return "••••••••";
        return cuenta.substring(0, 4) + "••••••••" + cuenta.substring(cuenta.length() - 4);
    }
}
