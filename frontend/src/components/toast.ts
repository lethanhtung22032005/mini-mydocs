import { createContext, useContext } from 'react'

export type Toast = (message: string, kind?: 'ok' | 'error') => void

export const ToastContext = createContext<Toast>(() => {})

export const useToast = () => useContext(ToastContext)
