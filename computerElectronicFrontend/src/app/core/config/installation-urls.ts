import { environment } from '../../../environments/environment';
import { InstallationConfig } from './installation-config.model';

/**
 * Los servicios copian apiBaseUrl, apiOrigin y publicWebBaseUrl al construirse,
 * o las leen en el momento de la llamada. Este objeto es el que ya importan.
 * Hay que escribirlo después de validar config.json y antes de crear esos servicios.
 */
interface MutableInstallationUrls {
  apiOrigin: string;
  apiBaseUrl: string;
  publicWebBaseUrl: string;
}

export function readInstallationUrls(): InstallationConfig['urls'] {
  return {
    apiOrigin: environment.apiOrigin,
    apiBaseUrl: environment.apiBaseUrl,
    publicWebBaseUrl: environment.publicWebBaseUrl
  };
}

export function applyInstallationUrls(urls: InstallationConfig['urls']): void {
  const target = environment as MutableInstallationUrls;
  target.apiOrigin = stripTrailingSlashes(urls.apiOrigin);
  target.apiBaseUrl = stripTrailingSlashes(urls.apiBaseUrl);
  target.publicWebBaseUrl = stripTrailingSlashes(urls.publicWebBaseUrl);
}

function stripTrailingSlashes(url: string): string {
  return url.replace(/\/+$/, '');
}
