/**
 * Contrato ADR-001 v1.0 de configuración por instalación.
 * branding.displayName es el único nombre comercial visible.
 * No incluye secretos.
 */
export interface InstallationConfig {
  schemaVersion: '1.0';
  installation: {
    environment: string;
  };
  branding: {
    displayName: string;
    shortName: string;
    logoUrl: string;
    faviconUrl: string;
    colors: {
      primary: string;
      secondary: string;
      accent: string;
    };
    typography: {
      fontFamily: string;
    };
  };
  contact: {
    phone: string;
    whatsapp: string;
    email: string;
    address: string;
    website: string;
  };
  urls: {
    apiOrigin: string;
    apiBaseUrl: string;
    publicWebBaseUrl: string;
  };
  features: {
    showPublicCatalog: boolean;
  };
}

export const INSTALLATION_CONFIG_URL = '/config/config.json';
export const INSTALLATION_SCHEMA_VERSION = '1.0';

export interface InstallationConfigProblem {
  field: string;
  message: string;
}

export type InstallationLoadStatus = 'ready' | 'development-fallback' | 'production-blocked';

export interface InstallationLoadResult {
  status: InstallationLoadStatus;
  config: InstallationConfig | null;
  problems: InstallationConfigProblem[];
}
