import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { NavbarHomepage } from '../../homepage/home-page/components/navbar-homepage/navbar-homepage';
import { InstallationConfig } from './installation-config.model';
import { InstallationConfigService } from './installation-config.service';
import {
  InstallationBrandingService,
  clearInstallationBrandingDom
} from './installation-branding.service';

const BRAND = {
  displayName: 'Taller Norte',
  shortName: 'TN',
  logoUrl: '/marca.png',
  faviconUrl: '/marca.ico',
  colors: { primary: '#112233', secondary: '#445566', accent: '#778899' },
  typography: { fontFamily: 'Georgia, serif' }
};

function installedConfig(): InstallationConfig {
  return {
    schemaVersion: '1.0',
    installation: { environment: 'production' },
    branding: {
      ...BRAND,
      colors: { ...BRAND.colors },
      typography: { ...BRAND.typography }
    },
    contact: { phone: '', whatsapp: '', email: '', address: '', website: '' },
    urls: {
      apiOrigin: 'https://api.instalacion.example',
      apiBaseUrl: 'https://api.instalacion.example/api',
      publicWebBaseUrl: 'https://portal.instalacion.example'
    },
    features: { showPublicCatalog: false }
  };
}

describe('InstallationBrandingService', () => {
  let branding: InstallationBrandingService;
  let titleInicial: string;

  beforeEach(() => {
    titleInicial = document.title;
    TestBed.configureTestingModule({
      imports: [NavbarHomepage],
      providers: [provideRouter([])]
    });
    branding = TestBed.inject(InstallationBrandingService);
    document.querySelectorAll('link[rel="icon"]').forEach(node => node.remove());
    const icon = document.createElement('link');
    icon.rel = 'icon';
    icon.href = 'logoCompuu.ico';
    document.head.appendChild(icon);
  });

  afterEach(() => {
    clearInstallationBrandingDom();
    document.title = titleInicial;
    document.querySelectorAll('link[rel="icon"]').forEach(node => node.remove());
  });

  it('expone el nombre comercial de la instalación', async () => {
    await loadInstalled();
    expect(branding.displayName()).toBe('Taller Norte');

    const fixture = TestBed.createComponent(NavbarHomepage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Taller Norte');
  });

  it('expone el nombre compacto', async () => {
    await loadInstalled();
    expect(branding.shortName()).toBe('TN');
  });

  it('expone el logotipo de la instalación', async () => {
    await loadInstalled();
    expect(branding.logoUrl()).toBe('/marca.png');
    const fixture = TestBed.createComponent(NavbarHomepage);
    fixture.detectChanges();
    const logo = fixture.nativeElement.querySelector('img') as HTMLImageElement;
    expect(logo.getAttribute('src')).toBe('/marca.png');
    expect(logo.getAttribute('alt')).toBe('Taller Norte');
  });

  it('actualiza el favicon existente', async () => {
    await loadInstalled();
    branding.apply();
    const icon = document.querySelector('link[rel="icon"]') as HTMLLinkElement;
    expect(icon.getAttribute('href')).toContain('marca.ico');
  });

  it('actualiza el título del navegador', async () => {
    await loadInstalled();
    branding.apply();
    expect(document.title).toBe('Taller Norte');
  });

  it('aplica primario, secundario y acento sin tocar el tema', async () => {
    document.documentElement.setAttribute('data-theme', 'dark');
    await loadInstalled();
    branding.apply();
    const root = document.documentElement;
    expect(root.style.getPropertyValue('--color-primary').trim()).toBe('#112233');
    expect(root.style.getPropertyValue('--color-secondary').trim()).toBe('#445566');
    expect(root.style.getPropertyValue('--ce-neon').trim()).toBe('#778899');
    expect(root.getAttribute('data-theme')).toBe('dark');

    root.setAttribute('data-theme', 'light');
    expect(root.getAttribute('data-theme')).toBe('light');
    expect(root.style.getPropertyValue('--color-primary').trim()).toBe('#112233');
    expect(root.classList.contains('ce-install-brand')).toBeTrue();
  });

  it('aplica la familia tipográfica en --font-sans', async () => {
    await loadInstalled();
    branding.apply();
    expect(document.documentElement.style.getPropertyValue('--font-sans').trim())
      .toBe('Georgia, serif');
  });

  it('no agrega otro favicon al aplicar la configuración otra vez', async () => {
    await loadInstalled();
    branding.apply();
    branding.apply();
    expect(document.querySelectorAll('link[rel="icon"]').length).toBe(1);
  });

  it('un logo que no carga vuelve al logo compilado sin interrumpir', () => {
    const img = document.createElement('img');
    img.src = '/marca-ausente.png';
    const event = new Event('error');
    Object.defineProperty(event, 'target', { value: img });

    expect(() => branding.recoverLogo(event)).not.toThrow();
    expect(img.src).toContain('LogoEmpresa1.png');
    const first = img.src;
    expect(() => branding.recoverLogo(event)).not.toThrow();
    expect(img.src).toBe(first);
  });
});

async function loadInstalled(): Promise<void> {
  spyOn(window, 'fetch').and.resolveTo(
    new Response(JSON.stringify(installedConfig()), { status: 200 })
  );
  await TestBed.inject(InstallationConfigService).load(true);
}
