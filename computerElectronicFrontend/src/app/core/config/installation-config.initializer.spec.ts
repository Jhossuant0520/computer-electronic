import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { appConfig } from '../../app.config';
import { ThemeService } from '../services/theme.service';
import { InstallationLoadResult } from './installation-config.model';
import { InstallationBrandingService } from './installation-branding.service';
import { initializeInstallationThenTheme } from './installation-config.initializer';
import { InstallationConfigService } from './installation-config.service';
import { applyInstallationUrls, readInstallationUrls } from './installation-urls';

describe('initializeInstallationThenTheme', () => {
  const urlsIniciales = readInstallationUrls();

  afterEach(() => {
    applyInstallationUrls(urlsIniciales);
  });

  it('espera la configuración antes de ThemeService.init', async () => {
    const order: string[] = [];
    let release: (result: InstallationLoadResult) => void = () => undefined;
    const pending = new Promise<InstallationLoadResult>(resolve => {
      release = resolve;
    });
    const installation = {
      load: () => {
        order.push('config');
        return pending;
      }
    } as unknown as InstallationConfigService;
    const theme = {
      init: () => {
        order.push('theme');
      }
    } as unknown as ThemeService;

    const branding = { apply: jasmine.createSpy('apply') } as unknown as InstallationBrandingService;
    const startup = initializeInstallationThenTheme(installation, theme, branding);
    expect(order).toEqual(['config']);

    release({ status: 'ready', config: null, problems: [] });
    await startup;
    expect(order).toEqual(['config', 'theme']);
  });

  it('en un bloqueo de producción no llama a ThemeService.init', async () => {
    const installation = {
      load: async () => ({
        status: 'production-blocked' as const,
        config: null,
        problems: [{ field: 'schemaVersion', message: 'Falta schemaVersion.' }]
      })
    } as unknown as InstallationConfigService;
    const theme = { init: jasmine.createSpy('init') } as unknown as ThemeService;
    const urls = readInstallationUrls();

    const branding = { apply: jasmine.createSpy('apply') } as unknown as InstallationBrandingService;
    await expectAsync(initializeInstallationThenTheme(installation, theme, branding)).toBeRejected();
    expect(branding.apply).not.toHaveBeenCalled();
    expect(theme.init).not.toHaveBeenCalled();
    expect(readInstallationUrls()).toEqual(urls);
  });

  it('el arranque de la aplicación carga la configuración antes del tema', async () => {
    const order: string[] = [];
    spyOn(InstallationConfigService.prototype, 'load').and.callFake(async () => {
      order.push('config');
      return { status: 'development-fallback', config: null, problems: [] };
    });
    spyOn(ThemeService.prototype, 'init').and.callFake(() => {
      order.push('theme');
    });

    TestBed.configureTestingModule({ providers: [...appConfig.providers] });
    await TestBed.inject(ApplicationInitStatus).donePromise;
    expect(order).toEqual(['config', 'theme']);
  });
});
