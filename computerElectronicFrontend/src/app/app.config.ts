import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners, provideZoneChangeDetection } from '@angular/core';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { MAT_SNACK_BAR_DEFAULT_OPTIONS } from '@angular/material/snack-bar';
import { AuthInterceptor } from './core/interceptors/auth.interceptor';
import { InstallationBrandingService } from './core/config/installation-branding.service';
import { initializeInstallationThenTheme } from './core/config/installation-config.initializer';
import { InstallationConfigService } from './core/config/installation-config.service';
import { ThemeService } from './core/services/theme.service';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes, withInMemoryScrolling({
      anchorScrolling: 'enabled'
    })),
    provideHttpClient(withInterceptors([AuthInterceptor])),
    provideAppInitializer(() => {
      const installation = inject(InstallationConfigService);
      const theme = inject(ThemeService);
      const branding = inject(InstallationBrandingService);
      return initializeInstallationThenTheme(installation, theme, branding);
    }),
    {
      provide: MAT_SNACK_BAR_DEFAULT_OPTIONS,
      useValue: {
        duration: 3500,
        horizontalPosition: 'end',
        verticalPosition: 'top',
        panelClass: ['ce-snack']
      }
    }
  ]
};
