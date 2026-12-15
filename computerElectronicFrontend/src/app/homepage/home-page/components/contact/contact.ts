import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  InstallationContactService,
  mailtoHref,
  telHref,
  websiteHref,
  whatsappHref
} from '../../../../core/config/installation-contact.service';

@Component({
  selector: 'app-contact',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './contact.html',
  styleUrls: ['./contact.scss']
})
export class Contact {
  private readonly installationContact = inject(InstallationContactService);

  readonly whatsappLabel = this.installationContact.present('whatsapp', '+57 317 290 1206');
  readonly whatsappUrl = whatsappHref(this.whatsappLabel);
  readonly direccion = this.installationContact.present('address', 'Barrio Gaitan Calle 50 #53-04');
  readonly telefono = this.installationContact.present('phone', null);
  readonly telefonoHref = telHref(this.telefono);
  readonly email = this.installationContact.present('email', null);
  readonly emailHref = mailtoHref(this.email);
  readonly websiteUrl = websiteHref(this.installationContact.present('website', null));
  submitted = false;
  invalid = false;
  noBackend = false;

  form = {
    name: '',
    phone: '',
    serviceType: 'reparacion',
    message: '',
    privacy: false
  };

  onSubmit(): void {
    this.invalid = false;
    this.noBackend = false;
    this.submitted = false;

    if (!this.form.name.trim() || !this.form.phone.trim() || !this.form.message.trim() || !this.form.privacy) {
      this.invalid = true;
      return;
    }

    this.submitted = true;
    this.noBackend = true;

    const texto = [
      `Hola, soy ${this.form.name.trim()}.`,
      `Teléfono: ${this.form.phone.trim()}.`,
      `Servicio: ${this.form.serviceType}.`,
      this.form.message.trim()
    ].join(' ');

    const destino = whatsappHref(this.whatsappLabel, texto);
    if (!destino) {
      return;
    }

    window.open(destino, '_blank', 'noopener,noreferrer');
  }
}
