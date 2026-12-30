import { ArrowLeft, FileText, Library, Pencil, Trash2 } from 'lucide-react'
import { isAxiosError } from 'axios'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Dialog } from '../components/Dialog'
import { Field } from '../components/Field'
import { Empty, ErrorState, Loading } from '../components/states'
import { ChatPanel } from '../documents/ChatPanel'
import { scopeLabel, type SessionInfo } from '../documents/chatSessions'
import type { Chat } from '../documents/chatTypes'
import { NewChat } from '../documents/NewChat'
import { SessionList } from '../documents/SessionList'
import type { Doc, DocPage } from '../documents/types'
import { useT } from '../i18n/i18n'

const icon =
  'grid size-9 shrink-0 cursor-pointer place-items-center rounded-lg border border-slate-200 text-slate-500 hover:bg-slate-50 hover:text-slate-900'

export default function ChatPage() {
  const t = useT()
  const [docs, setDocs] = useState<Doc[]>()
  const [readyTotal, setReadyTotal] = useState(0)
  const [sessions, setSessions] = useState<SessionInfo[]>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)
  const [listVersion, setListVersion] = useState(0)
  const [action, setAction] = useState<'rename' | 'delete'>()
  const [title, setTitle] = useState('')
  const [actionError, setActionError] = useState('')
  const [notice, setNotice] = useState('')
  const [params, setParams] = useSearchParams()

  useEffect(() => {
    let current = true
    api.get<DocPage>('/documents', { params: { status: 'READY', size: 100 } }).then(
      ({ data }) => {
        if (!current) return
        setDocs(data.items)
        setReadyTotal(data.totalItems)
      },
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  const loaded = useRef(false)
  useEffect(() => {
    let current = true
    api.get<SessionInfo[]>('/chat/sessions').then(
      ({ data }) => {
        if (!current) return
        loaded.current = true
        setSessions(data)
      },
      // Đọc lại (sau mỗi câu trả lời) lỗi thì giữ danh sách cũ, không thay cả trang đang chat
      (e: unknown) => current && !loaded.current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version, listVersion])

  const refresh = useCallback(() => setListVersion((v) => v + 1), [])
  const choose = useCallback(
    (session?: number) => setParams(session ? { session: String(session) } : {}, { replace: true }),
    [setParams],
  )

  // Liên kết cũ /chat?document=n: mở phiên dùng gần nhất của tài liệu đó
  const legacy = params.get('document')
  useEffect(() => {
    if (!legacy) return
    let current = true
    api.get<Chat>(`/documents/${Number(legacy)}/chat`).then(
      ({ data }) => {
        if (!current) return
        choose(data.sessionId)
        refresh()
      },
      (e: unknown) => {
        if (!current) return
        // Bỏ tham số khỏi URL để trang dùng tiếp được; báo lỗi phía trên
        setNotice(errorMessage(e))
        choose()
      },
    )
    return () => {
      current = false
    }
  }, [legacy, choose, refresh])

  const titles = useMemo(() => new Map((docs ?? []).map((d) => [d.id, d.title])), [docs])
  const id = Number(params.get('session')) || undefined
  const selected = sessions?.find((s) => s.sessionId === id)

  async function rename() {
    try {
      await api.patch(`/chat/sessions/${id}`, { title })
      setAction(undefined)
      refresh()
    } catch (e) {
      setActionError(errorMessage(e))
    }
  }

  async function remove() {
    try {
      await api.delete(`/chat/sessions/${id}`)
    } catch (e) {
      // đã bị xóa ở tab khác thì kết quả vẫn là không còn phiên này
      if (!isAxiosError(e) || e.response?.status !== 404) {
        setActionError(errorMessage(e))
        return
      }
    }
    setAction(undefined)
    setSessions((list) => list?.filter((s) => s.sessionId !== id))
    choose()
    refresh()
  }

  const page = (() => {
    if (error) {
      return (
        <ErrorState
          message={error}
          onRetry={() => {
            setError('')
            setVersion((v) => v + 1)
          }}
        />
      )
    }
    if (!docs || !sessions || legacy) return <Loading />
    if (docs.length === 0 && sessions.length === 0) {
      return (
        <Empty title={t('Chưa có tài liệu nào sẵn sàng để hỏi đáp.')}>
          <Link to="/documents" className="font-medium text-link">
            {t('Về Tài liệu của tôi')}
          </Link>
        </Empty>
      )
    }
    const ScopeIcon = selected?.scope === 'DOCUMENT' ? FileText : Library
    return (
      <div className="grid gap-4 lg:h-[calc(100dvh-8.25rem)] lg:grid-cols-[300px_minmax(0,1fr)]">
        {/* Màn hình nhỏ: đang mở phiên thì chỉ hiện khung chat, có nút quay lại danh sách */}
        <aside
          className={`${selected ? 'hidden lg:block' : ''} min-h-0 overflow-hidden rounded-xl border border-slate-200 bg-surface max-lg:max-h-[50vh]`}
        >
          <SessionList
            sessions={sessions}
            titles={titles}
            selected={selected?.sessionId}
            onSelect={choose}
            onNew={() => choose()}
          />
        </aside>
        <section
          className={`flex min-h-0 flex-col overflow-hidden rounded-xl border border-slate-200 bg-surface ${
            selected ? 'h-[calc(100dvh-6.25rem)] lg:h-auto' : ''
          }`}
        >
          {selected ? (
            <>
              <header className="flex items-center gap-2 border-b border-slate-200 px-3 py-3 lg:px-5">
                <button
                  type="button"
                  aria-label={t('Danh sách phiên')}
                  className={`${icon} lg:hidden`}
                  onClick={() => choose()}
                >
                  <ArrowLeft className="size-4" aria-hidden />
                </button>
                <div className="min-w-0 flex-1">
                  <h2 className="truncate font-semibold">{selected.title ?? t('Phiên mới')}</h2>
                  {selected.scope === 'DOCUMENT' && selected.documentId !== null ? (
                    <Link
                      to={`/documents/${selected.documentId}`}
                      className="mt-1 inline-flex max-w-full items-center gap-1 rounded-full bg-indigo-50 px-2 py-0.5 text-xs font-medium text-link hover:underline"
                    >
                      <ScopeIcon className="size-3 shrink-0" aria-hidden />
                      <span className="truncate">{scopeLabel(selected, titles)}</span>
                    </Link>
                  ) : (
                    <span className="mt-1 inline-flex max-w-full items-center gap-1 rounded-full bg-indigo-50 px-2 py-0.5 text-xs font-medium text-link">
                      <ScopeIcon className="size-3 shrink-0" aria-hidden />
                      <span className="truncate">{scopeLabel(selected, titles)}</span>
                    </span>
                  )}
                </div>
                <button
                  type="button"
                  aria-label={t('Đổi tên phiên')}
                  title={t('Đổi tên phiên')}
                  className={icon}
                  onClick={() => {
                    setTitle(selected.title ?? '')
                    setActionError('')
                    setAction('rename')
                  }}
                >
                  <Pencil className="size-4" aria-hidden />
                </button>
                <button
                  type="button"
                  aria-label={t('Xóa phiên')}
                  title={t('Xóa phiên')}
                  className={icon}
                  onClick={() => {
                    setActionError('')
                    setAction('delete')
                  }}
                >
                  <Trash2 className="size-4" aria-hidden />
                </button>
              </header>
              <div className="min-h-0 flex-1">
                <ChatPanel key={selected.sessionId} sessionId={selected.sessionId} fill onMessages={refresh} />
              </div>
            </>
          ) : (
            <div className="min-h-0 flex-1 overflow-y-auto">
              <NewChat
                documents={docs}
                readyTotal={readyTotal}
                onCreated={(session) => {
                  choose(session)
                  refresh()
                }}
              />
            </div>
          )}
        </section>
      </div>
    )
  })()

  return (
    <>
      <h1 className="sr-only">{t('AI Chat')}</h1>
      {notice && (
        <p role="alert" className="notice-error flex items-start justify-between gap-3">
          <span>{notice}</span>
          <button type="button" className="cursor-pointer font-medium underline" onClick={() => setNotice('')}>
            {t('Đóng')}
          </button>
        </p>
      )}
      {page}
      {action === 'rename' && (
        <Dialog
          title={t('Đổi tên phiên')}
          confirmLabel={t('Lưu')}
          onClose={() => setAction(undefined)}
          onConfirm={rename}
        >
          <Field
            label={t('Tên phiên')}
            value={title}
            maxLength={100}
            required
            onChange={(e) => setTitle(e.target.value)}
          />
          {actionError && <p className="notice-error">{actionError}</p>}
        </Dialog>
      )}
      {action === 'delete' && (
        <Dialog
          title={t('Xóa phiên chat?')}
          confirmLabel={t('Xóa')}
          onClose={() => setAction(undefined)}
          onConfirm={remove}
        >
          <p>{t('Câu hỏi, câu trả lời và nguồn của phiên này sẽ bị xóa, không khôi phục được.')}</p>
          {actionError && <p className="notice-error">{actionError}</p>}
        </Dialog>
      )}
    </>
  )
}
