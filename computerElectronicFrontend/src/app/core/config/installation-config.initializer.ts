import { InstallationBrandingService } from './installation-branding.service';
import { InstallationConfigService } from './installation-config.service';
import { applyInstallationUrls } from './installation-urls';
import { ThemeService } from '../services/theme.service';
import { formatInstallationProblems } from './installation-config.validation';

/**
 * Orden de arranque: una carga de config.json, URLs, branding y después el tema.
 * En producción un fallo bloquea el arranque. En el fallback de desarrollo se conservan
 * las URLs y la identidad compiladas.
 */
export async function initializeInstallationThenTheme(
  installation: InstallationConfigService,
  theme: ThemeService,
  branding: InstallationBrandingService
): Promise<void> {
  const result = await installation.load();
  if (result.status === 'production-blocked') {
    throw new Error(
      'Configuración de instalación inválida.\n' + formatInstallationProblems(result.problems)
    );
  }
  if (result.status === 'ready' && result.config) {
    applyInstallationUrls(result.config.urls);
    branding.apply();
  }
  theme.init();
}
