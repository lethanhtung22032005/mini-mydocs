import { isAxiosError } from 'axios'
import { translate } from '../i18n/i18n'
import { serverText } from '../i18n/serverText'

export type ApiError = { code?: string; message?: string; details?: Record<string, string> }

export function apiError(error: unknown): ApiError {
  return (isAxiosError<ApiError>(error) && error.response?.data) || {}
}

export function errorMessage(error: unknown) {
  const { message } = apiError(error)
  return message ? serverText(message) : translate('Không kết nối được máy chủ, vui lòng thử lại.')
}

/** Lỗi của riêng một trường, nếu máy chủ có nói rõ. */
export function detailMessage(error: unknown, field: string) {
  const detail = apiError(error).details?.[field]
  return detail ? serverText(detail) : errorMessage(error)
}
