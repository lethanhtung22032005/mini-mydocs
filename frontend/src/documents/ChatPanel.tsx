import { SendHorizontal, Square } from 'lucide-react'
import { useCallback, useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import Markdown from 'react-markdown'
import { Link } from 'react-router'
import { isAxiosError } from 'axios'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { postStream } from '../api/stream'
import { ErrorState, Loading } from '../components/states'
import { chosen } from './chatMemory'
import type { Chat, Citation, Message } from './chatTypes'
import { inFlight } from './inFlight'
import { SessionBar } from './SessionBar'

const MAX = 1000
const RECHECK_MS = 2500
const asking = inFlight<Message>()
const questions = new Map<number, string>() // câu đang chờ trả lời, theo tài liệu
// Phần trả lời đã nhận, nút dừng và nơi đang nghe: cũng nằm ngoài component
const partials = new Map<number, string>()
const stops = new Map<number, AbortController>()
const listeners = new Map<number, (text: string) => void>()
// Dừng hoặc đứt dòng: máy chủ có thể đã lưu. Giữ câu hỏi và mã tin nhắn mới nhất lúc gửi để đối chiếu
const unsure = new Map<number, { question: string; after: number }>()

/** Phiên đang xem; chưa chọn hoặc phiên đã bị xóa thì lấy phiên dùng gần nhất. */
async function loadChat(documentId: number): Promise<Chat> {
  // khóa âm là phiên nhiều tài liệu hoặc danh mục
  if (documentId < 0) return (await api.get<Chat>(`/chat/sessions/${-documentId}`)).data
  const id = chosen.get(documentId)
  if (id !== undefined) {
    try {
      return (await api.get<Chat>(`/chat/sessions/${id}`)).data
    } catch (error) {
      if (!isAxiosError(error) || error.response?.status !== 404) throw error
      chosen.delete(documentId)
    }
  }
  return (await api.get<Chat>(`/documents/${documentId}/chat`)).data
}

/** Lịch sử đã có câu hỏi vừa bị dừng hay lỗi (lưu sau lúc gửi) thì không còn gì để gửi lại. */
function wasSaved(documentId: number, chat: Chat) {
  const pending = unsure.get(documentId)
  const found = chat.messages.some(
    (m) => m.role === 'USER' && m.messageId > (pending?.after ?? Infinity) && m.answer === pending?.question,
  )
  if (found) {
    unsure.delete(documentId)
    failed.delete(documentId)
  }
  return found ? pending!.question : undefined
}
// Câu bị lỗi, giữ ngoài component để rời trang rồi quay lại vẫn còn
const failed = new Map<number, { question: string; message: string }>()

/** Ảnh và liên kết trong câu trả lời có thể do tài liệu cài vào để gửi dữ liệu ra ngoài: không hiển thị. */
const SAFE = { disallowedElements: ['img', 'a'], unwrapDisallowed: true }
const bubble = 'ml-8 rounded-lg bg-indigo-600 px-3 py-2 whitespace-pre-wrap text-white'

type Props = { onPage?: (page: number, excerpt?: string) => void } & (
  { documentId: number; sessionId?: never } | { sessionId: number; documentId?: never }
)

export function ChatPanel(props: Props) {
  const { onPage } = props
  const single = props.documentId !== undefined
  // khóa của mọi trạng thái giữ ngoài component: mã tài liệu, hoặc số âm của mã phiên nhiều tài liệu
  const documentId = props.documentId ?? -props.sessionId
  const [chat, setChat] = useState<Chat>()
  const [loadError, setLoadError] = useState('')
  const [version, setVersion] = useState(0)
  const [question, setQuestion] = useState(() => failed.get(documentId)?.question ?? '')
  const [waiting, setWaiting] = useState(() => (asking.get(documentId) ? questions.get(documentId) : undefined))
  const [failure, setFailure] = useState(() => failed.get(documentId))
  const [partial, setPartial] = useState(() => partials.get(documentId) ?? '')
  const end = useRef<HTMLDivElement>(null)
  const alive = useRef(true)
  const [switching, setSwitching] = useState(false)
  const removed = useRef(new Set<number>()) // phiên vừa xóa: lần đọc về muộn không được dựng lại

  /** Nhận lịch sử mới đọc; câu đang treo đã nằm trong đó thì bỏ báo lỗi và ô nhập. */
  const adopt = useCallback(
    (data: Chat) => {
      // Đã rời trang thì để nguyên cho lần mở sau đối chiếu
      if (!alive.current || removed.current.has(data.sessionId)) return
      // lần đọc lại về muộn của phiên đã chuyển đi thì bỏ
      if ((chosen.get(documentId) ?? data.sessionId) !== data.sessionId) return
      chosen.set(documentId, data.sessionId)
      const saved = wasSaved(documentId, data)
      if (saved !== undefined) {
        setFailure(undefined)
        setQuestion((draft) => (draft.trim() === saved ? '' : draft))
      }
      setChat(data)
    },
    [documentId],
  )

  useEffect(() => {
    let current = true
    loadChat(documentId).then(
      (data) => current && adopt(data),
      (e: unknown) => current && setLoadError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [documentId, version, adopt])

  // Đọc lại ngay và thêm một lần sau đó, phòng máy chủ lưu chậm hơn
  const timer = useRef<number>(undefined)
  const recheck = useCallback(() => {
    if (!alive.current) return
    const read = () =>
      loadChat(documentId).then(
        adopt,
        () => {}, // không đọc được thì giữ nguyên, người dùng vẫn gửi lại được
      )
    void read()
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => unsure.has(documentId) && void read(), RECHECK_MS)
  }, [documentId, adopt])
  useEffect(() => {
    alive.current = true
    return () => {
      alive.current = false
      window.clearTimeout(timer.current)
    }
  }, [])

  // Trả lời xong thì đọc lại lịch sử: cả câu hỏi lẫn câu trả lời đã được máy chủ lưu
  const follow = useCallback(
    (request: Promise<Message>, asked: string) => {
      request.then(
        (reply) => {
          setChat((c) => {
            if (!c || c.messages.some((m) => m.messageId === reply.messageId)) return c
            const mine: Message = { messageId: -reply.messageId, role: 'USER', answer: asked, citations: [] }
            return { ...c, messages: [...c.messages, mine, reply] }
          })
          setWaiting(undefined)
        },
        () => {
          setFailure(failed.get(documentId))
          setQuestion((draft) => draft || asked) // trả lại câu hỏi, không đè câu đang gõ dở
          setWaiting(undefined)
          recheck()
        },
      )
    },
    [documentId, recheck],
  )

  useEffect(() => {
    listeners.set(documentId, setPartial)
    return () => {
      listeners.delete(documentId)
    }
  }, [documentId])

  useEffect(() => {
    const running = asking.get(documentId)
    if (running) follow(running, questions.get(documentId) ?? '')
  }, [documentId, follow])

  useEffect(() => {
    end.current?.scrollIntoView?.({ block: 'nearest' })
  }, [chat?.messages.length, waiting, partial])

  const text = question.trim()
  const canSend = Boolean(text) && question.length <= MAX && waiting === undefined && !switching

  function ask(asked: string) {
    if (!chat || waiting !== undefined || switching) return
    failed.delete(documentId)
    unsure.delete(documentId)
    const after = Math.max(0, ...chat.messages.map((m) => m.messageId))
    setFailure(undefined)
    setQuestion((draft) => (draft.trim() === asked ? '' : draft))
    setWaiting(asked)
    questions.set(documentId, asked)
    const url = `/chat/sessions/${chat.sessionId}/messages/stream`
    const stop = new AbortController()
    stops.set(documentId, stop)
    const show = (text: string) => {
      partials.set(documentId, text)
      listeners.get(documentId)?.(text)
    }
    show('')
    let received = ''
    const request = asking.start(documentId, () =>
      postStream<Message>(url, { question: asked }, stop.signal, (delta) => show((received += delta)))
        .catch((e: unknown) => {
          // tự bấm Dừng thì không phải lỗi
          if (!stop.signal.aborted) failed.set(documentId, { question: asked, message: errorMessage(e) })
          unsure.set(documentId, { question: asked, after })
          throw e
        })
        .finally(() => show('')),
    )
    follow(request, asked)
  }

  /** Câu lỗi và lần đối chiếu thuộc về phiên cũ: bỏ khi chuyển phiên. */
  function forget() {
    failed.delete(documentId)
    unsure.delete(documentId)
    setFailure(undefined)
  }

  function send(event: FormEvent | KeyboardEvent) {
    event.preventDefault()
    if (canSend) ask(text)
  }

  function keyDown(event: KeyboardEvent) {
    // Đang gõ tiếng Việt bằng bộ gõ thì Enter chỉ là chọn chữ
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) send(event)
  }

  if (loadError) {
    return (
      <ErrorState
        message={loadError}
        onRetry={() => {
          setLoadError('')
          setVersion((v) => v + 1)
        }}
      />
    )
  }
  if (!chat) return <Loading />

  return (
    <div className="space-y-3 text-sm">
      {single && (
        <SessionBar
          documentId={documentId}
          sessionId={chat.sessionId}
          messageCount={chat.messages.length}
          disabled={waiting !== undefined}
          onBusy={setSwitching}
          onOpen={(opened) => {
            if (!alive.current) return
            forget()
            chosen.set(documentId, opened.sessionId)
            setChat(opened)
          }}
          onRemoved={() => {
            if (!alive.current) return
            removed.current.add(chat.sessionId)
            forget()
            chosen.delete(documentId)
            setChat(undefined)
            setVersion((v) => v + 1)
          }}
        />
      )}
      <div className="max-h-[55vh] space-y-3 overflow-y-auto">
        {chat.messages.length === 0 && waiting === undefined && (
          <p className="text-slate-500">
            Hãy đặt câu hỏi về nội dung {single ? 'tài liệu này' : 'các tài liệu trong phạm vi'}.
          </p>
        )}
        {chat.messages.map((m) =>
          m.role === 'USER' ? (
            <p key={m.messageId} className={bubble}>
              {m.answer}
            </p>
          ) : (
            <div key={m.messageId} className="rounded-lg bg-slate-100 px-3 py-2">
              <Answer text={m.answer} />
              {m.citations.map((c) => (
                <Source key={c.sourceNo} citation={c} onPage={c.documentId === documentId ? onPage : undefined} />
              ))}
            </div>
          ),
        )}
        {waiting !== undefined && (
          <>
            <p className={bubble}>{waiting}</p>
            {partial ? (
              <div className="rounded-lg bg-slate-100 px-3 py-2">
                <Answer text={partial} />
              </div>
            ) : (
              <Loading label="Đang trả lời…" />
            )}
          </>
        )}
        <div ref={end} />
      </div>
      {failure && (
        <div className="notice-error flex flex-wrap items-center justify-between gap-2">
          <span>{failure.message}</span>
          <button
            type="button"
            className="cursor-pointer font-medium underline disabled:opacity-50"
            disabled={switching}
            onClick={() => ask(failure.question)}
          >
            Gửi lại
          </button>
        </div>
      )}
      <form onSubmit={send} className="flex items-end gap-2">
        <textarea
          aria-label="Câu hỏi"
          rows={2}
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          onKeyDown={keyDown}
          placeholder="Hỏi về tài liệu (Enter để gửi)"
          className="min-w-0 flex-1 resize-y rounded-lg border border-slate-300 px-3 py-2"
        />
        {waiting === undefined ? (
          <button
            type="submit"
            aria-label="Gửi"
            disabled={!canSend}
            className="btn-primary"
            // cú bấm thứ hai của một lần bấm đúp vào Dừng rơi vào đây
            onClick={(e) => e.detail > 1 && e.preventDefault()}
          >
            <SendHorizontal className="size-4" aria-hidden />
          </button>
        ) : (
          // key khác để bấm đúp vào Gửi không trúng ngay nút Dừng
          <button
            key="stop"
            type="button"
            aria-label="Dừng"
            className="btn-primary"
            onClick={(e) => e.detail < 2 && stops.get(documentId)?.abort()}
          >
            <Square className="size-4" aria-hidden />
          </button>
        )}
      </form>
      {question.length > MAX && (
        <p className="text-red-700">{`${question.length}/${MAX} ký tự, hãy rút ngắn câu hỏi.`}</p>
      )}
    </div>
  )
}

function Answer({ text }: { text: string }) {
  return (
    <div className="space-y-2 break-words [&_ol]:list-decimal [&_ol]:pl-5 [&_ul]:list-disc [&_ul]:pl-5">
      <Markdown {...SAFE}>{text}</Markdown>
    </div>
  )
}

function Source({ citation, onPage }: { citation: Citation; onPage?: (page: number, excerpt?: string) => void }) {
  const { sourceNo, documentId, documentTitle, page, excerpt } = citation
  const label = `[${sourceNo}] ${documentTitle} – trang ${page}`
  const style = 'cursor-pointer text-left font-medium text-primary hover:underline'

  return (
    <div className="mt-2 border-l-2 border-indigo-200 pl-2 text-xs" title={excerpt}>
      {onPage ? (
        <button type="button" className={style} onClick={() => onPage(page, excerpt)}>
          {label}
        </button>
      ) : (
        <Link to={`/documents/${documentId}?page=${page}`} className={style}>
          {label}
        </Link>
      )}
      <p className="line-clamp-2 text-slate-500">{excerpt}</p>
    </div>
  )
}
