import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { Empty, ErrorState, Loading } from '../components/states'
import { ChatPanel } from '../documents/ChatPanel'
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
        </div>
      )}
    </>
  )
}
