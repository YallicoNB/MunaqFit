import { HttpErrorResponse } from '@angular/common/http';

export function mensajeApi(error: unknown, alternativa: string): string {
  if (!(error instanceof HttpErrorResponse)) return alternativa;
  let cuerpo: unknown = error.error;
  if (typeof cuerpo === 'string' && cuerpo.trimStart().startsWith('{')) {
    try { cuerpo = JSON.parse(cuerpo); } catch { return alternativa; }
  }
  if (typeof cuerpo === 'string' && cuerpo.trim() && !cuerpo.trimStart().startsWith('<')) {
    return cuerpo;
  }
  if (cuerpo && typeof cuerpo === 'object' && 'message' in cuerpo &&
    typeof cuerpo.message === 'string' && cuerpo.message.trim()) {
    return cuerpo.message;
  }
  return alternativa;
}

export function endpointPendiente(error: unknown): boolean {
  return error instanceof HttpErrorResponse && [404, 405, 501].includes(error.status);
}
