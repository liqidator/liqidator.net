import { NavigationBehaviorOptions, Router } from '@angular/router';

/** The action response of the BFF (ARCHITECTURE-014). */
export interface Navigation {
  page: string;
  params?: Record<string, string>;
}
export interface ActionResponse {
  status: 'COMPLETED' | 'ACCEPTED';
  refresh: 'NONE' | 'PAGE' | 'FRAGMENT';
  navigation?: Navigation;
}

/** The only place that knows which route shows a logical page. */
const PAGE_ROUTES = new Map<string, (params: Record<string, string>) => string[]>([
  ['user-management', () => ['/']],
  ['user-detail', (params) => ['/users', params['userId']]],
]);

/** Goes to the page the BFF names. False if there is none or this app does not know it. */
export function navigateTo(router: Router, navigation: Navigation | undefined, ...options: NavigationBehaviorOptions[]): boolean {
  const route = navigation && PAGE_ROUTES.get(navigation.page);
  if (!route) return false;
  router.navigate(route(navigation.params ?? {}), ...options);
  return true;
}
