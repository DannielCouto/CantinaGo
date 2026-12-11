import type { Role } from './api'

/** The roles the manager may give (SCRUM-1133); the administrator gives any role (US1.4). */
export const OPERATIONAL_ROLES: Role[] = ['STAFF', 'OPERATOR', 'TECHNICIAN', 'COURIER']
export const ALL_ROLES: Role[] = [...OPERATIONAL_ROLES, 'CUSTOMER', 'MANAGER', 'ADMIN']

export const ROLE_NAMES: Record<Role, string> = {
  STAFF: 'Ponto de venda',
  OPERATOR: 'Operação da frota',
  TECHNICIAN: 'Técnico',
  COURIER: 'Estafeta',
  CUSTOMER: 'Cliente',
  MANAGER: 'Gestão do serviço',
  ADMIN: 'Administração',
}
