export type Citation = { sourceNo: number; documentId: number; documentTitle: string; page: number; excerpt: string }
export type Message = { messageId: number; role: 'USER' | 'ASSISTANT'; answer: string; citations: Citation[] }
export type Chat = { sessionId: number; messages: Message[] }
