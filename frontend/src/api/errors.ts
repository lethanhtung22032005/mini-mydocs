import { isAxiosError } from 'axios'

export type ApiError = { code?: string; message?: string; details?: Record<string, string> }

export function apiError(error: unknown): ApiError {
  return (isAxiosError<ApiError>(error) && error.response?.data) || {}
}

export const errorMessage = (error: unknown) =>
  apiError(error).message ?? 'Không kết nối được máy chủ, vui lòng thử lại.'
