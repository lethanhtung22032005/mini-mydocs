import { Empty } from '../components/states'
import { useT, type Message } from '../i18n/i18n'

export function PlaceholderPage({ title }: { title: Message }) {
  const t = useT()
  return (
    <>
      <h1 className="text-2xl font-bold">{t(title)}</h1>
      <Empty title={t('Màn hình này đang được xây dựng.')} />
    </>
  )
}
