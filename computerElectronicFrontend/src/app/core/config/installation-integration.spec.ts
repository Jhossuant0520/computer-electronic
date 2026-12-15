import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { environment } from '../../../environments/environment';
import { FooterHomepage } from '../../homepage/home-page/components/footer-homepage/footer-homepage';
import { NavbarHomepage } from '../../homepage/home-page/components/navbar-homepage/navbar-homepage';
import { ProductoService } from '../services/producto.service';
import { ThemeService } from '../services/theme.service';
import { InstallationConfig } from './installation-config.model';
import {
  InstallationBrandingService,
  clearInstallationBrandingDom
} from './installation-branding.service';
import { initializeInstallationThenTheme } from './installation-config.initializer';
import { InstallationConfigService } from './installation-config.service';
import { InstallationContactService } from './installation-contact.service';
import { applyInstallationUrls, readInstallationUrls } from './installation-urls';

const URLS_COMPILADAS = readInstallationUrls();

/** Instalación A: identidad y contacto de ejemplo de Computer & Electronic. */
function instalacionA(): InstallationConfig {
  return {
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
}

/** Instalación B: empresa ficticia. Las URLs traen barra final para comprobar que no se duplica. */
function instalacionB(): InstallationConfig {
  return {
    schemaVersion: '1.0',
    installation: { environment: 'demo' },
    branding: {
      displayName: 'Taller Demostración Andina',
      shortName: 'TDA',
      logoUrl: '/marca-demostracion.png',
      faviconUrl: '/favicon-demostracion.ico',
      colors: { primary: '#c45c26', secondary: '#8c3d12', accent: '#e8a317' },
      typography: { fontFamily: 'Georgia, serif' }
    },
    contact: {
      phone: '+57 601 555 0101',
      whatsapp: '+57 320 555 0199',
      email: 'hola@taller-demostracion.example',
      address: 'Carrera 7 #12-34, Local 2, Bogotá',
      website: 'https://taller-demostracion.example'
    },
    urls: {
      apiOrigin: 'https://api.taller-demostracion.example/',
      apiBaseUrl: 'https://api.taller-demostracion.example/api/',
      publicWebBaseUrl: 'https://taller-demostracion.example/'
    },
    features: { showPublicCatalog: false }
  };
}

describe('Integración de instalación', () => {
  beforeEach(() => {
    document.title = 'Computer';
    document.querySelectorAll('link[rel="icon"]').forEach(node => node.remove());
    const icon = document.createElement('link');
    icon.rel = 'icon';
    icon.href = 'logoCompuu.ico';
    document.head.appendChild(icon);
  });

  afterEach(() => {
    clearInstallationBrandingDom();
    applyInstallationUrls(URLS_COMPILADAS);
    document.getElementById('ce-installation-config-error')?.remove();
  });

  it('aplica dos configuraciones distintas con el mismo arranque y una sola lectura por vez', async () => {
    let actual = instalacionA();
    const fetchSpy = spyOn(window, 'fetch').and.callFake(
      async () => new Response(JSON.stringify(actual), { status: 200 })
    );

    await arrancar(fetchSpy);
    expect(environment.apiOrigin).toBe('https://api-test.computerelectroniccentersas.com');
    expect(environment.apiBaseUrl).toBe('https://api-test.computerelectroniccentersas.com/api');
    expect(environment.publicWebBaseUrl).toBe('https://test.computerelectroniccentersas.com');
    expect(TestBed.inject(InstallationConfigService).read()?.features.showPublicCatalog).toBeTrue();
    expectIdentidad({
      nombre: 'Computer & Electronic',
      logo: '/LogoEmpresa1.png',
      favicon: 'logoCompuu.ico',
      primario: '#4fd1ff',
      secundario: '#38bdf8',
      acento: '#00e5ff',
      fuente: 'Inter, Geist, sans-serif',
      telefono: 'tel:+573025499616',
      whatsapp: 'https://wa.me/573172901206',
      correo: 'mailto:soporte@computerelectronic.com',
      direccion: 'B.Gaitan Calle 50 #53-04',
      sitio: 'https://test.computerelectroniccentersas.com/'
    });
    expect(pedirProductos()).toBe(
      'https://api-test.computerelectroniccentersas.com/api/v1/productos'
    );

    clearInstallationBrandingDom();
    TestBed.resetTestingModule();
    fetchSpy.calls.reset();
    actual = instalacionB();

    await arrancar(fetchSpy);
    expect(environment.apiOrigin).toBe('https://api.taller-demostracion.example');
    expect(environment.apiBaseUrl).toBe('https://api.taller-demostracion.example/api');
    expect(environment.publicWebBaseUrl).toBe('https://taller-demostracion.example');
    expect(`${environment.apiBaseUrl}/v1/productos`).not.toContain('//v1');
    expect(TestBed.inject(InstallationConfigService).read()?.features.showPublicCatalog).toBeFalse();
    expectIdentidad({
      nombre: 'Taller Demostración Andina',
      logo: '/marca-demostracion.png',
      favicon: 'favicon-demostracion.ico',
      primario: '#c45c26',
      secundario: '#8c3d12',
      acento: '#e8a317',
      fuente: 'Georgia, serif',
      telefono: 'tel:+576015550101',
      whatsapp: 'https://wa.me/573205550199',
      correo: 'mailto:hola@taller-demostracion.example',
      direccion: 'Carrera 7 #12-34, Local 2, Bogotá',
      sitio: 'https://taller-demostracion.example'
    });
    expect(document.title).not.toBe('Computer & Electronic');
    expect(pedirProductos()).toBe('https://api.taller-demostracion.example/api/v1/productos');

    const barra = TestBed.createComponent(NavbarHomepage);
    barra.detectChanges();
    expect(barra.nativeElement.querySelector('a[href="/Catalogo"]')).toBeTruthy();
  });

  it('en el fallback de desarrollo conserva URLs, identidad y contacto compilados', async () => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    const fetchSpy = spyOn(window, 'fetch').and.resolveTo(new Response('no', { status: 404 }));
    const theme = jasmine.createSpyObj<ThemeService>('ThemeService', ['init']);

    await initializeInstallationThenTheme(
      TestBed.inject(InstallationConfigService),
      theme,
      TestBed.inject(InstallationBrandingService)
    );

    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(theme.init).toHaveBeenCalledTimes(1);
    expect(readInstallationUrls()).toEqual(URLS_COMPILADAS);
    expect(document.title).toBe('Computer');
    expect(document.documentElement.classList.contains('ce-install-brand')).toBeFalse();
    const contact = TestBed.inject(InstallationContactService);
    expect(contact.isLoaded()).toBeFalse();
    expect(contact.present('phone', '+57 302 5499616')).toBe('+57 302 5499616');
    expect(contact.present('email', 'soporte@computerelectronic.com'))
      .toBe('soporte@computerelectronic.com');
  });
});

async function arrancar(fetchSpy: jasmine.Spy): Promise<void> {
  TestBed.configureTestingModule({
    imports: [NavbarHomepage, FooterHomepage],
    providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
  });
  const theme = jasmine.createSpyObj<ThemeService>('ThemeService', ['init']);
  await initializeInstallationThenTheme(
    TestBed.inject(InstallationConfigService),
    theme,
    TestBed.inject(InstallationBrandingService)
  );
  expect(fetchSpy).toHaveBeenCalledTimes(1);
  expect(fetchSpy).toHaveBeenCalledWith('/config/config.json', { cache: 'no-store' });
  expect(theme.init).toHaveBeenCalledTimes(1);
}

function pedirProductos(): string {
  const productos = TestBed.inject(ProductoService);
  productos.listar().subscribe();
  const http = TestBed.inject(HttpTestingController);
  const req = http.expectOne(request => request.url.endsWith('/v1/productos'));
  const url = req.request.url;
  req.flush([]);
  http.verify();
  return url;
}

function expectIdentidad(esperado: {
  nombre: string;
  logo: string;
  favicon: string;
  primario: string;
  secundario: string;
  acento: string;
  fuente: string;
  telefono: string;
  whatsapp: string;
  correo: string;
  direccion: string;
  sitio: string;
}): void {
  const root = document.documentElement;
  expect(document.title).toBe(esperado.nombre);
  expect(root.style.getPropertyValue('--color-primary').trim()).toBe(esperado.primario);
  expect(root.style.getPropertyValue('--color-secondary').trim()).toBe(esperado.secundario);
  expect(root.style.getPropertyValue('--ce-neon').trim()).toBe(esperado.acento);
  expect(root.style.getPropertyValue('--font-sans').trim()).toBe(esperado.fuente);
  const icon = document.querySelector('link[rel="icon"]') as HTMLLinkElement;
  expect(icon.getAttribute('href')).toContain(esperado.favicon);

  const barra = TestBed.createComponent(NavbarHomepage);
  barra.detectChanges();
  const logo = barra.nativeElement.querySelector('img') as HTMLImageElement;
  expect(logo.getAttribute('src')).toContain(esperado.logo);
  expect(barra.nativeElement.textContent).toContain(esperado.nombre);

  const footer = TestBed.createComponent(FooterHomepage);
  footer.detectChanges();
  const el = footer.nativeElement as HTMLElement;
  expect(el.querySelector(`a[href="${esperado.telefono}"]`)).toBeTruthy();
  expect(el.querySelector(`a[href="${esperado.whatsapp}"]`)).toBeTruthy();
  expect(el.querySelector(`a[href="${esperado.correo}"]`)).toBeTruthy();
  expect(el.querySelector(`a[href="${esperado.sitio}"]`)).toBeTruthy();
  expect(el.textContent).toContain(esperado.direccion);
}
