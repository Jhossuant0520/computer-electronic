import {
  INSTALLATION_SCHEMA_VERSION,
  InstallationConfig,
  InstallationConfigProblem
} from './installation-config.model';

const SENSITIVE_KEY = /(password|passwd|secret|token|jwt|credential|apikey|api_key|privatekey|authorization)/i;
const HEX_COLOR = /^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/;
const HTTP_URL = /^https?:\/\/[^\s]+$/i;

const ROOT_KEYS = [
  'schemaVersion',
  'installation',
  'branding',
  'contact',
  'urls',
  'features'
] as const;

export function validateInstallationConfig(value: unknown): {
  config: InstallationConfig | null;
  problems: InstallationConfigProblem[];
} {
  const problems: InstallationConfigProblem[] = [];
  if (!isRecord(value)) {
    return {
      config: null,
      problems: [{ field: '(raíz)', message: 'La configuración debe ser un objeto JSON.' }]
    };
  }

  rejectSensitiveKeys(value, '(raíz)', problems);
  rejectUnknownKeys(value, ROOT_KEYS, '(raíz)', problems);

  if (!Object.prototype.hasOwnProperty.call(value, 'schemaVersion')) {
    problems.push({ field: 'schemaVersion', message: 'Falta schemaVersion.' });
  } else if (typeof value['schemaVersion'] !== 'string') {
    problems.push({ field: 'schemaVersion', message: 'schemaVersion debe ser un texto.' });
  } else if (value['schemaVersion'] !== INSTALLATION_SCHEMA_VERSION) {
    problems.push({
      field: 'schemaVersion',
      message: `schemaVersion debe ser exactamente "${INSTALLATION_SCHEMA_VERSION}".`
    });
  }

  const installation = requireRecord(value, 'installation', problems);
  if (installation) {
    rejectUnknownKeys(installation, ['environment'], 'installation', problems);
    requireNonBlankString(installation, 'environment', 'installation.environment', problems);
  }

  const branding = requireRecord(value, 'branding', problems);
  if (branding) {
    rejectUnknownKeys(
      branding,
      ['displayName', 'shortName', 'logoUrl', 'faviconUrl', 'colors', 'typography'],
      'branding',
      problems
    );
    requireNonBlankString(branding, 'displayName', 'branding.displayName', problems);
    requireNonBlankString(branding, 'shortName', 'branding.shortName', problems);
    requireAssetRef(branding, 'logoUrl', 'branding.logoUrl', problems);
    requireAssetRef(branding, 'faviconUrl', 'branding.faviconUrl', problems);

    const colors = requireRecord(branding, 'colors', problems, 'branding.colors');
    if (colors) {
      rejectUnknownKeys(colors, ['primary', 'secondary', 'accent'], 'branding.colors', problems);
      requireColor(colors, 'primary', 'branding.colors.primary', problems);
      requireColor(colors, 'secondary', 'branding.colors.secondary', problems);
      requireColor(colors, 'accent', 'branding.colors.accent', problems);
    }

    const typography = requireRecord(branding, 'typography', problems, 'branding.typography');
    if (typography) {
      rejectUnknownKeys(typography, ['fontFamily'], 'branding.typography', problems);
      requireFontFamily(typography, 'branding.typography.fontFamily', problems);
    }
  }

  const contact = requireRecord(value, 'contact', problems);
  if (contact) {
    rejectUnknownKeys(
      contact,
      ['phone', 'whatsapp', 'email', 'address', 'website'],
      'contact',
      problems
    );
    requireString(contact, 'phone', 'contact.phone', problems);
    requireString(contact, 'whatsapp', 'contact.whatsapp', problems);
    requireString(contact, 'email', 'contact.email', problems);
    requireString(contact, 'address', 'contact.address', problems);
    requireWebsite(contact, 'contact.website', problems);
  }

  const urls = requireRecord(value, 'urls', problems);
  if (urls) {
    rejectUnknownKeys(
      urls,
      ['apiOrigin', 'apiBaseUrl', 'publicWebBaseUrl'],
      'urls',
      problems
    );
    requireHttpUrl(urls, 'apiOrigin', 'urls.apiOrigin', problems);
    requireHttpUrl(urls, 'apiBaseUrl', 'urls.apiBaseUrl', problems);
    requireHttpUrl(urls, 'publicWebBaseUrl', 'urls.publicWebBaseUrl', problems);
  }

  const features = requireRecord(value, 'features', problems);
  if (features) {
    rejectUnknownKeys(features, ['showPublicCatalog'], 'features', problems);
    requireBoolean(features, 'showPublicCatalog', 'features.showPublicCatalog', problems);
  }

  if (problems.length > 0) {
    return { config: null, problems };
  }

  return { config: value as unknown as InstallationConfig, problems: [] };
}

export function formatInstallationProblems(problems: InstallationConfigProblem[]): string {
  return problems.map(problem => `${problem.field}: ${problem.message}`).join('\n');
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function rejectSensitiveKeys(
  record: Record<string, unknown>,
  path: string,
  problems: InstallationConfigProblem[]
): void {
  for (const [key, child] of Object.entries(record)) {
    if (SENSITIVE_KEY.test(key)) {
      problems.push({
        field: path === '(raíz)' ? key : `${path}.${key}`,
        message: 'La configuración pública no puede incluir secretos, tokens ni credenciales.'
      });
    }
    if (isRecord(child)) {
      rejectSensitiveKeys(child, path === '(raíz)' ? key : `${path}.${key}`, problems);
    }
  }
}

function rejectUnknownKeys(
  record: Record<string, unknown>,
  allowed: readonly string[],
  path: string,
  problems: InstallationConfigProblem[]
): void {
  for (const key of Object.keys(record)) {
    if (!allowed.includes(key) && !SENSITIVE_KEY.test(key)) {
      problems.push({
        field: path === '(raíz)' ? key : `${path}.${key}`,
        message: 'Campo no permitido en el contrato 1.0.'
      });
    }
  }
}

function requireRecord(
  parent: Record<string, unknown>,
  key: string,
  problems: InstallationConfigProblem[],
  field = key
): Record<string, unknown> | null {
  if (!Object.prototype.hasOwnProperty.call(parent, key)) {
    problems.push({ field, message: 'Falta este objeto.' });
    return null;
  }
  const value = parent[key];
  if (!isRecord(value)) {
    problems.push({ field, message: 'Debe ser un objeto.' });
    return null;
  }
  return value;
}

function requireString(
  parent: Record<string, unknown>,
  key: string,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  if (!Object.prototype.hasOwnProperty.call(parent, key)) {
    problems.push({ field, message: 'Falta este campo.' });
    return;
  }
  if (typeof parent[key] !== 'string') {
    problems.push({ field, message: 'Debe ser un texto.' });
  }
}

function requireNonBlankString(
  parent: Record<string, unknown>,
  key: string,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  requireString(parent, key, field, problems);
  if (typeof parent[key] === 'string' && (parent[key] as string).trim() === '') {
    problems.push({ field, message: 'No puede estar vacío.' });
  }
}

function requireBoolean(
  parent: Record<string, unknown>,
  key: string,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  if (!Object.prototype.hasOwnProperty.call(parent, key)) {
    problems.push({ field, message: 'Falta este campo.' });
    return;
  }
  if (typeof parent[key] !== 'boolean') {
    problems.push({ field, message: 'Debe ser verdadero o falso.' });
  }
}

function requireColor(
  parent: Record<string, unknown>,
  key: string,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  requireNonBlankString(parent, key, field, problems);
  if (typeof parent[key] === 'string' && (parent[key] as string).trim() !== ''
      && !HEX_COLOR.test((parent[key] as string).trim())) {
    problems.push({ field, message: 'Debe ser un color hexadecimal (#RGB o #RRGGBB).' });
  }
}

function requireHttpUrl(
  parent: Record<string, unknown>,
  key: string,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  requireNonBlankString(parent, key, field, problems);
  if (typeof parent[key] === 'string' && (parent[key] as string).trim() !== ''
      && !HTTP_URL.test((parent[key] as string).trim())) {
    problems.push({ field, message: 'Debe ser una URL http o https.' });
  }
}

function requireAssetRef(
  parent: Record<string, unknown>,
  key: string,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  requireNonBlankString(parent, key, field, problems);
  if (typeof parent[key] !== 'string') {
    return;
  }
  const value = (parent[key] as string).trim();
  if (value === '') {
    return;
  }
  const relative = value.startsWith('/') && !value.startsWith('//');
  if (!relative && !HTTP_URL.test(value)) {
    problems.push({ field, message: 'Debe ser una ruta que empiece por / o una URL http(s).' });
  }
}

function requireWebsite(
  parent: Record<string, unknown>,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  requireString(parent, 'website', field, problems);
  if (typeof parent['website'] !== 'string') {
    return;
  }
  const value = parent['website'].trim();
  if (value !== '' && !HTTP_URL.test(value)) {
    problems.push({ field, message: 'Si hay sitio web, debe ser una URL http o https.' });
  }
}

function requireFontFamily(
  parent: Record<string, unknown>,
  field: string,
  problems: InstallationConfigProblem[]
): void {
  requireNonBlankString(parent, 'fontFamily', field, problems);
  if (typeof parent['fontFamily'] !== 'string') {
    return;
  }
  const value = parent['fontFamily'].trim().toLowerCase();
  if (value.includes('url(') || value.includes('http://') || value.includes('https://')) {
    problems.push({ field, message: 'La fuente debe ser un nombre CSS, no una URL remota.' });
  }
}
