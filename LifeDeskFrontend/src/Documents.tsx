import { useEffect, useState } from 'react'

type Doc = { id: number; filename: string; pageCount: number; chunkCount: number }

export function Documents() {
  const [docs, setDocs] = useState<Doc[]>([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const load = async () => setDocs(await (await fetch('/api/documents')).json())
  useEffect(() => {
    let ignore = false
    fetch('/api/documents')
      .then((res) => res.json())
      .then((data: Doc[]) => {
        if (!ignore) setDocs(data)
      })
    return () => {
      ignore = true
    }
  }, [])

  const upload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    setBusy(true); setError('')
    const form = new FormData()
    form.append('file', file)
    const res = await fetch('/api/documents', { method: 'POST', body: form })
    if (!res.ok) setError((await res.json()).error ?? 'Upload failed')
    await load()
    setBusy(false)
    e.target.value = ''
  }

  return (
    <div>
      <h2>Documents</h2>
      <input type="file" accept="application/pdf" onChange={upload} disabled={busy} />
      {busy && <p>Processing…</p>}
      {error && <p style={{ color: 'crimson' }}>{error}</p>}
      <ul>
        {docs.map(d => (
          <li key={d.id}>{d.filename}: {d.pageCount} pages, {d.chunkCount} chunks</li>
        ))}
      </ul>
    </div>
  )
}

export default Documents;