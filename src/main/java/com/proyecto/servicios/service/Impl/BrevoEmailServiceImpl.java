package com.proyecto.servicios.service.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.Barcode128;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Pago;
import com.proyecto.servicios.enums.EstadoPago;
import com.proyecto.servicios.enums.TipoPago;
import com.proyecto.servicios.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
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
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Implementación de EmailService integrada con la API REST v3 de Brevo (Sendinblue).
 * Genera correos corporativos en HTML y comprobantes oficiales de operación en PDF (OpenPDF)
 * con diseño bancario, código de barras Code128 y leyenda oficial del servicio/producto.
 */
@Service
@Slf4j
public class BrevoEmailServiceImpl implements EmailService {

    private static final String LEYENDA_POR_DEFECTO =
            "Conserva este comprobante para cualquier duda o aclaración.";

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
        String titular = construirNombreTitular(cliente);
        String asunto = "Tu código de confirmación GestoPago: " + codigo;

        String montoStr = monto != null ? String.format(Locale.US, "$%,.2f MXN", monto.doubleValue()) : "$0.00 MXN";
        String productoStr = (nombreProducto != null && !nombreProducto.isBlank()) ? nombreProducto : "Servicio o Recarga";

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Código de Seguridad 2FA</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #0b1120; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e2e8f0;">
                    <table width="100%%" cellpadding="0" cellspacing="0" style="padding: 24px 12px;">
                        <tr>
                            <td align="center">
                                <table width="600" cellpadding="0" cellspacing="0" style="max-width: 600px; background-color: #111827; border: 1px solid #1e293b; border-radius: 14px; overflow: hidden;">
                                    <tr>
                                        <td style="background: linear-gradient(135deg, #1e3a8a 0%%, #0284c7 100%%); background-color: #1e3a8a; padding: 24px; text-align: center;">
                                            <h1 style="margin: 0; color: #ffffff; font-size: 22px; font-weight: 800; letter-spacing: 1px;">GESTOPAGO DIGITAL</h1>
                                            <p style="margin: 6px 0 0 0; color: #bae6fd; font-size: 13px;">Verificación de Seguridad Bancaria (2FA)</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 28px;">
                                            <p style="font-size: 15px; margin-top: 0; color: #f8fafc;">Hola, <strong>%s</strong>:</p>
                                            <p style="font-size: 14px; color: #94a3b8; line-height: 1.6;">
                                                Has iniciado una solicitud de pago por <strong style="color: #ffffff;">%s</strong> para el producto <strong style="color: #ffffff;">%s</strong>.
                                                Ingresa el siguiente código de 6 dígitos para autorizar tu operación:
                                            </p>
                                            <div style="background-color: #0b1120; border: 2px dashed #38bdf8; border-radius: 12px; padding: 20px; text-align: center; margin: 24px 0;">
                                                <span style="font-size: 36px; font-weight: 800; letter-spacing: 12px; color: #38bdf8; font-family: 'Courier New', monospace;">%s</span>
                                                <p style="margin: 10px 0 0 0; font-size: 12px; color: #94a3b8;">Vigencia única de 5 minutos</p>
                                            </div>
                                            <p style="font-size: 12px; color: #fca5a5; margin-bottom: 0; line-height: 1.5;">
                                                <strong>Importante:</strong> Nunca compartas este código con terceros. Personal de GestoPago jamás te lo solicitará por teléfono o mensaje.
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="background-color: #0b1120; border-top: 1px solid #1e293b; padding: 14px; text-align: center; font-size: 11px; color: #64748b;">
                                            Operación #%d &bull; GestoPago Servicios Digitales S.A. de C.V. &bull; Correo automático, no responder.
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(escaparHtml(titular), escaparHtml(montoStr), escaparHtml(productoStr), escaparHtml(codigo), pagoId);

        enviarCorreo(correo, titular, asunto, html);
    }

    @Override
    public void enviarComprobantePago(Cliente cliente, Pago pago, String motivoRechazo) {
        String correo = cliente.getCorreoElectronico();
        String titular = construirNombreTitular(cliente);
        String upc = (pago.getTrace() != null && !pago.getTrace().isBlank())
                ? pago.getTrace().trim()
                : (pago.getId() != null ? "GP" + pago.getId() : "N/A");
        String numAut = (pago.getNumAutorizacion() != null && !pago.getNumAutorizacion().isBlank())
                ? pago.getNumAutorizacion().trim()
                : "-1";

        EstadoPago estado = pago.getEstado();
        String estadoTexto;
        String colorEstado;
        String fondoBadgeEstado;
        String asunto;
        String resumenEstado;

        if (estado == EstadoPago.COMPLETADO) {
            estadoTexto = "OPERACIÓN EXITOSA / APROBADA";
            colorEstado = "#10b981";
            fondoBadgeEstado = "#064e3b";
            asunto = "Comprobante de Pago Exitoso - GestoPago [Folio: " + upc + "]";
            resumenEstado = "El pago fue procesado y aplicado exitosamente ante el proveedor.";
        } else if (estado == EstadoPago.EN_REVISION) {
            estadoTexto = "OPERACIÓN EN REVISIÓN / EN PROCESO";
            colorEstado = "#f59e0b";
            fondoBadgeEstado = "#451a03";
            asunto = "Operación en Revisión - GestoPago [Folio: " + upc + "]";
            resumenEstado = "El proveedor aún no confirma la transacción. Tu saldo permanece retenido en resguardo hasta la conciliación automática.";
        } else {
            estadoTexto = "OPERACIÓN RECHAZADA";
            colorEstado = "#ef4444";
            fondoBadgeEstado = "#450a0a";
            asunto = "Notificación: Operación Rechazada - GestoPago [Folio: " + upc + "]";
            resumenEstado = (motivoRechazo != null && !motivoRechazo.isBlank())
                    ? motivoRechazo.trim()
                    : (pago.getMensajeProveedor() != null && !pago.getMensajeProveedor().isBlank()
                            ? pago.getMensajeProveedor().trim()
                            : "Transacción no autorizada por el proveedor.");
        }

        String fechaStr = pago.getFechaConfirmacion() != null
                ? pago.getFechaConfirmacion().format(FORMATO_FECHA)
                : (pago.getFechaCreacion() != null ? pago.getFechaCreacion().format(FORMATO_FECHA) : LocalDateTime.now().format(FORMATO_FECHA));

        String destino = pago.getTipoPago() == TipoPago.RECARGA
                ? (pago.getTelefono() != null ? pago.getTelefono() : "N/A")
                : (pago.getReferencia() != null ? pago.getReferencia() : "N/A");

        String servicio = pago.getNombreServicio() != null ? pago.getNombreServicio().trim() : "";
        String producto = pago.getNombreProducto() != null ? pago.getNombreProducto().trim() : "";
        String cuentaEnmascarada = enmascararCuenta(pago.getNumeroCuenta());
        double monto = pago.getMonto() != null ? pago.getMonto().doubleValue() : 0.0;
        String montoFormateado = String.format(Locale.US, "$%,.2f MXN", monto);

        String leyenda = (pago.getLeyendaProveedor() != null && !pago.getLeyendaProveedor().isBlank())
                ? pago.getLeyendaProveedor().trim()
                : LEYENDA_POR_DEFECTO;

        String pin = (pago.getPinProveedor() != null && !pago.getPinProveedor().isBlank())
                ? pago.getPinProveedor().trim()
                : null;
        String idTx = (pago.getIdTxProveedor() != null && !pago.getIdTxProveedor().isBlank())
                ? pago.getIdTxProveedor().trim()
                : null;

        String bloqueEstadoHtml = construirBloqueEstadoHtml(estado, resumenEstado);
        String filasExtraHtml = construirFilasExtraHtml(idTx, pin);

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Comprobante Oficial de Operación</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #0b1120; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e2e8f0;">
                    <table width="100%%" cellpadding="0" cellspacing="0" style="padding: 24px 12px;">
                        <tr>
                            <td align="center">
                                <table width="600" cellpadding="0" cellspacing="0" style="max-width: 600px; background-color: #111827; border: 1px solid #1e293b; border-radius: 14px; overflow: hidden;">
                                    <!-- Encabezado corporativo -->
                                    <tr>
                                        <td style="background: linear-gradient(135deg, #1e3a8a 0%%, #0284c7 100%%); background-color: #1e3a8a; padding: 24px 24px 20px 24px;">
                                            <table width="100%%" cellpadding="0" cellspacing="0">
                                                <tr>
                                                    <td>
                                                        <div style="color: #ffffff; font-size: 20px; font-weight: 800; letter-spacing: 0.8px;">GESTOPAGO DIGITAL</div>
                                                        <div style="color: #bae6fd; font-size: 12px; margin-top: 3px;">COMPROBANTE OFICIAL DE OPERACIÓN</div>
                                                    </td>
                                                    <td align="right" valign="middle">
                                                        <span style="display: inline-block; background-color: rgba(255,255,255,0.16); border: 1px solid rgba(255,255,255,0.35); color: #ffffff; padding: 6px 10px; border-radius: 6px; font-family: 'Courier New', monospace; font-size: 11px; font-weight: 700;">
                                                            FOLIO: %s
                                                        </span>
                                                    </td>
                                                </tr>
                                            </table>
                                        </td>
                                    </tr>

                                    <tr>
                                        <td style="padding: 24px;">
                                            <!-- Estado -->
                                            <div style="text-align: center; margin-bottom: 16px;">
                                                <span style="display: inline-block; padding: 7px 16px; border-radius: 999px; font-weight: 800; font-size: 12px; letter-spacing: 0.6px; color: #ffffff; background-color: %s; border: 1px solid %s;">
                                                    %s
                                                </span>
                                            </div>

                                            %s

                                            <!-- Monto destacado -->
                                            <div style="background-color: #0f172a; border: 1px solid #1e293b; border-radius: 10px; padding: 16px; text-align: center; margin: 18px 0;">
                                                <div style="font-size: 11px; font-weight: 700; color: #94a3b8; letter-spacing: 1.2px;">MONTO TOTAL DE LA OPERACIÓN</div>
                                                <div style="font-size: 28px; font-weight: 900; color: #ffffff; margin-top: 4px;">%s</div>
                                            </div>

                                            <!-- Tabla de detalles -->
                                            <table width="100%%" cellpadding="10" cellspacing="0" style="border: 1px solid #1e293b; border-radius: 10px; border-collapse: separate; font-size: 13px; margin-bottom: 18px; overflow: hidden;">
                                                <tr style="background-color: #0f172a;">
                                                    <td style="color: #94a3b8; width: 44%%; border-bottom: 1px solid #1e293b;">Servicio:</td>
                                                    <td style="font-weight: 700; color: #f8fafc; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                <tr style="background-color: #111827;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">Producto:</td>
                                                    <td style="font-weight: 700; color: #f8fafc; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                <tr style="background-color: #0f172a;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">ID Servicio / ID Producto:</td>
                                                    <td style="color: #e2e8f0; text-align: right; border-bottom: 1px solid #1e293b;">%d / %d</td>
                                                </tr>
                                                <tr style="background-color: #111827;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">Destino (Teléfono / Ref):</td>
                                                    <td style="font-family: 'Courier New', monospace; font-weight: 700; color: #38bdf8; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                <tr style="background-color: #0f172a;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">Número de Autorización:</td>
                                                    <td style="font-family: 'Courier New', monospace; font-weight: 700; color: #f8fafc; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                <tr style="background-color: #111827;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">Código Único (UPC):</td>
                                                    <td style="font-family: 'Courier New', monospace; font-weight: 700; color: #38bdf8; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                %s
                                                <tr style="background-color: #0f172a;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">Fecha y Hora:</td>
                                                    <td style="color: #f8fafc; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                <tr style="background-color: #111827;">
                                                    <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">Titular:</td>
                                                    <td style="color: #f8fafc; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                                                </tr>
                                                <tr style="background-color: #0f172a;">
                                                    <td style="color: #94a3b8;">Cuenta de Débito:</td>
                                                    <td style="font-family: 'Courier New', monospace; color: #cbd5e1; text-align: right;">%s</td>
                                                </tr>
                                            </table>

                                            <!-- Leyenda y condiciones del producto/servicio -->
                                            <div style="background-color: #0f172a; border: 1px solid #1e3a8a; border-left: 4px solid #38bdf8; border-radius: 8px; padding: 14px 16px; margin-bottom: 18px;">
                                                <div style="font-size: 11px; font-weight: 800; color: #38bdf8; letter-spacing: 0.7px; text-transform: uppercase; margin-bottom: 6px;">
                                                    Leyenda y Condiciones del Servicio
                                                </div>
                                                <div style="font-size: 12.5px; color: #cbd5e1; line-height: 1.55;">
                                                    %s
                                                </div>
                                            </div>

                                            <div style="border-top: 1px dashed #334155; padding-top: 14px; text-align: center; color: #94a3b8; font-size: 11.5px; line-height: 1.5;">
                                                Adjuntamos tu comprobante oficial en formato PDF listo para imprimir o descargar.<br>
                                                Conserva este comprobante como respaldo oficial de tu operación.
                                            </div>
                                        </td>
                                    </tr>

                                    <tr>
                                        <td style="background-color: #0b1120; border-top: 1px solid #1e293b; padding: 14px; text-align: center; font-size: 11px; color: #64748b;">
                                            Folio: %s &bull; GestoPago Servicios Digitales S.A. de C.V. &bull; Titular: %s
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(
                escaparHtml(upc),
                fondoBadgeEstado,
                colorEstado,
                escaparHtml(estadoTexto),
                bloqueEstadoHtml,
                escaparHtml(montoFormateado),
                escaparHtml(servicio.isEmpty() ? "Servicio GestoPago" : servicio),
                escaparHtml(producto.isEmpty() ? servicio : producto),
                pago.getIdServicio() != null ? pago.getIdServicio() : 0,
                pago.getIdProducto() != null ? pago.getIdProducto() : 0,
                escaparHtml(destino),
                escaparHtml(numAut),
                escaparHtml(upc),
                filasExtraHtml,
                escaparHtml(fechaStr),
                escaparHtml(titular),
                escaparHtml(cuentaEnmascarada),
                escaparHtml(leyenda),
                escaparHtml(upc),
                escaparHtml(titular)
        );

        byte[] pdfBytes = generarPdfTicket(
                pago,
                titular,
                estadoTexto,
                resumenEstado,
                upc,
                servicio,
                producto,
                monto,
                numAut,
                idTx,
                pin,
                destino,
                fechaStr,
                cuentaEnmascarada,
                leyenda
        );

        enviarCorreo(correo, titular, asunto, html, pdfBytes, "Comprobante_GestoPago_" + upc + ".pdf");
    }

    private String construirBloqueEstadoHtml(EstadoPago estado, String resumenEstado) {
        if (estado == EstadoPago.COMPLETADO) {
            return """
                    <div style="background-color: #064e3b; border: 1px solid #10b981; border-radius: 10px; padding: 14px 16px; margin-bottom: 16px;">
                        <strong style="color: #6ee7b7; font-size: 13.5px;">&#10003; Transacción Confirmada</strong>
                        <p style="margin: 5px 0 0 0; color: #ecfdf5; font-size: 12.5px; line-height: 1.45;">%s</p>
                    </div>
                    """.formatted(escaparHtml(resumenEstado));
        }
        if (estado == EstadoPago.EN_REVISION) {
            return """
                    <div style="background-color: #451a03; border: 1px solid #f59e0b; border-radius: 10px; padding: 14px 16px; margin-bottom: 16px;">
                        <strong style="color: #fde68a; font-size: 13.5px;">&#9203; Operación en Revisión / Pendiente de Confirmación</strong>
                        <p style="margin: 5px 0 0 0; color: #fef3c7; font-size: 12.5px; line-height: 1.45;">%s</p>
                    </div>
                    """.formatted(escaparHtml(resumenEstado));
        }
        return """
                <div style="background-color: #450a0a; border: 1px solid #ef4444; border-radius: 10px; padding: 14px 16px; margin-bottom: 16px;">
                    <strong style="color: #fca5a5; font-size: 13.5px;">&#9888; Motivo del rechazo de la operación</strong>
                    <p style="margin: 5px 0 0 0; color: #fef2f2; font-size: 12.5px; line-height: 1.45;">%s</p>
                    <p style="margin: 6px 0 0 0; color: #cbd5e1; font-size: 11.5px;">El saldo retenido fue reintegrado de inmediato a tu cuenta.</p>
                </div>
                """.formatted(escaparHtml(resumenEstado));
    }

    private String construirFilasExtraHtml(String idTx, String pin) {
        StringBuilder sb = new StringBuilder();
        if (idTx != null && !idTx.isBlank()) {
            sb.append("""
                    <tr style="background-color: #0f172a;">
                        <td style="color: #94a3b8; border-bottom: 1px solid #1e293b;">ID Transacción Proveedor:</td>
                        <td style="font-family: 'Courier New', monospace; color: #e2e8f0; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                    </tr>
                    """.formatted(escaparHtml(idTx)));
        }
        if (pin != null && !pin.isBlank()) {
            sb.append("""
                    <tr style="background-color: #172554;">
                        <td style="color: #93c5fd; font-weight: 700; border-bottom: 1px solid #1e293b;">PIN / Código de Canje:</td>
                        <td style="font-family: 'Courier New', monospace; font-weight: 800; color: #ffffff; font-size: 14px; text-align: right; border-bottom: 1px solid #1e293b;">%s</td>
                    </tr>
                    """.formatted(escaparHtml(pin)));
        }
        return sb.toString();
    }

    /**
     * Genera un comprobante oficial en PDF con diseño bancario profesional usando OpenPDF:
     * encabezado azul marino, banner de estado por color, bloque de monto destacado,
     * tabla de detalles estructurada, caja de leyenda oficial del producto y código de barras Code128.
     */
    byte[] generarPdfTicket(Pago pago,
                            String titular,
                            String estadoTexto,
                            String resumenEstado,
                            String upc,
                            String servicio,
                            String producto,
                            double monto,
                            String autorizacion,
                            String idTx,
                            String pin,
                            String destino,
                            String fecha,
                            String cuenta,
                            String leyenda) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 38, 38, 34, 34);
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            document.addTitle("Comprobante_GestoPago_" + upc);
            document.addAuthor("GestoPago Servicios Digitales S.A. de C.V.");
            document.open();

            // Paleta corporativa
            Color navy = new Color(30, 58, 138);       // #1E3A8A
            Color skyLight = new Color(186, 230, 253); // #BAE6FD
            Color slateDark = new Color(15, 23, 42);   // #0F172A
            Color slateText = new Color(51, 65, 85);   // #334155
            Color slateMuted = new Color(100, 116, 139); // #64748B
            Color borderGray = new Color(226, 232, 240); // #E2E8F0
            Color bgSoft = new Color(248, 250, 252);   // #F8FAFC
            Color blueAccent = new Color(29, 78, 216); // #1D4ED8
            Color blueTint = new Color(239, 246, 255); // #EFF6FF

            EstadoPago estado = pago.getEstado();
            Color colorEstado;
            Color fondoEstado;
            Color textoEstadoDetalle;
            if (estado == EstadoPago.COMPLETADO) {
                colorEstado = new Color(16, 185, 129);
                fondoEstado = new Color(236, 253, 245);
                textoEstadoDetalle = new Color(6, 95, 70);
            } else if (estado == EstadoPago.EN_REVISION) {
                colorEstado = new Color(245, 158, 11);
                fondoEstado = new Color(255, 251, 235);
                textoEstadoDetalle = new Color(146, 64, 14);
            } else {
                colorEstado = new Color(239, 68, 68);
                fondoEstado = new Color(254, 242, 242);
                textoEstadoDetalle = new Color(153, 27, 27);
            }

            // Tipografías (Helvetica soporta acentos españoles y ñ en WinAnsi)
            Font fTituloHeader = new Font(Font.HELVETICA, 16, Font.BOLD, Color.WHITE);
            Font fSubHeader = new Font(Font.HELVETICA, 9, Font.BOLD, skyLight);
            Font fFolioBadge = new Font(Font.COURIER, 9.5f, Font.BOLD, navy);
            Font fEstadoTitulo = new Font(Font.HELVETICA, 13, Font.BOLD, colorEstado);
            Font fEstadoSub = new Font(Font.HELVETICA, 9.5f, Font.NORMAL, textoEstadoDetalle);
            Font fMontoLabel = new Font(Font.HELVETICA, 8.5f, Font.BOLD, slateMuted);
            Font fMontoValor = new Font(Font.HELVETICA, 24, Font.BOLD, slateDark);
            Font fEtiqueta = new Font(Font.HELVETICA, 9.5f, Font.BOLD, slateMuted);
            Font fValor = new Font(Font.HELVETICA, 9.5f, Font.BOLD, slateDark);
            Font fValorMono = new Font(Font.COURIER, 9.5f, Font.BOLD, blueAccent);
            Font fLeyendaTitulo = new Font(Font.HELVETICA, 9, Font.BOLD, navy);
            Font fLeyendaCuerpo = new Font(Font.HELVETICA, 8.8f, Font.NORMAL, slateText);
            Font fPieFuerte = new Font(Font.HELVETICA, 8, Font.BOLD, slateMuted);
            Font fPieSuave = new Font(Font.HELVETICA, 7.8f, Font.NORMAL, new Color(148, 163, 184));

            // 1. Encabezado Corporativo
            PdfPTable header = new PdfPTable(new float[]{68f, 32f});
            header.setWidthPercentage(100);
            header.setSpacingAfter(14f);

            PdfPCell leftHeader = new PdfPCell();
            leftHeader.setBackgroundColor(navy);
            leftHeader.setBorder(Rectangle.NO_BORDER);
            leftHeader.setPadding(16f);
            Paragraph pBrand = new Paragraph("GESTOPAGO SERVICIOS DIGITALES", fTituloHeader);
            Paragraph pSub = new Paragraph("COMPROBANTE OFICIAL DE OPERACIÓN", fSubHeader);
            pSub.setSpacingBefore(3f);
            leftHeader.addElement(pBrand);
            leftHeader.addElement(pSub);
            header.addCell(leftHeader);

            PdfPCell rightHeader = new PdfPCell();
            rightHeader.setBackgroundColor(navy);
            rightHeader.setBorder(Rectangle.NO_BORDER);
            rightHeader.setVerticalAlignment(Element.ALIGN_MIDDLE);
            rightHeader.setHorizontalAlignment(Element.ALIGN_RIGHT);
            rightHeader.setPadding(14f);

            PdfPTable badge = new PdfPTable(1);
            badge.setWidthPercentage(100);
            PdfPCell badgeCell = new PdfPCell(new Phrase("FOLIO: " + upc, fFolioBadge));
            badgeCell.setBackgroundColor(blueTint);
            badgeCell.setBorderColor(skyLight);
            badgeCell.setBorderWidth(1f);
            badgeCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            badgeCell.setPaddingTop(6f);
            badgeCell.setPaddingBottom(6f);
            badgeCell.setPaddingLeft(6f);
            badgeCell.setPaddingRight(6f);
            badge.addCell(badgeCell);
            rightHeader.addElement(badge);
            header.addCell(rightHeader);

            document.add(header);

            // 2. Banner de Estado
            PdfPTable statusBox = new PdfPTable(1);
            statusBox.setWidthPercentage(100);
            statusBox.setSpacingAfter(14f);
            PdfPCell statusCell = new PdfPCell();
            statusCell.setBackgroundColor(fondoEstado);
            statusCell.setBorderColor(colorEstado);
            statusCell.setBorderWidth(1.2f);
            statusCell.setPaddingTop(10f);
            statusCell.setPaddingBottom(10f);
            statusCell.setPaddingLeft(14f);
            statusCell.setPaddingRight(14f);

            Paragraph pEstTitle = new Paragraph(estadoTexto, fEstadoTitulo);
            pEstTitle.setAlignment(Element.ALIGN_CENTER);
            statusCell.addElement(pEstTitle);

            String textoResumenPdf = estado == EstadoPago.FALLIDO
                    ? "Motivo: " + resumenEstado + " El saldo retenido fue reintegrado a tu cuenta."
                    : resumenEstado;
            Paragraph pEstSub = new Paragraph(textoResumenPdf, fEstadoSub);
            pEstSub.setAlignment(Element.ALIGN_CENTER);
            pEstSub.setSpacingBefore(4f);
            statusCell.addElement(pEstSub);

            statusBox.addCell(statusCell);
            document.add(statusBox);

            // 3. Bloque de Monto Destacado
            PdfPTable montoBox = new PdfPTable(1);
            montoBox.setWidthPercentage(100);
            montoBox.setSpacingAfter(14f);
            PdfPCell montoCell = new PdfPCell();
            montoCell.setBackgroundColor(bgSoft);
            montoCell.setBorderColor(borderGray);
            montoCell.setBorderWidth(1f);
            montoCell.setPaddingTop(12f);
            montoCell.setPaddingBottom(12f);

            Paragraph pMLabel = new Paragraph("MONTO TOTAL DE LA OPERACIÓN", fMontoLabel);
            pMLabel.setAlignment(Element.ALIGN_CENTER);
            Paragraph pMVal = new Paragraph(String.format(Locale.US, "$%,.2f MXN", monto), fMontoValor);
            pMVal.setAlignment(Element.ALIGN_CENTER);
            pMVal.setSpacingBefore(3f);

            montoCell.addElement(pMLabel);
            montoCell.addElement(pMVal);
            montoBox.addCell(montoCell);
            document.add(montoBox);

            // 4. Tabla Estructurada de Detalles
            PdfPTable detalles = new PdfPTable(new float[]{42f, 58f});
            detalles.setWidthPercentage(100);
            detalles.setSpacingAfter(14f);

            boolean alterna = false;
            agregarFilaDetalle(detalles, "Fecha y Hora:", fecha, fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            agregarFilaDetalle(detalles, "Servicio:", servicio.isEmpty() ? "Servicio GestoPago" : servicio, fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            if (!producto.isEmpty()) {
                agregarFilaDetalle(detalles, "Producto:", producto, fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            }
            agregarFilaDetalle(detalles, "ID Servicio / ID Producto:",
                    (pago.getIdServicio() != null ? pago.getIdServicio() : 0) + " / " + (pago.getIdProducto() != null ? pago.getIdProducto() : 0),
                    fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            agregarFilaDetalle(detalles, "Destino / Referencia:", destino, fEtiqueta, fValorMono, alterna = !alterna, bgSoft, borderGray);
            agregarFilaDetalle(detalles, "Titular:", titular, fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            agregarFilaDetalle(detalles, "Cuenta de Débito:", cuenta, fEtiqueta, fValorMono, alterna = !alterna, bgSoft, borderGray);
            agregarFilaDetalle(detalles, "Número de Autorización:", autorizacion, fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            agregarFilaDetalle(detalles, "Código Único (UPC):", upc, fEtiqueta, fValorMono, alterna = !alterna, bgSoft, borderGray);
            if (idTx != null && !idTx.isBlank()) {
                agregarFilaDetalle(detalles, "ID Transacción Proveedor:", idTx, fEtiqueta, fValor, alterna = !alterna, bgSoft, borderGray);
            }
            if (pin != null && !pin.isBlank()) {
                agregarFilaDetalle(detalles, "PIN / Código de Canje:", pin, fEtiqueta, fValorMono, alterna = !alterna, bgSoft, borderGray);
            }
            document.add(detalles);

            // 5. Caja de Leyenda Oficial del Producto/Servicio
            PdfPTable leyendaBox = new PdfPTable(1);
            leyendaBox.setWidthPercentage(100);
            leyendaBox.setSpacingAfter(16f);

            PdfPCell leyendaCell = new PdfPCell();
            leyendaCell.setBackgroundColor(blueTint);
            leyendaCell.setBorderColor(borderGray);
            leyendaCell.setBorderWidth(0.8f);
            leyendaCell.setBorderColorLeft(blueAccent);
            leyendaCell.setBorderWidthLeft(3.5f);
            leyendaCell.setPaddingTop(10f);
            leyendaCell.setPaddingBottom(10f);
            leyendaCell.setPaddingLeft(12f);
            leyendaCell.setPaddingRight(12f);

            Paragraph pLeyTitle = new Paragraph("LEYENDA Y CONDICIONES DEL SERVICIO:", fLeyendaTitulo);
            Paragraph pLeyBody = new Paragraph(leyenda, fLeyendaCuerpo);
            pLeyBody.setSpacingBefore(4f);
            pLeyBody.setLeading(13f);
            leyendaCell.addElement(pLeyTitle);
            leyendaCell.addElement(pLeyBody);
            leyendaBox.addCell(leyendaCell);
            document.add(leyendaBox);

            // 6. Código de Barras Oficial Code128
            try {
                PdfContentByte cb = writer.getDirectContent();
                Barcode128 barcode = new Barcode128();
                barcode.setCode(upc);
                barcode.setCodeType(Barcode128.CODE128);
                barcode.setBarHeight(34f);
                barcode.setX(1.1f);
                Image barcodeImg = barcode.createImageWithBarcode(cb, slateDark, slateMuted);
                barcodeImg.setAlignment(Element.ALIGN_CENTER);
                document.add(barcodeImg);
            } catch (Exception e) {
                log.warn("No se pudo dibujar código de barras en PDF para UPC={}: {}", upc, e.getMessage());
            }

            Paragraph pNota = new Paragraph("CONSERVE ESTE TICKET COMO PRUEBA OFICIAL DE SU TRANSACCIÓN", fPieFuerte);
            pNota.setAlignment(Element.ALIGN_CENTER);
            pNota.setSpacingBefore(8f);
            pNota.setSpacingAfter(12f);
            document.add(pNota);

            // 7. Pie Institucional
            PdfPTable footer = new PdfPTable(new float[]{55f, 45f});
            footer.setWidthPercentage(100);

            PdfPCell fLeft = new PdfPCell(new Phrase("GestoPago Servicios Digitales S.A. de C.V.", fPieSuave));
            fLeft.setBorder(Rectangle.TOP);
            fLeft.setBorderColorTop(borderGray);
            fLeft.setPaddingTop(8f);
            footer.addCell(fLeft);

            PdfPCell fRight = new PdfPCell(new Phrase("Operación procesada mediante API bancaria segura", fPieSuave));
            fRight.setBorder(Rectangle.TOP);
            fRight.setBorderColorTop(borderGray);
            fRight.setHorizontalAlignment(Element.ALIGN_RIGHT);
            fRight.setPaddingTop(8f);
            footer.addCell(fRight);

            document.add(footer);
            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            log.error("Error generando comprobante PDF con OpenPDF para UPC={}: {}", upc, e.getMessage());
            return null;
        }
    }

    private void agregarFilaDetalle(PdfPTable tabla, String etiqueta, String valor,
                                    Font fEtiqueta, Font fValor, boolean sombreado,
                                    Color bgSoft, Color borderGray) {
        Color bg = sombreado ? bgSoft : Color.WHITE;

        PdfPCell cLabel = new PdfPCell(new Phrase(etiqueta, fEtiqueta));
        cLabel.setBackgroundColor(bg);
        cLabel.setBorder(Rectangle.BOTTOM);
        cLabel.setBorderColorBottom(borderGray);
        cLabel.setBorderWidthBottom(0.6f);
        cLabel.setPaddingTop(6.5f);
        cLabel.setPaddingBottom(6.5f);
        cLabel.setPaddingLeft(10f);
        cLabel.setPaddingRight(6f);

        PdfPCell cVal = new PdfPCell(new Phrase(valor != null ? valor : "N/A", fValor));
        cVal.setBackgroundColor(bg);
        cVal.setBorder(Rectangle.BOTTOM);
        cVal.setBorderColorBottom(borderGray);
        cVal.setBorderWidthBottom(0.6f);
        cVal.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cVal.setPaddingTop(6.5f);
        cVal.setPaddingBottom(6.5f);
        cVal.setPaddingLeft(6f);
        cVal.setPaddingRight(10f);

        tabla.addCell(cLabel);
        tabla.addCell(cVal);
    }

    @Override
    public void enviarBienvenida(Cliente cliente, String numeroCuenta) {
        String correo = cliente.getCorreoElectronico();
        String titular = construirNombreTitular(cliente);
        String asunto = "¡Bienvenida a GestoPago! Tu cuenta bancaria está activa";

        String html = """
                <!DOCTYPE html>
                <html>
                <body style="background-color: #0b1120; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e2e8f0; padding: 24px 12px;">
                    <div style="max-width: 600px; margin: 0 auto; background-color: #111827; border: 1px solid #1e293b; border-radius: 14px; overflow: hidden;">
                        <div style="background: linear-gradient(135deg, #1e3a8a 0%%, #0284c7 100%%); background-color: #1e3a8a; padding: 24px; text-align: center;">
                            <h1 style="margin: 0; color: #ffffff; font-size: 20px; font-weight: 800;">GESTOPAGO DIGITAL</h1>
                            <p style="margin: 4px 0 0 0; color: #bae6fd; font-size: 12px;">Bienvenido a tu cuenta de pagos y servicios</p>
                        </div>
                        <div style="padding: 24px;">
                            <h2 style="color: #38bdf8; margin-top: 0; font-size: 18px;">¡Hola, %s!</h2>
                            <p style="font-size: 14px; color: #94a3b8; line-height: 1.6;">Tu registro se ha completado satisfactoriamente. Ya puedes realizar pagos de servicios y recargas telefónicas en tiempo real.</p>
                            <div style="background-color: #0f172a; padding: 16px; border-radius: 10px; border: 1px solid #1e293b; margin: 18px 0;">
                                <p style="margin: 0; color: #94a3b8; font-size: 11px; letter-spacing: 0.8px;">NÚMERO DE CUENTA:</p>
                                <p style="margin: 4px 0 0 0; font-size: 18px; font-weight: bold; font-family: 'Courier New', monospace; color: #38bdf8;">%s</p>
                                <p style="margin: 12px 0 0 0; color: #94a3b8; font-size: 11px; letter-spacing: 0.8px;">CORREO REGISTRADO:</p>
                                <p style="margin: 2px 0 0 0; font-size: 14px; color: #ffffff;">%s</p>
                            </div>
                            <p style="font-size: 12px; color: #94a3b8;">Inicia sesión en el portal para consultar tu saldo y realizar movimientos.</p>
                        </div>
                    </div>
                </body>
                </html>
                """.formatted(escaparHtml(titular), escaparHtml(numeroCuenta), escaparHtml(correo));

        enviarCorreo(correo, titular, asunto, html, null, null);
    }

    @Override
    public void enviarCodigoVerificacionCorreo(String correoDestino, String codigo) {
        String asunto = "Verifica tu correo en GestoPago - Código: " + codigo;
        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Verificación de Correo Electrónico</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #0b1120; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e2e8f0;">
                    <table width="100%%" cellpadding="0" cellspacing="0" style="padding: 24px 12px;">
                        <tr>
                            <td align="center">
                                <table width="600" cellpadding="0" cellspacing="0" style="max-width: 600px; background-color: #111827; border: 1px solid #1e293b; border-radius: 14px; overflow: hidden;">
                                    <tr>
                                        <td style="background: linear-gradient(135deg, #1e3a8a 0%%, #0284c7 100%%); background-color: #1e3a8a; padding: 24px; text-align: center;">
                                            <h1 style="margin: 0; color: #ffffff; font-size: 22px; font-weight: 800; letter-spacing: 1px;">GESTOPAGO DIGITAL</h1>
                                            <p style="margin: 6px 0 0 0; color: #bae6fd; font-size: 13px;">Verificación de Correo Electrónico</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 28px;">
                                            <p style="font-size: 15px; margin-top: 0; color: #f8fafc;">¡Hola!</p>
                                            <p style="font-size: 14px; color: #94a3b8; line-height: 1.6;">
                                                Estás registrando el correo <strong style="color: #ffffff;">%s</strong> en <strong>GestoPago</strong>.
                                                Ingresa el siguiente código de 6 dígitos en la pantalla de registro para confirmar que este correo te pertenece:
                                            </p>
                                            <div style="background-color: #0b1120; border: 2px dashed #38bdf8; border-radius: 12px; padding: 20px; text-align: center; margin: 24px 0;">
                                                <span style="font-size: 36px; font-weight: 800; letter-spacing: 12px; color: #38bdf8; font-family: 'Courier New', monospace;">%s</span>
                                                <p style="margin: 10px 0 0 0; font-size: 12px; color: #94a3b8;">Válido durante los próximos 10 minutos</p>
                                            </div>
                                            <p style="font-size: 12px; color: #94a3b8; margin-bottom: 0; line-height: 1.5;">
                                                Si tú no solicitaste este registro, puedes ignorar este mensaje con tranquilidad.
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="background-color: #0b1120; border-top: 1px solid #1e293b; padding: 14px; text-align: center; font-size: 11px; color: #64748b;">
                                            GestoPago Servicios Digitales S.A. de C.V. &bull; Verificación de cuenta.
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(escaparHtml(correoDestino), escaparHtml(codigo));

        enviarCorreo(correoDestino, correoDestino, asunto, html);
    }

    @Override
    public void enviarCodigoLogin2FA(Cliente cliente, String codigo) {
        String correo = cliente.getCorreoElectronico();
        String titular = construirNombreTitular(cliente);
        String asunto = "Tu código 2FA para iniciar sesión en GestoPago: " + codigo;
        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Acceso 2FA GestoPago</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #0b1120; font-family: 'Segoe UI', Helvetica, Arial, sans-serif; color: #e2e8f0;">
                    <table width="100%%" cellpadding="0" cellspacing="0" style="padding: 24px 12px;">
                        <tr>
                            <td align="center">
                                <table width="600" cellpadding="0" cellspacing="0" style="max-width: 600px; background-color: #111827; border: 1px solid #1e293b; border-radius: 14px; overflow: hidden;">
                                    <tr>
                                        <td style="background: linear-gradient(135deg, #1e3a8a 0%%, #0284c7 100%%); background-color: #1e3a8a; padding: 24px; text-align: center;">
                                            <h1 style="margin: 0; color: #ffffff; font-size: 22px; font-weight: 800; letter-spacing: 1px;">GESTOPAGO DIGITAL</h1>
                                            <p style="margin: 6px 0 0 0; color: #bae6fd; font-size: 13px;">Inicio de Sesión Seguro (2FA)</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 28px;">
                                            <p style="font-size: 15px; margin-top: 0; color: #f8fafc;">Hola, <strong>%s</strong>:</p>
                                            <p style="font-size: 14px; color: #94a3b8; line-height: 1.6;">
                                                Recibimos una solicitud de acceso con autenticación de dos factores (2FA) para tu cuenta <strong style="color: #ffffff;">%s</strong>.
                                                Introduce el siguiente código de 6 dígitos para iniciar sesión:
                                            </p>
                                            <div style="background-color: #0b1120; border: 2px dashed #38bdf8; border-radius: 12px; padding: 20px; text-align: center; margin: 24px 0;">
                                                <span style="font-size: 36px; font-weight: 800; letter-spacing: 12px; color: #38bdf8; font-family: 'Courier New', monospace;">%s</span>
                                                <p style="margin: 10px 0 0 0; font-size: 12px; color: #94a3b8;">Vigencia única de 5 minutos</p>
                                            </div>
                                            <p style="font-size: 12px; color: #fca5a5; margin-bottom: 0; line-height: 1.5;">
                                                <strong>Seguridad:</strong> Nunca compartas este código con nadie. Si no fuiste tú quien intentó entrar, cambia tu contraseña de inmediato.
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="background-color: #0b1120; border-top: 1px solid #1e293b; padding: 14px; text-align: center; font-size: 11px; color: #64748b;">
                                            GestoPago Servicios Digitales S.A. de C.V. &bull; Autenticación 2FA.
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(escaparHtml(titular), escaparHtml(correo), escaparHtml(codigo));

        enviarCorreo(correo, titular, asunto, html);
    }

    private void enviarCorreo(String destinatario, String nombreDestinatario, String asunto, String htmlContent) {
        enviarCorreo(destinatario, nombreDestinatario, asunto, htmlContent, null, null);
    }

    private void enviarCorreo(String destinatario, String nombreDestinatario, String asunto, String htmlContent, byte[] pdfAdjunto, String nombreArchivoPdf) {
        CompletableFuture.runAsync(() -> {
            log.info("====================================================================");
            log.info("[NOTIFICACION BREVO] Preparando envío de correo");
            log.info("   Destinatario : {} ({})", destinatario, nombreDestinatario);
            log.info("   Asunto       : {}", asunto);
            log.info("   Remitente    : {} <{}>", senderName, senderEmail);

            if (brevoApiKey.isBlank()) {
                log.warn("[BREVO NO CONFIGURADO] BREVO_API_KEY está vacía; correo omitido en modo local.");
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
                    log.info("[BREVO OK - CORREO ENVIADO] Entregado a Brevo con status {}: {}", response.statusCode(), response.body());
                } else {
                    log.error("[BREVO RECHAZADO] Brevo respondió con HTTP {}: {}", response.statusCode(), response.body());
                }
            } catch (Exception e) {
                log.error("[BREVO EXCEPCION] Fallo de conexión hacia Brevo para {}: {}", destinatario, e.getMessage());
            }
            log.info("====================================================================");
        }, executorService);
    }

    private String construirNombreTitular(Cliente cliente) {
        if (cliente == null) return "Cliente GestoPago";
        String n = cliente.getNombre() != null ? cliente.getNombre().trim() : "";
        String ap = cliente.getApellidoPaterno() != null ? cliente.getApellidoPaterno().trim() : "";
        String completo = (n + " " + ap).trim();
        return completo.isEmpty() ? "Cliente GestoPago" : completo;
    }

    private String enmascararCuenta(String cuenta) {
        if (cuenta == null || cuenta.length() < 8) return "**** ****";
        return cuenta.substring(0, 4) + " **** **** " + cuenta.substring(cuenta.length() - 4);
    }

    private String escaparHtml(String texto) {
        if (texto == null) return "";
        return texto
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
