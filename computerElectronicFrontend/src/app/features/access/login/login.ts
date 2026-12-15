import { Component, inject } from '@angular/core';
import {
  DEFAULT_LOGO_URL,
  InstallationBrandingService
} from '../../../core/config/installation-branding.service';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './login.html',
  styleUrls: ['./login.scss']
})
export class LoginComponent {
  private readonly branding = inject(InstallationBrandingService);
  private logoFallback = false;
  logoSrc = this.branding.logoUrl();
  readonly brandName = this.branding.displayName();

  usuarioLogin = '';
  passwordLogin = '';
  error = '';
  loading: boolean = false;
  showPassword: boolean = false;

  constructor(private authService: AuthService, private router: Router) {}

  login() {
    this.loading = true;
    this.error = '';
    this.authService.login(this.usuarioLogin, this.passwordLogin).subscribe({
      next: (response) => {
        this.authService.guardarToken(response.token);
        this.router.navigate(['/dashboard']);
        this.loading = false;
      },
      error: () => {
        this.error = 'Credenciales inválidas';
        this.loading = false;
      }
    });
  }

  onLogoError(): void {
    if (this.logoFallback) {
      return;
    }
    this.logoFallback = true;
    this.logoSrc = DEFAULT_LOGO_URL;
  }

  togglePassword() {
    this.showPassword = !this.showPassword;
  }
}
