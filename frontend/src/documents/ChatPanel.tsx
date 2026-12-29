import { Bot, FileText, SendHorizontal, Square } from 'lucide-react'
import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type FormEvent,
  type KeyboardEvent,
  type MouseEvent,
  type ReactNode,
} from 'react'
import Markdown from 'react-markdown'
import { Link } from 'react-router'
import { isAxiosError } from 'axios'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { postStream } from '../api/stream'
import { ErrorState, Loading } from '../components/states'
import { chosen, failed, partials, questions, stops, unsure } from './chatMemory'
import type { Chat, Citation, Message } from './chatTypes'
import { inFlight } from './inFlight'
import { SessionBar } from './SessionBar'
import type { SourceState } from './types'
import { translate, useT } from '../i18n/i18n'

const MAX = 1000
const RECHECK_MS = 2500
const asking = inFlight<Message>()
const listeners = new Map<number, (text: string) => void>()
/** Cách đáy không quá mức này thì coi là đang theo dõi câu trả lời, chữ mới đến thì cuộn theo. */
const NEAR_END = 40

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

/** Ảnh và liên kết trong câu trả lời có thể do tài liệu cài vào để gửi dữ liệu ra ngoài: không hiển thị. */
const SAFE = { disallowedElements: ['img', 'a'], unwrapDisallowed: true }

type Props = {
  onPage?: (page: number, excerpt?: string) => void
  /** Chiếm hết chiều cao khung chứa: tin nhắn cuộn bên trong, ô nhập nằm ở đáy (trang AI Chat). */
  fill?: boolean
  /** Số tin nhắn đổi (vừa hỏi xong): nơi gọi đọc lại tên phiên. */
  onMessages?: (count: number) => void
} & ({ documentId: number; sessionId?: never } | { sessionId: number; documentId?: never })

export function ChatPanel(props: Props) {
  const t = useT()
  const { onPage, fill = false, onMessages } = props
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
  const [answered, setAnswered] = useState(false) // cho trình đọc màn hình
  const end = useRef<HTMLDivElement>(null)
  const box = useRef<HTMLTextAreaElement>(null)
  const following = useRef(true)
  const draft = useRef('')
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
          setAnswered(true)
        },
        () => {
          // Bấm Dừng khi đang gõ câu khác: ô nhập không nhận lại được nên để ở nút Gửi lại
          if (alive.current && unsure.has(documentId) && !failed.has(documentId) && draft.current.trim()) {
            failed.set(documentId, {
              question: asked,
              message: translate('Đã dừng câu “{question}”.', { question: asked }),
            })
          }
          setFailure(failed.get(documentId))
          setQuestion((draft) => (draft.trim() ? draft : asked)) // trả lại câu hỏi, không đè câu đang gõ dở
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
    draft.current = question
  }, [question])

  useEffect(() => {
    if (following.current) end.current?.scrollIntoView?.({ block: 'nearest' })
  }, [chat?.sessionId, chat?.messages.length, waiting, partial])

  const count = chat?.messages.length
  useEffect(() => {
    if (count !== undefined) onMessages?.(count)
  }, [count, onMessages])

  const text = question.trim()
  const canSend = Boolean(text) && question.length <= MAX && waiting === undefined && !switching

  function ask(asked: string) {
    if (!chat || waiting !== undefined || switching) return
    failed.delete(documentId)
    unsure.delete(documentId)
    const after = Math.max(0, ...chat.messages.map((m) => m.messageId))
    following.current = true
    setAnswered(false)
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
          if (stops.get(documentId) !== stop) throw e // đã đăng xuất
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
    following.current = true // phiên mới mở ở tin mới nhất
  }

  function send(event: FormEvent | KeyboardEvent) {
    event.preventDefault()
    if (canSend) ask(text)
  }

  /** Nút Gửi và Dừng thay nhau nên focus sẽ rơi mất; bấm bằng bàn phím (detail 0) thì đưa về ô nhập. */
  function refocus(event: MouseEvent) {
    if (event.detail === 0) box.current?.focus()
  }

  function keyDown(event: KeyboardEvent) {
    // Đang gõ tiếng Việt bằng bộ gõ thì Enter chỉ là chọn chữ
    if (event.key === 'Enter' && event.repeat && !event.shiftKey) return event.preventDefault() // giữ phím: không gửi thêm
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
    <div className={`text-sm ${fill ? 'flex h-full min-h-0 flex-col' : 'space-y-3'}`}>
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
      <p aria-live="polite" className="sr-only">
        {answered && t('Đã có câu trả lời.')}
      </p>
      <div
        role="log"
        aria-label={t('Nội dung hỏi đáp')}
        aria-live="off" // chữ đến từng mẩu, đọc theo thì rối; có câu báo riêng khi xong
        onScroll={({ currentTarget: log }) => {
          following.current = log.scrollHeight - log.scrollTop - log.clientHeight <= NEAR_END
        }}
        className={`space-y-4 overflow-y-auto ${fill ? 'min-h-0 flex-1 px-4 py-5 lg:px-6' : 'max-h-[55vh] py-1'}`}
      >
        {chat.messages.length === 0 && waiting === undefined && (
          <p className={`text-slate-500 ${fill ? 'py-16 text-center' : ''}`}>
            {single
              ? t('Hãy đặt câu hỏi về nội dung tài liệu này.')
              : t('Hãy đặt câu hỏi về nội dung tài liệu trong phạm vi của phiên.')}
          </p>
        )}
        {chat.messages.map((m) =>
          m.role === 'USER' ? (
            <Question key={m.messageId} text={m.answer} />
          ) : (
            <Reply
              key={m.messageId}
              sources={
                m.citations.length > 0 && <Sources citations={m.citations} documentId={documentId} onPage={onPage} />
              }
            >
              <Answer text={m.answer} />
            </Reply>
          ),
        )}
        {waiting !== undefined && (
          <>
            <Question text={waiting} />
            {partial ? (
              <Reply>
                <Answer text={partial} />
              </Reply>
            ) : (
              <Loading label={t('Đang trả lời…')} />
            )}
          </>
        )}
        <div ref={end} />
      </div>
      {failure && (
        <div className={`notice-error flex flex-wrap items-center justify-between gap-2 ${fill ? 'mx-4 mb-0' : ''}`}>
          <span>{failure.message}</span>
          <button
            type="button"
            className="cursor-pointer font-medium underline disabled:opacity-50"
            disabled={switching}
            onClick={(e) => {
              ask(failure.question)
              refocus(e)
            }}
          >
            {t('Gửi lại')}
          </button>
        </div>
      )}
      <form onSubmit={send} className={fill ? 'border-t border-slate-200 p-3 lg:p-4' : ''}>
        <div className="rounded-xl border border-slate-300 bg-surface focus-within:border-primary focus-within:ring-2 focus-within:ring-indigo-100">
          <textarea
            ref={box}
            aria-label={t('Câu hỏi')}
            rows={2}
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            onKeyDown={keyDown}
            placeholder={t('Đặt câu hỏi về tài liệu… (Enter để gửi, Shift+Enter xuống dòng)')}
            className="block max-h-48 w-full resize-none rounded-xl px-3 pt-2.5 focus:outline-none"
          />
          <div className="flex items-center gap-3 px-3 pb-2">
            <span className={`text-xs tabular-nums ${question.length > MAX ? 'text-red-700' : 'text-slate-500'}`}>
              {question.length}/{MAX}
            </span>
            <span className="hidden min-w-0 flex-1 truncate text-xs text-slate-500 sm:block">
              {t('AI có thể sai, hãy kiểm tra nguồn.')}
            </span>
            <span className="ml-auto">
              {waiting === undefined ? (
                <button
                  type="submit"
                  aria-label={t('Gửi')}
                  disabled={!canSend}
                  className="btn-primary gap-1.5 px-3 py-1.5 text-sm disabled:cursor-not-allowed"
                  // cú bấm thứ hai của một lần bấm đúp vào Dừng rơi vào đây
                  onClick={(e) => {
                    if (e.detail > 1) e.preventDefault()
                    refocus(e)
                  }}
                >
                  {t('Gửi')}
                  <SendHorizontal className="size-4" aria-hidden />
                </button>
              ) : (
                // key khác để bấm đúp vào Gửi không trúng ngay nút Dừng
                <button
                  key="stop"
                  type="button"
                  aria-label={t('Dừng')}
                  className="btn-secondary gap-1.5 px-3 py-1.5 text-sm"
                  onClick={(e) => {
                    if (e.detail < 2) stops.get(documentId)?.abort()
                    refocus(e)
                  }}
                >
                  <Square className="size-3.5" aria-hidden />
                  {t('Dừng')}
                </button>
              )}
            </span>
          </div>
        </div>
        {question.length > MAX && (
          <p className="mt-1 text-red-700">
            {t('{n}/{max} ký tự, hãy rút ngắn câu hỏi.', { n: question.length, max: MAX })}
          </p>
        )}
      </form>
    </div>
  )
}

function Question({ text }: { text: string }) {
  return (
    <div className="flex justify-end">
      <p className="max-w-[85%] rounded-2xl rounded-br-md bg-chat px-4 py-2.5 break-words whitespace-pre-wrap text-on-chat">
        {text}
      </p>
    </div>
  )
}

function Reply({ children, sources }: { children: ReactNode; sources?: ReactNode }) {
  return (
    <div className="flex gap-2.5">
      <span className="mt-1 grid size-7 shrink-0 place-items-center rounded-lg bg-chat-soft text-chat">
        <Bot className="size-4" aria-hidden />
      </span>
      <div className="min-w-0 flex-1">
        <div className="w-fit max-w-full rounded-2xl rounded-tl-md border border-slate-200 bg-slate-50 px-4 py-3 leading-relaxed">
          {children}
        </div>
        {sources}
      </div>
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

/** Nguồn dạng chip; đoạn trích hiện khi rê chuột, hoặc mở bằng nút (chạm, bàn phím, trình đọc màn hình). */
function Sources({
  citations,
  documentId,
  onPage,
}: {
  citations: Citation[]
  documentId: number
  onPage?: (page: number, excerpt?: string) => void
}) {
  const t = useT()
  const [open, setOpen] = useState(false)
  return (
    <div className="mt-2">
      <ul aria-label={t('Nguồn')} className="flex flex-wrap gap-1.5">
        {citations.map((c) => (
          <Source key={c.sourceNo} citation={c} onPage={c.documentId === documentId ? onPage : undefined} />
        ))}
      </ul>
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        className="mt-1.5 cursor-pointer text-xs font-medium text-slate-500 hover:text-link"
      >
        {open ? t('Ẩn đoạn trích') : t('Xem đoạn trích')}
      </button>
      {open && (
        <ol className="mt-1 space-y-1.5 text-xs text-slate-600">
          {citations.map((c) => (
            <li key={c.sourceNo} className="border-l-2 border-indigo-200 pl-2">
              <span className="font-medium text-link">{`[${c.sourceNo}] ${t('{title} – trang {page}', { title: c.documentTitle, page: c.page })}`}</span>
              <p className="line-clamp-3">{c.excerpt}</p>
            </li>
          ))}
        </ol>
      )}
    </div>
  )
}

function Source({ citation, onPage }: { citation: Citation; onPage?: (page: number, excerpt?: string) => void }) {
  const t = useT()
  const { sourceNo, documentId, documentTitle, page, excerpt } = citation
  const label = `[${sourceNo}] ${t('{title} – trang {page}', { title: documentTitle, page })}`
  const style =
    'inline-flex max-w-full cursor-pointer items-center gap-1 rounded-full border border-slate-200 bg-surface px-2.5 py-1 text-xs font-medium text-slate-700 hover:border-indigo-300 hover:text-link'
  const content = (
    <>
      <span className="text-link">[{sourceNo}]</span>
      <FileText className="size-3.5 shrink-0 text-slate-400" aria-hidden />
      <span className="truncate">{t('{title} · tr. {page}', { title: documentTitle, page })}</span>
    </>
  )

  // Đoạn trích hiện khi rê chuột (FR-CHAT-08); bấm thì mở đúng trang
  return (
    <li className="max-w-full" title={excerpt}>
      {onPage ? (
        <button type="button" aria-label={label} className={style} onClick={() => onPage(page, excerpt)}>
          {content}
        </button>
      ) : (
        <Link
          to={`/documents/${documentId}?page=${page}`}
          state={{ excerpt } satisfies SourceState}
          aria-label={label}
          className={style}
        >
          {content}
        </Link>
      )}
    </li>
  )
}
