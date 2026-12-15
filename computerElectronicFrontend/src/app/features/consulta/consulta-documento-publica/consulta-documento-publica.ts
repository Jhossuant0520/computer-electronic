import { Component, OnInit, inject } from '@angular/core';
import {
  DEFAULT_LOGO_URL,
  InstallationBrandingService
} from '../../../core/config/installation-branding.service';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DocumentoOrdenServicioService } from '../../../core/services/documento-orden-servicio.service';
import { ConsultaDocumentoPublicoDTO } from '../../../core/models/documento-orden-servicio.models';
import { CeLoadingStateComponent } from '../../../shared/components/ce-loading-state/ce-loading-state';
import { CeErrorStateComponent } from '../../../shared/components/ce-error-state/ce-error-state';
import { CeThemeToggleComponent } from '../../../shared/components/ce-theme-toggle/ce-theme-toggle';
import { formatFechaOrden } from '../../panelAdmin/servicios/servicio-ui';
import { labelTipoDocumento } from '../../../core/models/documento-orden-servicio.models';

type Estado = 'loading' | 'ready' | 'error' | 'sin-token';

@Component({
  selector: 'app-consulta-documento-publica',
  standalone: true,
  imports: [
    RouterLink,
    CeLoadingStateComponent,
    CeErrorStateComponent,
    CeThemeToggleComponent
  ],
  templateUrl: './consulta-documento-publica.html',
  styleUrl: './consulta-documento-publica.scss'
})
export class ConsultaDocumentoPublicaComponent implements OnInit {
  private readonly branding = inject(InstallationBrandingService);
  private logoFallback = false;
  logoSrc = this.branding.logoUrl();
  readonly brandName = this.branding.displayName();

  state: Estado = 'loading';
  data: ConsultaDocumentoPublicoDTO | null = null;
  errorMessage = 'No encontramos este documento.';

  readonly fecha = formatFechaOrden;
  readonly labelTipo = labelTipoDocumento;

  onLogoError(): void {
    if (this.logoFallback) {
      return;
    }
    this.logoFallback = true;
    this.logoSrc = DEFAULT_LOGO_URL;
  }

  constructor(
    private route: ActivatedRoute,
    private documentoService: DocumentoOrdenServicioService
  ) {}

  ngOnInit(): void {
    const token = this.route.snapshot.paramMap.get('token')?.trim();
    if (!token) {
      this.state = 'sin-token';
      this.errorMessage = 'El enlace no es válido.';
      return;
    }
    this.documentoService.consultaDocumentoPublico(token).subscribe({
      next: dto => {
        this.data = dto;
        this.state = 'ready';
      },
      error: () => {
        this.state = 'error';
        this.errorMessage = 'No encontramos este documento o el enlace ya no es válido.';
      }
    });
  }
}
