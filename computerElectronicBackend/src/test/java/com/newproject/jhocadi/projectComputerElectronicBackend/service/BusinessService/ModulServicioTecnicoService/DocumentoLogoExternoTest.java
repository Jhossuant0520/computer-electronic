package com.newproject.jhocadi.projectComputerElectronicBackend.service.BusinessService.ModulServicioTecnicoService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;

import com.newproject.jhocadi.projectComputerElectronicBackend.config.EmpresaDocumentoProperties;
import com.newproject.jhocadi.projectComputerElectronicBackend.config.SoftwareDocumentoProperties;

/**
 * Logo PDF externo ({@code app.company.logo-file}) con fallback al classpath.
 */
class DocumentoLogoExternoTest {

    private static final String CLASSPATH_LOGO = "static/branding/LogoEmpresa1-pdf.png";

    @TempDir
    Path tempDir;

    private EmpresaDocumentoProperties empresa;
    private DocumentoPlantillaSupport plantilla;

    @BeforeEach
    void setUp() {
        empresa = new EmpresaDocumentoProperties();
        empresa.setLogoClasspath(CLASSPATH_LOGO);
        plantilla = new DocumentoPlantillaSupport(empresa, new SoftwareDocumentoProperties());
        plantilla.clearLogoCacheForTests();
    }

    @Test
    @DisplayName("logo externo válido reemplaza el del JAR")
    void logoExternoValido() throws Exception {
        Path logo = tempDir.resolve("logo-instalacion.png");
        Files.write(logo, classpathPngBytes());
        empresa.setLogoFile(logo.toAbsolutePath().toString());

        String html = plantilla.baseEmpresaVars().get("LOGO_HTML");

        assertThat(html)
            .startsWith("<img class=\"doc-logo\" src=\"data:image/png;base64,")
            .contains("alt=\"Logo\"");
        assertThat(plantilla.logoPhysicalLoadCount()).isEqualTo(1);
        assertThat(plantilla.baseEmpresaVars().get("LOGO_HTML")).isEqualTo(html);
        assertThat(plantilla.logoPhysicalLoadCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("ruta externa inexistente falla en claro sin usar el logo del JAR")
    void rutaExternaInexistente() {
        Path missing = tempDir.resolve("no-existe.png");
        empresa.setLogoFile(missing.toAbsolutePath().toString());

        assertThatThrownBy(() -> plantilla.baseEmpresaVars())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("app.company.logo-file")
            .hasMessageContaining("no existe");
        assertThat(plantilla.logoPhysicalLoadCount()).isZero();
        assertThat(plantilla.logoCacheSize()).isZero();
    }

    @Test
    @DisplayName("archivo vacío o imagen inválida fallan en claro")
    void archivoIlegibleOInvalido() throws Exception {
        Path empty = tempDir.resolve("vacio.png");
        Files.write(empty, new byte[0]);
        empresa.setLogoFile(empty.toAbsolutePath().toString());
        assertThatThrownBy(() -> plantilla.baseEmpresaVars())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("está vacío");

        plantilla.clearLogoCacheForTests();
        Path fakePng = tempDir.resolve("falso.png");
        Files.writeString(fakePng, "esto-no-es-png", StandardCharsets.UTF_8);
        empresa.setLogoFile(fakePng.toAbsolutePath().toString());
        assertThatThrownBy(() -> plantilla.baseEmpresaVars())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("PNG válido");

        plantilla.clearLogoCacheForTests();
        Path txt = tempDir.resolve("logo.txt");
        Files.write(txt, classpathPngBytes());
        empresa.setLogoFile(txt.toAbsolutePath().toString());
        assertThatThrownBy(() -> plantilla.baseEmpresaVars())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("imagen compatible");
    }

    @Test
    @DisplayName("sin logo-file se conserva el logo del classpath")
    void sinPropiedadExternaUsaClasspath() {
        empresa.setLogoFile(null);

        Map<String, String> vars = plantilla.baseEmpresaVars();

        assertThat(vars.get("LOGO_HTML"))
            .startsWith("<img class=\"doc-logo\" src=\"data:image/png;base64,");
        assertThat(plantilla.logoPhysicalLoadCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("rutas absolutas estilo Windows y Linux se aceptan")
    void rutasWindowsYLinux() throws Exception {
        Path logo = tempDir.resolve("logo-os.png");
        Files.write(logo, classpathPngBytes());

        String absolute = logo.toAbsolutePath().normalize().toString();
        empresa.setLogoFile(absolute.replace('\\', '/'));
        assertThat(plantilla.baseEmpresaVars().get("LOGO_HTML"))
            .startsWith("<img class=\"doc-logo\" src=\"data:image/png;base64,");

        plantilla.clearLogoCacheForTests();
        empresa.setLogoFile(absolute);
        assertThat(plantilla.baseEmpresaVars().get("LOGO_HTML"))
            .startsWith("<img class=\"doc-logo\" src=\"data:image/png;base64,");

        // Formas absolutas típicas: deben ser parseables en cualquier SO.
        Path windowsStyle = Path.of("C:\\Installations\\Acme\\branding\\logo-pdf.png");
        Path linuxStyle = Path.of("/opt/ce/branding/logo-pdf.png");
        assertThat(windowsStyle).isNotNull();
        assertThat(linuxStyle).isNotNull();
        assertThat(windowsStyle.toString()).contains("logo-pdf.png");
        assertThat(linuxStyle.toString().replace('\\', '/')).endsWith("/opt/ce/branding/logo-pdf.png");
    }

    private static byte[] classpathPngBytes() throws Exception {
        ClassPathResource resource = new ClassPathResource(CLASSPATH_LOGO);
        try (InputStream in = resource.getInputStream()) {
            return in.readAllBytes();
        }
    }
}
