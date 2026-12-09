import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, inject, input, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { API_URL } from '../../core/api';
import { endpointPendiente, mensajeApi } from '../../core/error-api';
import { Modal } from '../../shared/modal/modal';

@Component({
  selector: 'app-ticket-orden',
  imports: [Modal],
  template: `
    <button class="btn btn-sm btn-outline-secondary" type="button" (click)="mostrar()">Ver ticket</button>
    <app-modal [abierto]="abierto" titulo="Ticket interno" (cerrar)="cerrar()">
      @if (cargando) { <p role="status">Cargando ticket…</p> }
      @if (error) { <p class="alert alert-danger" role="alert">{{ error }}</p> }
      @if (documento) {
        <p>Sandbox / demostración — ticket interno, no comprobante tributario</p>
        <iframe #vista [srcdoc]="documento" title="Vista previa del ticket" sandbox="allow-same-origin allow-modals"
          referrerpolicy="no-referrer" style="width:100%; min-height:40vh; border:0"
          (load)="vistaLista = true"></iframe>
        <button type="button" class="btn btn-primary" [disabled]="!vistaLista" (click)="imprimir()">Imprimir ticket</button>
      }
    </app-modal>
  `,
})
export class TicketOrden {
  readonly ventaId = input.required<number>();
  private readonly http = inject(HttpClient);
  private readonly sanitizador = inject(DomSanitizer);
  private readonly destroyRef = inject(DestroyRef);
  private readonly vista = viewChild<ElementRef<HTMLIFrameElement>>('vista');
  documento: SafeHtml | null = null;
  abierto = false;
  vistaLista = false;
  cargando = false;
  error = '';

  mostrar(): void {
    this.abierto = true;
    if (this.cargando || this.documento) return;
    this.cargando = true;
    this.error = '';
    this.http.get(`${API_URL}/empleado/ventas/${this.ventaId()}/ticket/imprimir`, { responseType: 'text' })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: html => {
          this.cargando = false;
          if (!this.abierto) return;
          const politica = '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; style-src \'unsafe-inline\'; img-src data:; base-uri \'none\'; form-action \'none\'">';
          const contenido = html.replace(/^\s*<!doctype html>/i, '');
          // El iframe aplica esta política y el sandbox bloquea la ejecución de scripts.
          this.documento = this.sanitizador.bypassSecurityTrustHtml(`<!doctype html>${politica}${contenido}`);
        },
        error: error => {
          this.cargando = false;
          this.error = endpointPendiente(error) ? 'No hay un ticket disponible para esta venta.'
            : mensajeApi(error, 'No se pudo abrir el ticket.');
        },
      });
  }

  imprimir(): void {
    if (this.vistaLista) this.vista()?.nativeElement.contentWindow?.print();
  }

  cerrar(): void {
    this.abierto = false;
    this.vistaLista = false;
    this.documento = null;
  }
}
