import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Informations publiques exposées par GET /api/v1/application. */
export interface InformationsApplication {
  readonly nom: string;
  readonly version: string;
  readonly donneesFictives: boolean;
}

@Injectable({ providedIn: 'root' })
export class InformationsApplicationService {
  private readonly http = inject(HttpClient);

  lire(): Observable<InformationsApplication> {
    return this.http.get<InformationsApplication>('/api/v1/application');
  }
}
