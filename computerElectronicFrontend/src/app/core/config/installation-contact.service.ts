import { Injectable, inject } from '@angular/core';

import { InstallationConfig } from './installation-config.model';
import { InstallationConfigService } from './installation-config.service';

export type InstallationContactField = keyof InstallationConfig['contact'];

/**
 * Lee contact.* de la configuración ya cargada.
 * null en value() significa que no hay config: el componente conserva su dato compilado.
 * Cadena vacía significa que la instalación dejó el campo en blanco: no se muestra otro contacto.
 */
@Injectable({ providedIn: 'root' })
export class InstallationContactService {
  private readonly config = inject(InstallationConfigService);

  isLoaded(): boolean {
    return this.config.read() !== null;
  }

  value(field: InstallationContactField): string | null {
    const loaded = this.config.read();
    if (!loaded) {
      return null;
    }
    return loaded.contact[field].trim();
  }

  /**
   * Con config válida usa solo el JSON. Sin config, devuelve el dato compilado del componente.
   * Un campo vacío del JSON no rellena con el dato compilado.
   */
  present(field: InstallationContactField, compiled: string | null): string | null {
    if (!this.isLoaded()) {
      const fallback = compiled?.trim() ?? '';
      return fallback || null;
    }
    return this.value(field) || null;
  }
}

export function digitsForWhatsApp(value: string): string | null {
  const digits = value.replace(/\D/g, '');
  return digits || null;
}

export function whatsappHref(value: string | null | undefined, text?: string): string | null {
  const digits = value?.trim() ? digitsForWhatsApp(value) : null;
  if (!digits) {
    return null;
  }
  const base = `https://wa.me/${digits}`;
  if (!text) {
    return base;
  }
  return `${base}?text=${encodeURIComponent(text)}`;
}

export function telHref(value: string | null | undefined): string | null {
  const raw = value?.trim();
  if (!raw) {
    return null;
  }
  const compact = raw.replace(/[^\d+]/g, '').replace(/(?!^)\+/g, '');
  if (!compact || compact === '+') {
    return null;
  }
  return `tel:${compact}`;
}

export function mailtoHref(value: string | null | undefined): string | null {
  const email = value?.trim();
  if (!email || !email.includes('@') || /\s/.test(email)) {
    return null;
  }
  return `mailto:${email}`;
}

export function websiteHref(value: string | null | undefined): string | null {
  const url = value?.trim();
  if (!url || !/^https?:\/\//i.test(url)) {
    return null;
  }
  return url;
}
