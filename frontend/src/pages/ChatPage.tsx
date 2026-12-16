import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { ChatPanel } from '../documents/ChatPanel'
import { ScopedChat } from '../documents/ScopedChat'
import type { DocPage } from '../documents/types'

export default function ChatPage() {
  const [result, setResult] = useState<DocPage>()
  const [error, setError] = useState('')
  const [version, setVersion] = useState(0)
  const [params, setParams] = useSearchParams()

  useEffect(() => {
    let current = true
    api.get<DocPage>('/documents', { params: { status: 'READY', size: 100 } }).then(
      ({ data }) => current && setResult(data),
      (e: unknown) => current && setError(errorMessage(e)),
    )
    return () => {
      current = false
    }
  }, [version])

  const many = params.get('mode') === 'many'
  const selected = result?.items.find((d) => d.id === Number(params.get('document')))

  return (
    <>
      <h1 className="mb-4 text-2xl font-bold">AI Chat</h1>
      {error ? (
        <ErrorState
          message={error}
          onRetry={() => {
            setError('')
            setVersion((v) => v + 1)
          }}
        />
      ) : !result ? (
        <Loading />
      ) : result.items.length === 0 ? (
        <Empty title="Chưa có tài liệu nào sẵn sàng để hỏi đáp.">
          <Link to="/documents" className="font-medium text-primary">
            Về Tài liệu của tôi
          </Link>
        </Empty>
      ) : (
        <div className="max-w-3xl space-y-4">
          <div className="flex gap-1 border-b border-slate-200" role="group" aria-label="Phạm vi hỏi">
            {[
              ['Một tài liệu', false],
              ['Nhiều tài liệu hoặc danh mục', true],
            ].map(([name, value]) => (
              <button
                key={String(name)}
                type="button"
                aria-pressed={many === value}
                onClick={() => setParams(value ? { mode: 'many' } : {}, { replace: true })}
                className={`-mb-px cursor-pointer border-b-2 px-3 py-2 text-sm font-medium ${
                  many === value ? 'border-primary text-primary' : 'border-transparent text-slate-500'
                }`}
              >
                {name}
              </button>
            ))}
          </div>
          {many ? (
            <ScopedChat documents={result.items} />
          ) : (
            <>
              <label className="block text-sm font-medium">
                Tài liệu
                <select
                  value={selected?.id ?? ''}
                  onChange={(e) => setParams({ document: e.target.value }, { replace: true })}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5"
                >
                  <option value="" disabled>
                    Chọn tài liệu để hỏi
                  </option>
                  {result.items.map((d) => (
                    <option key={d.id} value={d.id}>
                      {d.title}
                    </option>
                  ))}
                </select>
              </label>
              {selected && (
                <section className="rounded-lg border border-slate-200 bg-white p-4">
                  <ChatPanel key={selected.id} documentId={selected.id} />
                </section>
              )}
            </>
          )}
        </div>
      )}
    </>
  )
}
