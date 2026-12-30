import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { ChatPanel } from './ChatPanel'
import { SummaryPanel } from './SummaryPanel'
import { CardsPanel } from '../study/CardsPanel'
import { msg, useT } from '../i18n/i18n'

const TABS = [
  ['summary', msg('Tóm tắt')],
  ['chat', msg('Hỏi đáp')],
  ['cards', msg('Thẻ ôn tập')],
] as const

export function AiTabs({
  documentId,
  title,
  onPage,
}: {
  documentId: number
  title: string
  onPage: (page: number, excerpt?: string) => void
}) {
  const t = useT()
  const [params] = useSearchParams()
  const [tab, setTab] = useState<(typeof TABS)[number][0]>(params.get('tab') === 'cards' ? 'cards' : 'summary')
  // Mở phiên chat khi cần, sau đó giữ lại để không mất câu đang gõ
  const [chatOpened, setChatOpened] = useState(false)

  return (
    <>
      <div role="tablist" className="mb-3 flex gap-1 border-b border-slate-200">
        {TABS.map(([key, label]) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={tab === key}
            onClick={() => {
              setTab(key)
              if (key === 'chat') setChatOpened(true)
            }}
            className={`-mb-px cursor-pointer border-b-2 px-3 py-2 text-sm font-medium ${
              tab === key ? 'border-primary text-link' : 'border-transparent text-slate-500'
            }`}
          >
            {t(label)}
          </button>
        ))}
      </div>
      <div role="tabpanel" hidden={tab !== 'summary'}>
        <SummaryPanel documentId={documentId} title={title} onPage={onPage} />
      </div>
      {tab === 'cards' && (
        <div role="tabpanel">
          <CardsPanel documentId={documentId} title={title} onPage={onPage} />
        </div>
      )}
      {chatOpened && (
        <div role="tabpanel" hidden={tab !== 'chat'}>
          <ChatPanel documentId={documentId} onPage={onPage} />
        </div>
      )}
    </>
  )
}
