import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  DEFAULT_LOGO_URL,
  InstallationBrandingService
} from '../../../../core/config/installation-branding.service';
import {
  InstallationContactService,
  mailtoHref,
  telHref,
  websiteHref,
  whatsappHref
} from '../../../../core/config/installation-contact.service';

@Component({
  selector: 'app-footer-homepage',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './footer-homepage.html',
  styleUrl: './footer-homepage.scss'
})
export class FooterHomepage {
  private readonly branding = inject(InstallationBrandingService);
  private readonly installationContact = inject(InstallationContactService);
  private logoFallback = false;

  currentYear = new Date().getFullYear();
  logoSrc = this.branding.logoUrl();
  readonly brandName = this.branding.displayName();
  /** Sin config se conservan los datos que el footer ya mostraba. El teléfono y el sitio web no tenían fila propia. */
  readonly email = this.installationContact.present('email', 'soporte@computerelectronic.com');
  readonly emailHref = mailtoHref(this.email);
  readonly whatsappLabel = this.installationContact.present('whatsapp', '+57 302 5499616');
  readonly whatsappUrl = whatsappHref(this.whatsappLabel);
  readonly direccion = this.installationContact.present('address', 'B.Gaitan Calle 50 #53-04');
  readonly telefono = this.installationContact.present('phone', null);
  readonly telefonoHref = telHref(this.telefono);
  readonly websiteUrl = websiteHref(this.installationContact.present('website', null));

  onLogoError(): void {
    if (this.logoFallback) {
      return;
    }
    this.logoFallback = true;
    this.logoSrc = DEFAULT_LOGO_URL;
  }
}
