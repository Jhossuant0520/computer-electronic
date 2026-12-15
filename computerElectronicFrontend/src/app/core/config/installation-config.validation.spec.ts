import { validateInstallationConfig } from './installation-config.validation';

function validConfig(): Record<string, unknown> {
  return {
    schemaVersion: '1.0',
    installation: { environment: 'test' },
    branding: {
      displayName: 'Computer & Electronic',
      shortName: 'C&E',
      logoUrl: '/LogoEmpresa1.png',
      faviconUrl: '/logoCompuu.ico',
      colors: {
        primary: '#4fd1ff',
        secondary: '#38bdf8',
        accent: '#00e5ff'
      },
      typography: { fontFamily: 'Inter, Geist, sans-serif' }
    },
    contact: {
      phone: '+57 302 5499616',
      whatsapp: '+57 317 290 1206',
      email: 'soporte@computerelectronic.com',
      address: 'B.Gaitan Calle 50 #53-04',
      website: 'https://test.computerelectroniccentersas.com/'
    },
    urls: {
      apiOrigin: 'https://api-test.computerelectroniccentersas.com',
      apiBaseUrl: 'https://api-test.computerelectroniccentersas.com/api',
      publicWebBaseUrl: 'https://test.computerelectroniccentersas.com'
    },
    features: { showPublicCatalog: true }
  };
}

function fields(value: unknown): string[] {
  return validateInstallationConfig(value).problems.map(problem => problem.field);
}

describe('validateInstallationConfig', () => {
  it('acepta una configuración 1.0 completa', () => {
    const result = validateInstallationConfig(validConfig());
    expect(result.problems).toEqual([]);
    expect(result.config?.schemaVersion).toBe('1.0');
    expect(result.config?.branding.displayName).toBe('Computer & Electronic');
    expect(result.config?.features.showPublicCatalog).toBeTrue();
  });

  it('rechaza schemaVersion ausente', () => {
    const value = validConfig();
    delete value['schemaVersion'];
    expect(fields(value)).toContain('schemaVersion');
    expect(validateInstallationConfig(value).config).toBeNull();
  });

  it('rechaza una versión distinta de 1.0', () => {
    const value = validConfig();
    value['schemaVersion'] = '2.0';
    const result = validateInstallationConfig(value);
    expect(result.config).toBeNull();
    expect(result.problems.some(problem =>
      problem.field === 'schemaVersion' && problem.message.includes('1.0')
    )).toBeTrue();
  });

  it('rechaza un campo obligatorio ausente', () => {
    const value = validConfig();
    delete (value['branding'] as Record<string, unknown>)['displayName'];
    const result = validateInstallationConfig(value);
    expect(result.config).toBeNull();
    expect(fields(value)).toContain('branding.displayName');
  });

  it('rechaza tipos incorrectos', () => {
    const value = validConfig();
    (value['features'] as Record<string, unknown>)['showPublicCatalog'] = 'true';
    (value['branding'] as Record<string, unknown>)['colors'] = {
      primary: 'cyan',
      secondary: '#38bdf8',
      accent: '#00e5ff'
    };
    (value['urls'] as Record<string, unknown>)['apiOrigin'] = 'api-test.computerelectroniccentersas.com';
    const found = fields(value);
    expect(found).toContain('features.showPublicCatalog');
    expect(found).toContain('branding.colors.primary');
    expect(found).toContain('urls.apiOrigin');
    expect(validateInstallationConfig(value).config).toBeNull();
  });

  it('rechaza claves sensibles en cualquier nivel', () => {
    const value = validConfig();
    value['password'] = 'no-debe-estar';
    (value['urls'] as Record<string, unknown>)['jwt'] = 'abc';
    const found = fields(value);
    expect(found).toContain('password');
    expect(found).toContain('urls.jwt');
    expect(validateInstallationConfig(value).config).toBeNull();
  });

  it('rechaza installation.displayName', () => {
    const value = validConfig();
    (value['installation'] as Record<string, unknown>)['displayName'] = 'Otra marca';
    expect(fields(value)).toContain('installation.displayName');
  });

  it('rechaza una fuente remota', () => {
    const value = validConfig();
    (value['branding'] as Record<string, unknown>)['typography'] = {
      fontFamily: 'https://fonts.example/font.woff2'
    };
    expect(fields(value)).toContain('branding.typography.fontFamily');
  });
});
