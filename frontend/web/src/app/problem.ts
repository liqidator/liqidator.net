import { HttpErrorResponse } from '@angular/common/http';

/** The business error code of a problem details response, if it has one. */
export function problemCode(e: HttpErrorResponse): string | undefined {
  return (e.error as { code?: string } | null)?.code;
}
