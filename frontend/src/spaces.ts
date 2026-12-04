import type { Role } from './api'

/** What a user comes to do. Each space shows only its own functions, whatever other roles they have. */
export type Space = 'customer' | 'courier' | 'staff' | 'management'

export const SPACES: Record<Space, { name: string; action: string; description: string; roles: Role[] }> = {
  customer: {
    name: 'Cliente',
    action: 'Encomendar',
    description: 'Ver as ementas, pedir e acompanhar os teus pedidos.',
    roles: ['CUSTOMER'],
  },
  courier: {
    name: 'Estafeta',
    action: 'Fazer entregas',
    description: 'Aceitar pedidos, usar uma e-bike e ver os ganhos.',
    roles: ['COURIER'],
  },
  staff: {
    name: 'Ponto de venda',
    action: 'Gerir o ponto de venda',
    description: 'Preparar pedidos e marcar pratos esgotados.',
    roles: ['STAFF'],
  },
  management: {
    name: 'Gestão',
    action: 'Gerir o serviço',
    description: 'Frota, manutenção e regras de uso.',
    roles: ['MANAGER', 'OPERATOR', 'TECHNICIAN', 'ADMIN'],
  },
}

export function spacesOf(roles: Role[]): Space[] {
  return (Object.keys(SPACES) as Space[]).filter((s) => SPACES[s].roles.some((r) => roles.includes(r)))
}
