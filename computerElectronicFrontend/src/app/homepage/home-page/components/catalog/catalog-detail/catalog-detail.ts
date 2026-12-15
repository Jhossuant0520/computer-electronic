import { AfterViewInit, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, switchMap, takeUntil } from 'rxjs';
import { CatalogoProducto } from '../../../../../core/models/catalogo.models';
import { CatalogoService } from '../../../../../core/services/catalogo.service';
import { formatMoney } from '../../../../../features/panelAdmin/dashboard/utils/dashboard-format';
import { resolverUrlMedia } from '../../../../../core/utils/media-url';
import {
  enlaceWhatsAppProducto,
  labelDisponibilidad,
  subirPaginaAlInicio
} from '../catalogo-ui';
import {
  InstallationContactService,
  digitsForWhatsApp
} from '../../../../../core/config/installation-contact.service';

type DetalleViewState = 'LOADING' | 'SUCCESS' | 'ERROR';

@Component({
  selector: 'app-catalog-detail',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './catalog-detail.html',
  styleUrl: './catalog-detail.scss'
})
export class CatalogDetail implements OnInit, AfterViewInit, OnDestroy {
  private readonly destroy$ = new Subject<void>();
  private readonly installationContact = inject(InstallationContactService);

  viewState: DetalleViewState = 'LOADING';
  producto: CatalogoProducto | null = null;
  imagenRota = false;
  whatsappUrl = '';

  readonly formatMoney = formatMoney;
  readonly labelDisponibilidad = labelDisponibilidad;

  constructor(
    private route: ActivatedRoute,
    private catalogoService: CatalogoService
  ) {}

  ngOnInit(): void {
    subirPaginaAlInicio();
    this.route.paramMap
      .pipe(
        switchMap(params => {
          this.viewState = 'LOADING';
          this.producto = null;
          this.imagenRota = false;
          const id = Number(params.get('id'));
          return this.catalogoService.obtenerProducto(id);
        }),
        takeUntil(this.destroy$)
      )
      .subscribe({
        next: producto => {
          this.producto = producto;
          this.whatsappUrl = this.enlaceWhatsApp(producto);
          this.viewState = 'SUCCESS';
          subirPaginaAlInicio();
        },
        error: () => {
          this.producto = null;
          this.viewState = 'ERROR';
        }
      });
  }

  ngAfterViewInit(): void {
    subirPaginaAlInicio();
    setTimeout(() => subirPaginaAlInicio());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onImagenError(): void {
    this.imagenRota = true;
  }

  private enlaceWhatsApp(producto: CatalogoProducto): string {
    const numero = this.installationContact.present('whatsapp', '573172901206');
    const digits = numero ? digitsForWhatsApp(numero) : null;
    return digits ? enlaceWhatsAppProducto(producto, digits) : '';
  }

  get imagenDisponible(): boolean {
    return Boolean(resolverUrlMedia(this.producto?.imagenUrl)) && !this.imagenRota;
  }

  get urlImagen(): string | null {
    return resolverUrlMedia(this.producto?.imagenUrl);
  }
}
