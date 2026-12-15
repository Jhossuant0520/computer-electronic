import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { urlConsultaOtPublica } from '../../features/panelAdmin/servicios/whatsapp-asistido.util';
import { ProductoService } from '../services/producto.service';
import { ThemeService } from '../services/theme.service';
import { InstallationConfig } from './installation-config.model';
import { initializeInstallationThenTheme } from './installation-config.initializer';
import { InstallationConfigService } from './installation-config.service';
import { InstallationBrandingService, clearInstallationBrandingDom } from './installation-branding.service';
import { applyInstallationUrls, readInstallationUrls } from './installation-urls';
import { resolverUrlMedia } from '../utils/media-url';

const ORIGINAL_URLS = readInstallationUrls();

const INSTALLED_URLS = {
  apiOrigin: 'https://api.instalacion.example',
  apiBaseUrl: 'https://api.instalacion.example/api',
  publicWebBaseUrl: 'https://portal.instalacion.example'
};

function installedConfig(): InstallationConfig {
  return {
    schemaVersion: '1.0',
    installation: { environment: 'production' },
    branding: {
      displayName: 'Taller Instalado',
      shortName: 'TI',
      logoUrl: '/logo.png',
      faviconUrl: '/favicon.ico',
      colors: { primary: '#112233', secondary: '#445566', accent: '#778899' },
      typography: { fontFamily: 'Inter, sans-serif' }
    },
    contact: {
      phone: '',
      whatsapp: '',
      email: '',
      address: '',
      website: ''
    },
    urls: { ...INSTALLED_URLS },
    features: { showPublicCatalog: false }
  };
}

describe('URLs de instalación', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
  });

  afterEach(() => {
    clearInstallationBrandingDom();
    applyInstallationUrls(ORIGINAL_URLS);
  });

  it('aplica apiOrigin', async () => {
    await bootWithInstalledConfig();
    expect(environment.apiOrigin).toBe(INSTALLED_URLS.apiOrigin);
  });

  it('aplica apiBaseUrl', async () => {
    await bootWithInstalledConfig();
    expect(environment.apiBaseUrl).toBe(INSTALLED_URLS.apiBaseUrl);
  });

  it('aplica publicWebBaseUrl', async () => {
    await bootWithInstalledConfig();
    expect(environment.publicWebBaseUrl).toBe(INSTALLED_URLS.publicWebBaseUrl);
    expect(urlConsultaOtPublica(environment.publicWebBaseUrl, 'abc123'))
      .toBe('https://portal.instalacion.example/consulta/ot/abc123');
  });

  it('en el fallback de desarrollo conserva las URLs de environment', async () => {
    const conservadas = {
      apiOrigin: 'http://localhost:9090',
      apiBaseUrl: 'http://localhost:9090/api',
      publicWebBaseUrl: 'http://localhost:4200'
    };
    applyInstallationUrls(conservadas);
    const fetchSpy = spyOn(window, 'fetch').and.resolveTo(new Response('no', { status: 404 }));
    const theme = jasmine.createSpyObj<ThemeService>('ThemeService', ['init']);

    await initializeInstallationThenTheme(
      TestBed.inject(InstallationConfigService),
      theme,
      TestBed.inject(InstallationBrandingService)
    );

    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(readInstallationUrls()).toEqual(conservadas);
    expect(theme.init).toHaveBeenCalled();
  });

  it('un servicio construido después del inicializador usa la URL nueva', async () => {
    await bootWithInstalledConfig();

    const productos = TestBed.inject(ProductoService);
    productos.listar().subscribe();

    const http = TestBed.inject(HttpTestingController);
    const req = http.expectOne(
      request => request.url === `${INSTALLED_URLS.apiBaseUrl}/v1/productos`
    );
    expect(req.request.method).toBe('GET');
    req.flush([]);
    http.verify();
  });

  it('media-url resuelve las rutas con el apiOrigin de la instalación', async () => {
    await bootWithInstalledConfig();
    expect(resolverUrlMedia('/api/v1/productos/imagenes/uuid.jpg'))
      .toBe(`${INSTALLED_URLS.apiOrigin}/api/v1/productos/imagenes/uuid.jpg`);
  });

  it('quita la barra final para no duplicarla al armar la ruta', () => {
    applyInstallationUrls({
      apiOrigin: 'https://api.instalacion.example/',
      apiBaseUrl: 'https://api.instalacion.example/api/',
      publicWebBaseUrl: 'https://portal.instalacion.example/'
    });
    expect(environment.apiBaseUrl).toBe('https://api.instalacion.example/api');
    expect(`${environment.apiBaseUrl}/v1/productos`).toBe('https://api.instalacion.example/api/v1/productos');
    expect(environment.apiOrigin).toBe('https://api.instalacion.example');
    expect(environment.publicWebBaseUrl).toBe('https://portal.instalacion.example');

    applyInstallationUrls({ ...INSTALLED_URLS });
    expect(readInstallationUrls()).toEqual(INSTALLED_URLS);
  });

  it('aplica las URLs después de la configuración y antes del tema, con una sola solicitud', async () => {
    const marcas: string[] = [];
    const fetchSpy = spyOn(window, 'fetch').and.callFake(async () => {
      marcas.push(`config:${environment.apiOrigin}`);
      return new Response(JSON.stringify(installedConfig()), { status: 200 });
    });
    const branding = TestBed.inject(InstallationBrandingService);
    spyOn(branding, 'apply').and.callFake(() => {
      marcas.push(
        `urls:${environment.apiOrigin}|${environment.apiBaseUrl}|${environment.publicWebBaseUrl}`
      );
      marcas.push('brand');
    });
    const theme = {
      init: () => {
        marcas.push('theme');
      }
    } as unknown as ThemeService;

    await initializeInstallationThenTheme(
      TestBed.inject(InstallationConfigService),
      theme,
      branding
    );

    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(marcas).toEqual([
      `config:${ORIGINAL_URLS.apiOrigin}`,
      `urls:${INSTALLED_URLS.apiOrigin}|${INSTALLED_URLS.apiBaseUrl}|${INSTALLED_URLS.publicWebBaseUrl}`,
      'brand',
      'theme'
    ]);
  });
});

async function bootWithInstalledConfig(): Promise<void> {
  spyOn(window, 'fetch').and.resolveTo(
    new Response(JSON.stringify(installedConfig()), { status: 200 })
  );
  const theme = jasmine.createSpyObj<ThemeService>('ThemeService', ['init']);
  await initializeInstallationThenTheme(
    TestBed.inject(InstallationConfigService),
    theme,
    TestBed.inject(InstallationBrandingService)
  );
}
