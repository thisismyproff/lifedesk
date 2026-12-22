import { useState, type FormEvent } from 'react'
import Documents  from './Documents'

function App() {
  const [question, setQuestion] = useState('')
  const [answer, setAnswer] = useState('')
  const [loading, setLoading] = useState(false)

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    if (!question.trim()) return

    setLoading(true)
    setAnswer('')

    try {
      const res = await fetch('/api/ask', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ question }),
      })

      const text = await res.text()
      if (!res.ok) {
        setAnswer(`Error ${res.status}: ${text || res.statusText}`)
        return
      }

      try {
        const data: unknown = JSON.parse(text)
        if (
          typeof data === 'object' &&
          data !== null &&
          'answer' in data &&
          typeof data.answer === 'string'
        ) {
          setAnswer(data.answer)
        } else if (typeof data === 'string') {
          setAnswer(data)
        } else {
          setAnswer(JSON.stringify(data))
        }
      } catch {
        setAnswer(text)
      }
    } catch (err) {
      setAnswer(err instanceof Error ? err.message : 'Request failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <>
      <div>
        <form onSubmit={handleSubmit}>
          <input
            type="text"
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            placeholder="Ask a question..."
          />
          <button type="submit" disabled={loading}>
            {loading ? 'Asking...' : 'Ask'}
          </button>
        </form>
        <p>{answer}</p>
      </div>
      <div><Documents /></div>
    </>
  )
}

export default App
