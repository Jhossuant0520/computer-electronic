import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import {
  InstallationContactService,
  whatsappHref
} from '../../../../core/config/installation-contact.service';

@Component({
  selector: 'app-cta-homepage',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './cta-homepage.html',
  styleUrl: './cta-homepage.scss'
})
export class CtaHomepage {
  private readonly installationContact = inject(InstallationContactService);
  readonly whatsappUrl = whatsappHref(
    this.installationContact.present('whatsapp', '+57 317 290 1206')
  );
}
