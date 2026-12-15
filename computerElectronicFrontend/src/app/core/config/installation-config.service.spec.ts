import { TestBed } from '@angular/core/testing';

import { INSTALLATION_CONFIG_URL } from './installation-config.model';
import { InstallationConfigService } from './installation-config.service';

const VALID_JSON = {
  schemaVersion: '1.0',
  installation: { environment: 'test' },
  branding: {
    displayName: 'Computer & Electronic',
    shortName: 'C&E',
    logoUrl: '/LogoEmpresa1.png',
    faviconUrl: '/logoCompuu.ico',
    colors: { primary: '#4fd1ff', secondary: '#38bdf8', accent: '#00e5ff' },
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

describe('InstallationConfigService', () => {
  let service: InstallationConfigService;
  let fetchSpy: jasmine.Spy;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(InstallationConfigService);
    fetchSpy = spyOn(window, 'fetch');
    document.getElementById('ce-installation-config-error')?.remove();
  });

  afterEach(() => {
    document.getElementById('ce-installation-config-error')?.remove();
  });

  function respond(body: string, status = 200): void {
    fetchSpy.and.resolveTo(new Response(body, { status }));
  }

  it('carga y conserva una configuración 1.0 inmutable', async () => {
    respond(JSON.stringify(VALID_JSON));
    const result = await service.load(true);
    expect(fetchSpy).toHaveBeenCalledWith(INSTALLATION_CONFIG_URL, { cache: 'no-store' });
    expect(result.status).toBe('ready');
    expect(service.read()?.branding.displayName).toBe('Computer & Electronic');
    expect(() => {
      (service.read()!.branding as { displayName: string }).displayName = 'Otra';
    }).toThrow();
  });

  it('trata el JSON malformado como error', async () => {
    respond('{');
    const result = await service.load(true);
    expect(result.status).toBe('production-blocked');
    expect(result.problems[0]?.message).toContain('JSON válido');
    expect(service.read()).toBeNull();
  });

  it('trata un HTTP distinto de 200 como error', async () => {
    respond('no', 404);
    const result = await service.load(true);
    expect(result.status).toBe('production-blocked');
    expect(result.problems[0]?.message).toContain('404');
    expect(service.read()).toBeNull();
  });

  it('en desarrollo avisa y continúa sin inventar una configuración', async () => {
    respond('no', 503);
    const warn = spyOn(console, 'warn');
    const result = await service.load(false);
    expect(result.status).toBe('development-fallback');
    expect(result.config).toBeNull();
    expect(service.read()).toBeNull();
    expect(warn).toHaveBeenCalled();
    expect(String(warn.calls.mostRecent().args[0])).toContain('environment.ts');
    expect(String(warn.calls.mostRecent().args[0])).toContain('503');
    expect(document.getElementById('ce-installation-config-error')).toBeNull();
  });

  it('en producción muestra un error visible y no guarda la configuración', async () => {
    respond('no', 500);
    const result = await service.load(true);
    expect(result.status).toBe('production-blocked');
    const panel = document.getElementById('ce-installation-config-error');
    expect(panel?.getAttribute('role')).toBe('alert');
    expect(panel?.textContent).toContain('500');
    expect(panel?.textContent).toContain('No se pudo cargar la configuración');
    expect(service.read()).toBeNull();
  });

  it('en producción no acepta una configuración incompleta', async () => {
    const incomplete = { ...VALID_JSON, schemaVersion: '9.0' };
    respond(JSON.stringify(incomplete));
    const result = await service.load(true);
    expect(result.status).toBe('production-blocked');
    expect(result.problems.some(problem => problem.field === 'schemaVersion')).toBeTrue();
    expect(document.getElementById('ce-installation-config-error')?.textContent).toContain('schemaVersion');
  });
});
