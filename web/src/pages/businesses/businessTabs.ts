import type { BusinessStatus } from '../../api/businesses'

export type BusinessTab = 'pending' | 'approved' | 'rejected'

export const tabs: { value: BusinessTab; label: string }[] = [
  { value: 'pending', label: 'Bekleyen' },
  { value: 'approved', label: 'Onaylı' },
  { value: 'rejected', label: 'Reddedilen' },
]

export const statusOf: Record<BusinessTab, BusinessStatus> = {
  pending: 'PENDING',
  approved: 'APPROVED',
  rejected: 'REJECTED',
}

/** Adresteki sekme; yazmıyorsa veya tanınmıyorsa Bekleyen. */
export function readTab(params: URLSearchParams): BusinessTab {
  return tabs.find(({ value }) => value === params.get('tab'))?.value ?? 'pending'
}
