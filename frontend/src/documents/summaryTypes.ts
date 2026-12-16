export type Summary = {
  overview: string
  keyPoints: { point: string; pages: number[]; answer?: string }[]
  keywords: string[]
  createdAt: string
}
