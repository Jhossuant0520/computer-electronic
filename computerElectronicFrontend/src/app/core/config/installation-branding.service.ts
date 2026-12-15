import { Injectable, inject } from '@angular/core';

import { InstallationConfig } from './installation-config.model';
import { InstallationConfigService } from './installation-config.service';

/** Identidad compilada. Se usa cuando no hay config.json válido. */
export const DEFAULT_DISPLAY_NAME = 'Computer & Electronic';
export const DEFAULT_SHORT_NAME = 'C&E';
export const DEFAULT_LOGO_URL = '/LogoEmpresa1.png';

const BRAND_CLASS = 'ce-install-brand';
const BRAND_STYLE_PROPS = [
  '--color-primary',
  '--color-secondary',
  '--ce-neon',
  '--solvix-primary',
  '--solvix-secondary',
  '--solvix-neon',
  '--font-sans',
  '--ce-install-primary',
  '--ce-install-secondary',
  '--ce-install-accent',
  '--ce-install-font'
] as const;

let previousTitle: string | null = null;
let faviconNode: HTMLLinkElement | null = null;
let createdFavicon = false;
let previousFaviconHref: string | null = null;

/**
 * Aplica el branding ya cargado. No vuelve a pedir config.json
 * y no cambia data-theme ni la preferencia ce-theme.
 */
@Injectable({ providedIn: 'root' })
export class InstallationBrandingService {
  private readonly config = inject(InstallationConfigService);

  displayName(): string {
    return this.config.read()?.branding.displayName ?? DEFAULT_DISPLAY_NAME;
  }

  shortName(): string {
    return this.config.read()?.branding.shortName ?? DEFAULT_SHORT_NAME;
  }

  logoUrl(): string {
    return this.config.read()?.branding.logoUrl ?? DEFAULT_LOGO_URL;
  }

  apply(): void {
    const branding = this.config.read()?.branding;
    if (!branding) {
      return;
    }
    applyInstallationBrandingDom(branding);
  }

  clear(): void {
    clearInstallationBrandingDom();
  }

  /**
   * Si el logo de la instalación no carga, vuelve al logo compilado una sola vez.
   */
  recoverLogo(event: Event): void {
    const img = event.target;
    if (!(img instanceof HTMLImageElement)) {
      return;
    }
    if (img.dataset['ceLogoFallback'] === '1') {
      return;
    }
    img.dataset['ceLogoFallback'] = '1';
    const current = img.getAttribute('src') ?? '';
    if (current === DEFAULT_LOGO_URL || img.src.endsWith(DEFAULT_LOGO_URL)) {
      return;
    }
    img.src = DEFAULT_LOGO_URL;
  }
}

export function applyInstallationBrandingDom(branding: InstallationConfig['branding']): void {
  const root = document.documentElement;
  if (previousTitle === null) {
    previousTitle = document.title;
  }
  document.title = branding.displayName;

  const icon = ensureFavicon();
  if (previousFaviconHref === null) {
    previousFaviconHref = icon.getAttribute('href');
  }
  icon.href = branding.faviconUrl;

  root.style.setProperty('--color-primary', branding.colors.primary);
  root.style.setProperty('--color-secondary', branding.colors.secondary);
  root.style.setProperty('--ce-neon', branding.colors.accent);
  root.style.setProperty('--solvix-primary', branding.colors.primary);
  root.style.setProperty('--solvix-secondary', branding.colors.secondary);
  root.style.setProperty('--solvix-neon', branding.colors.accent);
  root.style.setProperty('--font-sans', branding.typography.fontFamily);
  root.style.setProperty('--ce-install-primary', branding.colors.primary);
  root.style.setProperty('--ce-install-secondary', branding.colors.secondary);
  root.style.setProperty('--ce-install-accent', branding.colors.accent);
  root.style.setProperty('--ce-install-font', branding.typography.fontFamily);
  root.classList.add(BRAND_CLASS);
}

export function clearInstallationBrandingDom(): void {
  const root = document.documentElement;
  if (previousTitle !== null) {
    document.title = previousTitle;
    previousTitle = null;
  }
  if (faviconNode) {
    if (createdFavicon) {
      faviconNode.remove();
    } else if (previousFaviconHref !== null) {
      faviconNode.setAttribute('href', previousFaviconHref);
    }
  }
  faviconNode = null;
  createdFavicon = false;
  previousFaviconHref = null;
  root.classList.remove(BRAND_CLASS);
  for (const prop of BRAND_STYLE_PROPS) {
    root.style.removeProperty(prop);
  }
}

function ensureFavicon(): HTMLLinkElement {
  if (faviconNode?.isConnected) {
    return faviconNode;
  }
  const existing = document.querySelector<HTMLLinkElement>('link[rel="icon"]');
  if (existing) {
    faviconNode = existing;
    createdFavicon = false;
    return existing;
  }
  const created = document.createElement('link');
  created.rel = 'icon';
  document.head.appendChild(created);
  faviconNode = created;
  createdFavicon = true;
  return created;
}
