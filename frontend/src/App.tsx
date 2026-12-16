import { Route, Routes } from 'react-router'

export default function App() {
  return (
    <Routes>
      <Route path="*" element={<h1 className="p-8 text-2xl font-semibold text-primary">Mini MyDocs</h1>} />
    </Routes>
  )
}
