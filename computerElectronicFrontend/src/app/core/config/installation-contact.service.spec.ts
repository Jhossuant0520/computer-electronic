import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { FooterHomepage } from '../../homepage/home-page/components/footer-homepage/footer-homepage';
import { Contact } from '../../homepage/home-page/components/contact/contact';
import { CtaHomepage } from '../../homepage/home-page/components/cta-homepage/cta-homepage';
import { InstallationConfig } from './installation-config.model';
import {
  InstallationContactService,
  mailtoHref,
  telHref,
  websiteHref,
  whatsappHref
} from './installation-contact.service';
import { InstallationConfigService } from './installation-config.service';

const COMPILED_PHONE = '+57 302 5499616';

function configWith(contact: Partial<InstallationConfig['contact']>): InstallationConfig {
  return {
    schemaVersion: '1.0',
    installation: { environment: 'production' },
    branding: {
      displayName: 'Taller Norte',
      shortName: 'TN',
      logoUrl: '/marca.png',
      faviconUrl: '/marca.ico',
      colors: { primary: '#112233', secondary: '#445566', accent: '#778899' },
      typography: { fontFamily: 'Inter, sans-serif' }
    },
    contact: {
      phone: '+57 300 111 2233',
      whatsapp: '+57 300 111 2244',
      email: 'hola@tallernorte.example',
      address: 'Calle 10 #20-30',
      website: 'https://tallernorte.example',
      ...contact
    },
    urls: {
      apiOrigin: 'https://api.tallernorte.example',
      apiBaseUrl: 'https://api.tallernorte.example/api',
      publicWebBaseUrl: 'https://tallernorte.example'
    },
    features: { showPublicCatalog: false }
  };
}

describe('InstallationContactService', () => {
  let contact: InstallationContactService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [FooterHomepage, Contact, CtaHomepage],
      providers: [provideRouter([])]
    });
    contact = TestBed.inject(InstallationContactService);
  });

  async function load(value: InstallationConfig): Promise<void> {
    spyOn(window, 'fetch').and.resolveTo(new Response(JSON.stringify(value), { status: 200 }));
    await TestBed.inject(InstallationConfigService).load(true);
  }

  it('usa el teléfono de la instalación', async () => {
    await load(configWith({}));
    expect(contact.present('phone', COMPILED_PHONE)).toBe('+57 300 111 2233');
  });

  it('usa el WhatsApp de la instalación', async () => {
    await load(configWith({}));
    expect(contact.present('whatsapp', '+57 317 290 1206')).toBe('+57 300 111 2244');
  });

  it('usa el correo de la instalación', async () => {
    await load(configWith({}));
    expect(contact.present('email', 'soporte@computerelectronic.com')).toBe('hola@tallernorte.example');
  });

  it('usa la dirección de la instalación', async () => {
    await load(configWith({}));
    expect(contact.present('address', 'B.Gaitan Calle 50 #53-04')).toBe('Calle 10 #20-30');
  });

  it('usa el sitio web de la instalación', async () => {
    await load(configWith({}));
    expect(contact.present('website', null)).toBe('https://tallernorte.example');
  });

  it('arma enlaces tel y mailto', () => {
    expect(telHref('+57 300 111 2233')).toBe('tel:+573001112233');
    expect(mailtoHref(' hola@tallernorte.example ')).toBe('mailto:hola@tallernorte.example');
    expect(telHref('   ')).toBeNull();
    expect(mailtoHref('')).toBeNull();
  });

  it('arma el enlace de WhatsApp sin duplicar el indicativo', () => {
    expect(whatsappHref('+57 300 111 2244')).toBe('https://wa.me/573001112244');
    expect(whatsappHref('57 300 111 2244', 'Hola')).toBe(
      'https://wa.me/573001112244?text=' + encodeURIComponent('Hola')
    );
    expect(whatsappHref('sin numero')).toBeNull();
  });

  it('oculta los campos vacíos', async () => {
    await load(configWith({
      phone: '',
      whatsapp: ' ',
      email: '',
      address: '',
      website: ''
    }));
    expect(contact.present('phone', COMPILED_PHONE)).toBeNull();
    expect(contact.present('whatsapp', '+57 317 290 1206')).toBeNull();
    expect(contact.present('email', 'soporte@computerelectronic.com')).toBeNull();
    expect(contact.present('address', 'B.Gaitan Calle 50 #53-04')).toBeNull();
    expect(websiteHref(contact.present('website', 'https://otra.example'))).toBeNull();
  });

  it('en el fallback de desarrollo conserva el dato compilado', () => {
    expect(contact.isLoaded()).toBeFalse();
    expect(contact.value('phone')).toBeNull();
    expect(contact.present('phone', COMPILED_PHONE)).toBe(COMPILED_PHONE);
    expect(contact.present('email', 'soporte@computerelectronic.com'))
      .toBe('soporte@computerelectronic.com');
  });

  it('en producción no rellena un contacto vacío con datos de otra empresa', async () => {
    await load(configWith({ phone: '', whatsapp: '', email: '', address: '', website: '' }));
    expect(contact.isLoaded()).toBeTrue();
    expect(contact.present('phone', COMPILED_PHONE)).toBeNull();
    expect(contact.present('whatsapp', '+57 317 290 1206')).toBeNull();
    expect(contact.present('email', 'soporte@computerelectronic.com')).toBeNull();
    expect(contact.present('address', 'B.Gaitan Calle 50 #53-04')).toBeNull();

    const footer = TestBed.createComponent(FooterHomepage);
    footer.detectChanges();
    const text = footer.nativeElement.textContent as string;
    expect(footer.nativeElement.querySelector('a[href^="mailto:"]')).toBeNull();
    expect(footer.nativeElement.querySelector('a[href*="wa.me"]')).toBeNull();
    expect(footer.nativeElement.querySelector('a[href^="tel:"]')).toBeNull();
    expect(text).not.toContain('302 5499616');
    expect(text).not.toContain('317 290 1206');
    expect(text).not.toContain('soporte@computerelectronic.com');
    expect(text).not.toContain('B.Gaitan');
  });

  it('el footer, el contacto y el llamado a la acción usan el JSON cargado', async () => {
    await load(configWith({}));

    const footer = TestBed.createComponent(FooterHomepage);
    footer.detectChanges();
    const footerEl = footer.nativeElement as HTMLElement;
    expect(footerEl.querySelector('a[href="tel:+573001112233"]')).toBeTruthy();
    expect(footerEl.querySelector('a[href="mailto:hola@tallernorte.example"]')).toBeTruthy();
    expect(footerEl.querySelector('a[href="https://wa.me/573001112244"]')).toBeTruthy();
    expect(footerEl.querySelector('a[href="https://tallernorte.example"]')).toBeTruthy();
    expect(footerEl.textContent).toContain('Calle 10 #20-30');

    const cta = TestBed.createComponent(CtaHomepage);
    cta.detectChanges();
    expect(cta.componentInstance.whatsappUrl).toBe('https://wa.me/573001112244');

    const section = TestBed.createComponent(Contact);
    section.detectChanges();
    expect(section.nativeElement.querySelector('a[href="https://wa.me/573001112244"]')).toBeTruthy();
    expect(section.nativeElement.textContent).toContain('Calle 10 #20-30');
  });

  it('sin config el footer conserva el contacto compilado', () => {
    const footer = TestBed.createComponent(FooterHomepage);
    footer.detectChanges();
    const el = footer.nativeElement as HTMLElement;
    expect(el.querySelector('a[href="mailto:soporte@computerelectronic.com"]')).toBeTruthy();
    expect(el.querySelector('a[href="https://wa.me/573025499616"]')).toBeTruthy();
    expect(el.textContent).toContain('B.Gaitan Calle 50 #53-04');
    expect(el.querySelector('a[href^="tel:"]')).toBeNull();
  });
});
