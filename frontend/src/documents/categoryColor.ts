import type { CSSProperties } from 'react'

/** Đi kèm class `bg-category` hoặc `text-category`. */
export const categoryColor = (color: string) => ({ '--category': color }) as CSSProperties
