import { Empty } from '../components/states'

export function PlaceholderPage({ title }: { title: string }) {
  return (
    <>
      <h1 className="text-2xl font-bold">{title}</h1>
      <Empty title="Màn hình này đang được xây dựng." />
    </>
  )
}
