/** Bağlantı kurulamadı veya yarıda koptu. */
export class ConnectionError extends Error {}

/** Backend hata verdi, süre doldu veya cevap okunamadı. */
export class ServerError extends Error {}

/** Backend isteği, nedenini `code` ile söyleyerek reddetti. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  /** Alan adı → alanın altında gösterilecek mesaj. */
  readonly fieldErrors: Record<string, string>
  /** Cevabın tamamı; hatanın kendi alanları (ör. çakışan rezervasyonlar) buradan okunur. */
  readonly body: Record<string, unknown>

  constructor(status: number, code: string, fieldErrors: Record<string, string>, body: Record<string, unknown>) {
    super(code)
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
    this.body = body
  }
}

export type AppError = ConnectionError | ServerError | ApiError

/** Aranan kayıt yok veya bu kişiye görünmüyor. */
export function isNotFound(error: AppError): boolean {
  return error instanceof ApiError && error.code === 'NOT_FOUND'
}

/** Hatanın şeritte ve pencerede yazan kısa hâli; tanınmayan hata sunucu hatası gibi yazılır. */
export function shortErrorText(error: AppError): string {
  return error instanceof ConnectionError ? 'Bağlantı kurulamadı.' : 'Bir sorun oluştu.'
}
