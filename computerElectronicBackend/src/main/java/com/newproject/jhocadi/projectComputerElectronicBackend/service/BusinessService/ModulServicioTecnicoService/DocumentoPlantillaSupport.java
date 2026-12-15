package com.newproject.jhocadi.projectComputerElectronicBackend.service.BusinessService.ModulServicioTecnicoService;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.newproject.jhocadi.projectComputerElectronicBackend.config.EmpresaDocumentoProperties;
import com.newproject.jhocadi.projectComputerElectronicBackend.config.SoftwareDocumentoProperties;
import com.newproject.jhocadi.projectComputerElectronicBackend.dtos.BusinessDtos.ModulServicioTecnicoDtos.ContactoTallerPublicoDTO;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.BusinessModel.ModulComercialModel.Cliente;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Piezas comunes de las plantillas PDF (identidad corporativa, formatos y utilidades).
 * Lo comparten los documentos de OT y los de cotización comercial.
 *
 * <p>C.3.1: {@link #logoHtml()} cachea el fragmento HTML (data URI) durante la vida de la JVM.
 * Sin TTL: cambios del logo en disco requieren reinicio.
 * <p>Si {@code app.company.logo-file} está definida, se usa el archivo externo. Si falta,
 * está vacío o no es una imagen compatible (PNG/JPEG/SVG), falla en claro. Sin esa
 * propiedad se conserva el logo del classpath ({@code app.company.logo-classpath}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DocumentoPlantillaSupport {

    private static final DateTimeFormatter FECHA_HORA =
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Locale LOCALE_CO = Locale.forLanguageTag("es-CO");
    private static final String CACHE_FILE_PREFIX = "file:";
    private static final String CACHE_CLASSPATH_PREFIX = "classpath:";

    private final EmpresaDocumentoProperties empresa;
    private final SoftwareDocumentoProperties software;

    /** clave de origen (file:/classpath:) → HTML + bytes. */
    private final ConcurrentHashMap<String, CachedLogo> logoCache = new ConcurrentHashMap<>();
    private final AtomicLong logoPhysicalLoads = new AtomicLong();

    @Value("${app.frontend.base-url:http://localhost:4200}")
    private String frontendBaseUrl;

    public Map<String, String> baseEmpresaVars() {
        long t0 = System.nanoTime();
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("EMPRESA_NOMBRE", esc(nvl(empresa.getName(), "")));
        vars.put("EMPRESA_SUBTITULO", esc(nvl(empresa.getSubtitle(), "")));
        vars.put("EMPRESA_ETIQUETA_LABORATORIO", esc(nvl(
            empresa.getLabLabel(),
            "Servicio Técnico Especializado · Laboratorio de Ingeniería")));
        vars.put("EMPRESA_TELEFONO", esc(textoContacto("Tel.", empresa.getPhone())));
        vars.put("EMPRESA_TELEFONO_VALOR", esc(nvl(empresa.getPhone(), "")));
        vars.put("EMPRESA_WHATSAPP", esc(nvl(empresa.getWhatsapp(), "")));
        vars.put("EMPRESA_CORREO", esc(nvl(empresa.getEmail(), "")));
        vars.put("EMPRESA_DIRECCION", esc(nvl(empresa.getAddress(), "")));
        vars.put("EMPRESA_SITIO_WEB", esc(nvl(empresa.getWebsite(), "")));
        vars.put("EMPRESA_IDENTIFICACION", esc(nvl(empresa.getTaxId(), "")));
        vars.put("EMPRESA_CONTACTO", esc(contactoFooter()));
        vars.put("DOCUMENTO_META_IZQ", esc(nvl(
            empresa.getDocumentMetaLeft(),
            "Sistema de Gestión de Custodia Técnica")));
        vars.put("DOCUMENTO_META_DER", esc(nvl(
            empresa.getDocumentMetaRight(),
            "Documento de Control y Seguimiento")));
        vars.put("COMPROBANTE_RECEPCION_KICKER", esc(nvl(
            empresa.getReceptionReceiptKicker(),
            "Servicio Técnico • Protocolo de Ingreso")));
        // HTML con <strong> en títulos de ítem (no escapar las etiquetas).
        vars.put("CLAUSULAS_COMPROBANTE_RECEPCION", clausulasConTitulosEnNegrita(
            empresa.getReceptionReceiptClauses()));
        vars.put("ACTA_ENTREGA_KICKER", esc(nvl(
            empresa.getDeliveryActKicker(),
            "Servicio Técnico • Protocolo de Entrega")));
        vars.put("CLAUSULAS_ACTA_ENTREGA", clausulasConTitulosEnNegrita(
            empresa.getDeliveryActClauses()));
        vars.put("FOOTER_TEXTO", esc(nvl(
            empresa.getFooterText(),
            "Documento generado digitalmente por Computer & Electronic Center S.A.S.")));
        // Autoría: nombre y rol por separado (marca de software en pie, no branding de producto).
        vars.put("SOFTWARE_DESARROLLADO_POR", esc(nvl(software.getDevelopedBy(), "")));
        vars.put("SOFTWARE_ROL", esc(nvl(software.getDeveloperRole(), "")));
        vars.put("SOFTWARE_AUTORIA", esc(nvl(software.lineaAutoria(), "")));
        PdfGenTiming timing = PdfGenTiming.current();
        if (timing != null) {
            timing.addCompanyVarsMs(PdfGenTiming.elapsedMs(t0));
        }
        vars.put("LOGO_HTML", logoHtml());
        return vars;
    }

    /**
     * Contacto público del taller (misma fuente que los PDFs). Campos en blanco → null.
     */
    public ContactoTallerPublicoDTO contactoPublico() {
        return ContactoTallerPublicoDTO.builder()
            .empresa(blankToNull(empresa.getName()))
            .telefono(blankToNull(empresa.getPhone()))
            .whatsapp(blankToNull(empresa.getWhatsapp()))
            .direccion(blankToNull(empresa.getAddress()))
            .sitioWeb(blankToNull(empresa.getWebsite()))
            .build();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** URL absoluta del frontend público (base configurada + ruta). */
    public String urlFrontend(String ruta) {
        String base = frontendBaseUrl;
        if (base == null || base.isBlank()) {
            base = "http://localhost:4200";
        }
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + (ruta.startsWith("/") ? ruta : "/" + ruta);
    }

    private String logoHtml() {
        String logoFile = empresa.getLogoFile();
        if (StringUtils.hasText(logoFile)) {
            return logoHtmlFromExternalFile(logoFile.trim());
        }
        return logoHtmlFromClasspath();
    }

    private String logoHtmlFromExternalFile(String configuredPath) {
        Path path = resolveExternalLogoPath(configuredPath);
        String cacheKey = CACHE_FILE_PREFIX + path.toAbsolutePath().normalize();
        long t0 = System.nanoTime();
        CachedLogo hit = logoCache.get(cacheKey);
        if (hit != null) {
            log.debug("PDF-RES logo cache hit source=file path={}", path);
            recordLogoTiming(t0, hit.bytes);
            return hit.html;
        }
        synchronized (logoCache) {
            hit = logoCache.get(cacheKey);
            if (hit != null) {
                log.debug("PDF-RES logo cache hit source=file path={}", path);
                recordLogoTiming(t0, hit.bytes);
                return hit.html;
            }
            CachedLogo loaded = loadLogoFromFile(path);
            logoCache.put(cacheKey, loaded);
            recordLogoTiming(t0, loaded.bytes);
            return loaded.html;
        }
    }

    private String logoHtmlFromClasspath() {
        String path = empresa.getLogoClasspath();
        if (path == null || path.isBlank()) {
            return "";
        }
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        String cacheKey = CACHE_CLASSPATH_PREFIX + normalized;
        long t0 = System.nanoTime();
        CachedLogo hit = logoCache.get(cacheKey);
        if (hit != null) {
            log.debug("PDF-RES logo cache hit source=classpath path={}", normalized);
            recordLogoTiming(t0, hit.bytes);
            return hit.html;
        }
        // computeIfAbsent no admite null: sincronizar carga y no cachear fallos de classpath.
        synchronized (logoCache) {
            hit = logoCache.get(cacheKey);
            if (hit != null) {
                log.debug("PDF-RES logo cache hit source=classpath path={}", normalized);
                recordLogoTiming(t0, hit.bytes);
                return hit.html;
            }
            CachedLogo loaded = loadLogoFromClasspath(normalized);
            if (loaded == null) {
                return "";
            }
            logoCache.put(cacheKey, loaded);
            recordLogoTiming(t0, loaded.bytes);
            return loaded.html;
        }
    }

    private static void recordLogoTiming(long startNanos, long bytes) {
        PdfGenTiming timing = PdfGenTiming.current();
        if (timing != null) {
            timing.addLogo(PdfGenTiming.elapsedMs(startNanos), bytes);
        }
    }

    private static Path resolveExternalLogoPath(String configuredPath) {
        try {
            return Path.of(configuredPath).toAbsolutePath().normalize();
        } catch (InvalidPathException ex) {
            throw new IllegalStateException(
                "No se puede usar el logo PDF externo: la ruta configurada en "
                    + "app.company.logo-file no es válida: " + configuredPath,
                ex);
        }
    }

    /**
     * Carga el logo externo. Si falla, lanza error claro (sin caer al classpath).
     */
    private CachedLogo loadLogoFromFile(Path path) {
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException(
                "No se puede usar el logo PDF externo: no existe un archivo en "
                    + "app.company.logo-file=" + path);
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (IOException ex) {
            throw new IllegalStateException(
                "No se puede usar el logo PDF externo: no se pudo leer "
                    + "app.company.logo-file=" + path,
                ex);
        }
        if (bytes.length == 0) {
            throw new IllegalStateException(
                "No se puede usar el logo PDF externo: el archivo está vacío "
                    + "(app.company.logo-file=" + path + ")");
        }
        String fileName = path.getFileName() != null ? path.getFileName().toString() : path.toString();
        String mime = validateCompatibleImage(fileName, bytes, path.toString());
        return toCachedLogo(mime, bytes, "file", path.toString());
    }

    /**
     * Carga física + Base64 del classpath. Devuelve {@code null} si no hay recurso usable
     * (no se cachea el fallo para permitir reintento tras despliegue parcial).
     */
    private CachedLogo loadLogoFromClasspath(String normalized) {
        ClassPathResource resource = new ClassPathResource(
            Objects.requireNonNull(normalized, "normalized logo classpath"));
        if (!resource.exists()) {
            log.debug("PDF-RES logo cache miss path={} (missing)", normalized);
            return null;
        }
        log.debug("PDF-RES logo cache miss / init path={}", normalized);
        try (InputStream in = resource.getInputStream()) {
            byte[] bytes = in.readAllBytes();
            if (bytes.length == 0) {
                return null;
            }
            String mime = mimeFromPath(normalized);
            return toCachedLogo(mime, bytes, "classpath", normalized);
        } catch (IOException e) {
            log.warn("No se pudo cargar logo classpath {}: {}", normalized, e.getMessage());
            return null;
        }
    }

    private CachedLogo toCachedLogo(String mime, byte[] bytes, String source, String path) {
        String b64 = Base64.getEncoder().encodeToString(bytes);
        String html = "<img class=\"doc-logo\" src=\"data:" + mime + ";base64," + b64 + "\" alt=\"Logo\"/>";
        logoPhysicalLoads.incrementAndGet();
        log.debug("PDF-RES logo cached source={} path={} bytes={}", source, path, bytes.length);
        return new CachedLogo(html, bytes.length);
    }

    /**
     * Comprueba extensión y firma mínimas compatibles con el render actual (PNG/JPEG/SVG).
     */
    static String validateCompatibleImage(String fileName, byte[] bytes, String displayPath) {
        String mime = mimeFromPath(fileName);
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".svg"))) {
            throw new IllegalStateException(
                "No se puede usar el logo PDF externo: el archivo no es una imagen compatible "
                    + "(PNG, JPEG o SVG). app.company.logo-file=" + displayPath);
        }
        if (lower.endsWith(".png")) {
            if (bytes.length < 8
                    || bytes[0] != (byte) 0x89
                    || bytes[1] != 0x50
                    || bytes[2] != 0x4E
                    || bytes[3] != 0x47) {
                throw new IllegalStateException(
                    "No se puede usar el logo PDF externo: el archivo no es un PNG válido "
                        + "(app.company.logo-file=" + displayPath + ")");
            }
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            if (bytes.length < 3
                    || (bytes[0] & 0xFF) != 0xFF
                    || (bytes[1] & 0xFF) != 0xD8
                    || (bytes[2] & 0xFF) != 0xFF) {
                throw new IllegalStateException(
                    "No se puede usar el logo PDF externo: el archivo no es un JPEG válido "
                        + "(app.company.logo-file=" + displayPath + ")");
            }
        } else if (lower.endsWith(".svg")) {
            String head = new String(bytes, 0, Math.min(bytes.length, 512), StandardCharsets.UTF_8)
                .trim()
                .toLowerCase(Locale.ROOT);
            if (!(head.startsWith("<") && head.contains("svg"))) {
                throw new IllegalStateException(
                    "No se puede usar el logo PDF externo: el archivo no es un SVG válido "
                        + "(app.company.logo-file=" + displayPath + ")");
            }
        }
        return mime;
    }

    /** Lecturas físicas del logo (tests / diagnóstico). */
    long logoPhysicalLoadCount() {
        return logoPhysicalLoads.get();
    }

    int logoCacheSize() {
        return logoCache.size();
    }

    void clearLogoCacheForTests() {
        logoCache.clear();
        logoPhysicalLoads.set(0);
    }

    private record CachedLogo(String html, long bytes) {
    }

    private String contactoFooter() {
        StringBuilder sb = new StringBuilder();
        appendContacto(sb, empresa.getPhone());
        appendContacto(sb, empresa.getWhatsapp() != null && !empresa.getWhatsapp().isBlank()
            ? "WhatsApp " + empresa.getWhatsapp() : null);
        appendContacto(sb, empresa.getEmail());
        appendContacto(sb, empresa.getWebsite());
        return sb.toString();
    }

    private static void appendContacto(StringBuilder sb, String valor) {
        if (valor == null || valor.isBlank()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(" · ");
        }
        sb.append(valor.trim());
    }

    private static String textoContacto(String prefijo, String valor) {
        if (valor == null || valor.isBlank()) {
            return "";
        }
        return prefijo + " " + valor.trim();
    }

    public static String documentoCliente(Cliente cliente) {
        if (cliente == null) {
            return "—";
        }
        String tipo = cliente.getTipoDocumento() != null ? cliente.getTipoDocumento().name() + " " : "";
        String num = nvl(cliente.getNumeroDocumento(), "");
        String full = (tipo + num).trim();
        return full.isEmpty() ? "—" : full;
    }

    public static String formatFecha(LocalDateTime fecha) {
        return fecha == null ? "—" : FECHA_HORA.format(fecha);
    }

    /**
     * Fecha estilo Stitch: {@code 24/09/2026 • 17:15 HRS} (viñeta U+2022, no punto medio).
     */
    public static String formatFechaStitch(LocalDateTime fecha) {
        if (fecha == null) {
            return "—";
        }
        return fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            + " \u2022 "
            + fecha.format(DateTimeFormatter.ofPattern("HH:mm"))
            + " HRS";
    }

    /**
     * Escapa el texto y pone en {@code <strong>} el título de cada ítem numerado
     * ({@code 1. Título: ...}).
     */
    public static String clausulasConTitulosEnNegrita(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String escaped = esc(raw.trim());
        return escaped.replaceAll("(\\d+\\.\\s*)([^:]{2,90}:)", "$1<strong>$2</strong>");
    }

    public static String formatMoney(BigDecimal valor) {
        BigDecimal v = valor == null ? BigDecimal.ZERO : valor;
        // Presentación COP sin decimales. El BigDecimal de negocio no se altera aquí.
        BigDecimal enteros = v.setScale(0, RoundingMode.HALF_UP);
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(LOCALE_CO);
        symbols.setGroupingSeparator('.');
        DecimalFormat df = new DecimalFormat("#,##0", symbols);
        return "$" + df.format(enteros);
    }

    public static String formatCantidad(BigDecimal cantidad) {
        if (cantidad == null) {
            return "0";
        }
        BigDecimal stripped = cantidad.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            return stripped.toPlainString();
        }
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(LOCALE_CO);
        symbols.setDecimalSeparator(',');
        DecimalFormat df = new DecimalFormat("0.##", symbols);
        return df.format(cantidad);
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    public static String sanitizarNombreArchivo(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "documento.pdf";
        }
        return nombre.replaceAll("[\\\\/:*?\"<>|]", "-");
    }

    public static String esc(String value) {
        if (value == null) {
            return "";
        }
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

    public static String nvl(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    private static String mimeFromPath(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".svg")) {
            return "image/svg+xml";
        }
        return "image/png";
    }
}
