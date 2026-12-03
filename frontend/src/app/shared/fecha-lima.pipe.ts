import { Pipe, PipeTransform } from '@angular/core';
import { formatDate } from '@angular/common';

/** Las fechas de negocio sin offset vienen del servidor en America/Lima. */
@Pipe({ name: 'fechaLima', standalone: true })
export class FechaLimaPipe implements PipeTransform {
  transform(value: string | null | undefined, formato = 'dd/MM/yyyy HH:mm'): string {
    if (!value) return '—';
    const fecha = /(?:Z|[+-]\d{2}:\d{2})$/.test(value) ? value : `${value}-05:00`;
    return formatDate(fecha, formato, 'en-US', '-0500');
  }
}
