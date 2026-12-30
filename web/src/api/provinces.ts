import { api } from './client'

export interface District {
  id: number
  name: string
}

export interface Province {
  id: number
  name: string
  districts: District[]
}

let provinces: Promise<Province[]> | null = null

/** 81 il ve ilçeleri. Değişmedikleri için bir kez istenir; istek başarısızsa sonraki çağrı yeniden dener. */
export function loadProvinces(): Promise<Province[]> {
  provinces ??= api.get<Province[]>('/api/provinces').catch((error: unknown) => {
    provinces = null
    throw error
  })
  return provinces
}
