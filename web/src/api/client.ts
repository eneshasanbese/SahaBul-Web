import { ApiError, ConnectionError, ServerError } from './errors'

/** Render'da uyuyan backend'in açılması uzun sürdüğü için cevap 3 dakika beklenir. */
const TIMEOUT_MS = 3 * 60 * 1000

export type Query = Record<string, string | number | null | undefined>

let token: string | null = null
let onExpired: (token: string) => void = () => {}

/** Sonraki isteklerde gönderilecek oturum anahtarı. */
export function setToken(value: string | null) {
  token = value
}

/** Anahtar gönderilen bir istek 401 alınca çağrılır. */
export function setExpiredHandler(handler: (token: string) => void) {
  onExpired = handler
}

/** Backend'e JSON istekleri, `FormData` verilirse dosya gönderir. Başarısız istek yalnız `AppError` türlerinden birini fırlatır. */
export const api = {
  get: <T>(path: string, query?: Query) => send<T>('GET', path + toQueryString(query)),
  post: <T = void>(path: string, body?: unknown) => send<T>('POST', path, body),
  put: <T = void>(path: string, body?: unknown) => send<T>('PUT', path, body),
  delete: <T = void>(path: string) => send<T>('DELETE', path),
}

async function send<T>(method: string, path: string, body?: unknown): Promise<T> {
  const sentToken = token
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (sentToken !== null) headers.Authorization = `Bearer ${sentToken}`
  // Dosyanın başlığını tarayıcı yazar
  const isFile = body instanceof FormData
  if (body !== undefined && !isFile) headers['Content-Type'] = 'application/json'

  let status: number
  let text: string
  try {
    const response = await fetch(path, {
      method,
      headers,
      body: body === undefined || isFile ? body : JSON.stringify(body),
      signal: AbortSignal.timeout(TIMEOUT_MS),
    })
    status = response.status
    text = await response.text()
  } catch (error) {
    if (error instanceof DOMException && error.name === 'TimeoutError') throw new ServerError()
    throw new ConnectionError()
  }

  if (status >= 200 && status < 300) return readJson(text) as T
  const error = toError(status, readJson(text))
  if (sentToken !== null && status === 401 && error instanceof ApiError) onExpired(sentToken)
  throw error
}

/** Gövdesiz cevap `null` olur. Uyanan backend JSON yerine HTML bekleme sayfası döndürebilir. */
function readJson(text: string): unknown {
  if (text === '') return null
  try {
    return JSON.parse(text)
  } catch {
    throw new ServerError()
  }
}

function toError(status: number, body: unknown): ApiError | ServerError {
  if (status >= 500 || !isObject(body) || typeof body.code !== 'string') return new ServerError()
  const fieldErrors: Record<string, string> = {}
  if (Array.isArray(body.fieldErrors)) {
    for (const row of body.fieldErrors) {
      if (isObject(row)) fieldErrors[String(row.field)] = String(row.message)
    }
  }
  return new ApiError(status, body.code, fieldErrors, body)
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

/** Boş değerler adrese yazılmaz. */
export function toQueryString(query: Query = {}): string {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(query)) {
    if (value !== null && value !== undefined && value !== '') params.set(name, String(value))
  }
  return params.size === 0 ? '' : `?${params}`
}
