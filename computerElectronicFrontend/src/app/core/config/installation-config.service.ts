import { Injectable } from '@angular/core';

import { environment } from '../../../environments/environment';
import {
  INSTALLATION_CONFIG_URL,
  InstallationConfig,
  InstallationConfigProblem,
  InstallationLoadResult
} from './installation-config.model';
import {
  formatInstallationProblems,
  validateInstallationConfig
} from './installation-config.validation';

const ERROR_ELEMENT_ID = 'ce-installation-config-error';

/**
 * Carga /config/config.json antes del resto del arranque.
 * El archivo vive en public/config y se reemplaza después del build, sin recompilar.
 * No aplica branding ni tema. Las URLs las escribe el inicializador, con el resultado de esta única carga.
 */
@Injectable({ providedIn: 'root' })
export class InstallationConfigService {
  private snapshot: InstallationConfig | null = null;
  private lastResult: InstallationLoadResult | null = null;

  /** Configuración validada, o null si hubo fallback de desarrollo o bloqueo. */
  read(): InstallationConfig | null {
    return this.snapshot;
  }

  lastLoad(): InstallationLoadResult | null {
    return this.lastResult;
  }

  /**
   * @param production por defecto environment.production. Las pruebas pueden forzarlo.
   */
  async load(production: boolean = environment.production): Promise<InstallationLoadResult> {
    const fetched = await this.fetchDocument();
    const result = this.decide(fetched, production);
    this.lastResult = result;
    this.snapshot = result.status === 'ready' ? result.config : null;

    if (result.status === 'development-fallback') {
      console.warn(
        'Configuración de instalación no disponible en desarrollo. '
        + 'Se continúa con environment.ts.\n'
        + formatInstallationProblems(result.problems)
      );
    }
    if (result.status === 'production-blocked') {
      this.showProductionError(result.problems);
    }
    return result;
  }

  private async fetchDocument(): Promise<
    | { ok: true; value: unknown }
    | { ok: false; problems: InstallationConfigProblem[] }
  > {
    let response: Response;
    try {
      response = await fetch(INSTALLATION_CONFIG_URL, { cache: 'no-store' });
    } catch (error) {
      const detail = error instanceof Error ? error.message : 'error de red';
      return {
        ok: false,
        problems: [{
          field: INSTALLATION_CONFIG_URL,
          message: `No se pudo solicitar el archivo (${detail}).`
        }]
      };
    }

    if (!response.ok) {
      return {
        ok: false,
        problems: [{
          field: INSTALLATION_CONFIG_URL,
          message: `La respuesta HTTP no es válida (${response.status}).`
        }]
      };
    }

    const text = await response.text();
    try {
      return { ok: true, value: JSON.parse(text) as unknown };
    } catch {
      return {
        ok: false,
        problems: [{
          field: INSTALLATION_CONFIG_URL,
          message: 'El archivo no contiene JSON válido.'
        }]
      };
    }
  }

  private decide(
    fetched: { ok: true; value: unknown } | { ok: false; problems: InstallationConfigProblem[] },
    production: boolean
  ): InstallationLoadResult {
    if (!fetched.ok) {
      return this.blockedOrFallback(production, fetched.problems);
    }

    const validated = validateInstallationConfig(fetched.value);
    if (validated.config && validated.problems.length === 0) {
      return { status: 'ready', config: deepFreeze(validated.config), problems: [] };
    }

    return this.blockedOrFallback(production, validated.problems);
  }

  private blockedOrFallback(
    production: boolean,
    problems: InstallationConfigProblem[]
  ): InstallationLoadResult {
    if (!production) {
      return { status: 'development-fallback', config: null, problems };
    }
    return { status: 'production-blocked', config: null, problems };
  }

  private showProductionError(problems: InstallationConfigProblem[]): void {
    if (typeof document === 'undefined') {
      return;
    }
    const existing = document.getElementById(ERROR_ELEMENT_ID);
    const panel = existing ?? document.createElement('div');
    panel.id = ERROR_ELEMENT_ID;
    panel.setAttribute('role', 'alert');
    panel.style.cssText = [
      'position:fixed',
      'inset:0',
      'z-index:2147483646',
      'display:flex',
      'align-items:center',
      'justify-content:center',
      'padding:24px',
      'background:#020617',
      'color:#ffffff',
      'font-family:Inter,Segoe UI,sans-serif'
    ].join(';');

    panel.replaceChildren();
    const card = document.createElement('div');
    card.style.cssText = 'max-width:36rem;width:100%';
    const title = document.createElement('h1');
    title.textContent = 'No se pudo cargar la configuración de esta instalación';
    title.style.cssText = 'margin:0 0 12px;font-size:1.5rem;font-weight:600';
    const intro = document.createElement('p');
    intro.textContent = 'Revisa /config/config.json. La aplicación no continúa con datos incompletos.';
    intro.style.cssText = 'margin:0 0 16px;line-height:1.5';
    const list = document.createElement('ul');
    list.style.cssText = 'margin:0;padding-left:1.2rem;line-height:1.5';
    for (const problem of problems) {
      const item = document.createElement('li');
      item.textContent = `${problem.field}: ${problem.message}`;
      list.appendChild(item);
    }
    card.append(title, intro, list);
    panel.appendChild(card);
    if (!existing) {
      document.body.appendChild(panel);
    }
  }
}

function deepFreeze<T>(value: T): T {
  if (value && typeof value === 'object' && !Object.isFrozen(value)) {
    Object.freeze(value);
    for (const child of Object.values(value as object)) {
      deepFreeze(child);
    }
  }
  return value;
}
