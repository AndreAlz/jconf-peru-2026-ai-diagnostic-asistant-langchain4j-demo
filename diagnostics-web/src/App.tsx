import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react'
import { Activity, ArrowUp, Bot, Loader2, Sparkles } from 'lucide-react'
import Markdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import { Button } from '@/components/ui/button'
import { Textarea } from '@/components/ui/textarea'
import './App.css'

type Health = { state: string; httpStatus?: number; error?: string }
type LogEntry = { timestampNs: string; level: string; message: string }
type LogResult = { state: string; count?: number; entries?: LogEntry[]; error?: string }
type Evidence = {
  collectedAt: string
  modelConfigured: boolean
  health: Record<string, Health>
  database: { state: string; error?: string }
  logs: Record<string, LogResult>
}
type Analysis = { answer: string }
type Message = { id: number; role: 'assistant' | 'user'; content: string; meta?: string }

class ApiError extends Error {
  readonly status: number

  constructor(message: string, status: number) {
    super(message)
    this.status = status
  }
}

const endpoint = '/api/diagnostics'
const services = [
  { id: 'orders-web', label: 'Interfaz de órdenes' },
  { id: 'orders-bff', label: 'BFF' },
  { id: 'orders-service', label: 'Servicio de órdenes' },
  { id: 'observability-grafana', label: 'Observabilidad' },
]
const suggestions = [
  '¿Cuál es el estado de los servicios?',
  '¿Hay errores recientes en el BFF y el servicio de órdenes?',
  'Analiza por qué falla la creación de órdenes',
]

async function readJson<T>(response: Response): Promise<T> {
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    const detail = payload && typeof payload.detail === 'string' ? payload.detail : null
    throw new ApiError(detail ?? `La solicitud falló (${response.status}).`, response.status)
  }
  return payload as T
}

function formatDate(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return 'Hora no disponible'
  return new Intl.DateTimeFormat('es-PE', {
    day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit', second: '2-digit',
  }).format(date)
}

function isStatusQuestion(question: string) {
  if (/por qué|porque|causa|analiza|diagnostica|reinicia|recupera|explica/i.test(question)) return false
  return /\b(estado|estatus|status|salud|health|disponib\w*|errores recientes|logs recientes)\b/i.test(question)
}

function escapeMarkdown(value: string) {
  return value.replace(/[\\`*_{}()#+.!|>-]/g, '\\$&').replaceAll('[', '\\[').replaceAll(']', '\\]')
}

function statusAnswer(evidence: Evidence, question: string) {
  const health = services.map(({ id, label }) => {
    const result = evidence.health?.[id]
    if (!result) return `- **${label}:** sin datos`
    const status = result.state === 'healthy' ? 'Activo' : 'Con problemas'
    const detail = result.error ? ` — ${escapeMarkdown(result.error)}` : result.httpStatus ? ` — HTTP ${result.httpStatus}` : ''
    return `- **${label}:** ${status}${detail}`
  })
  const database = evidence.database?.state === 'reachable' ? 'Disponible' : `Sin acceso${evidence.database?.error ? ` — ${escapeMarkdown(evidence.database.error)}` : ''}`
  const logs = ['orders-bff', 'orders-service'].map(service => {
    const result = evidence.logs?.[service]
    return `- **${service}:** ${result?.state === 'queried' ? `${result.count ?? 0} entradas` : result?.error ? escapeMarkdown(result.error) : 'Sin respuesta de Loki'}`
  })
  const recentErrors = Object.entries(evidence.logs ?? {})
    .flatMap(([service, result]) => (result.entries ?? []).filter(entry => entry.level === 'ERROR').map(entry => ({ ...entry, service })))
    .sort((a, b) => b.timestampNs.localeCompare(a.timestampNs))
    .slice(0, 3)
  const errorSection = recentErrors.length
    ? `\n### Errores observados\n${recentErrors.map(entry => `- **${entry.service}:** ${escapeMarkdown(entry.message)}`).join('\n')}\n`
    : '\nNo encontré entradas de nivel `ERROR` en los logs consultados.\n'
  const analysisNote = !evidence.modelConfigured && !isStatusQuestion(question)
    ? '\nPara analizar causas o ejecutar herramientas mediante IA, configura `OPENAI_API_KEY`.\n'
    : ''
  return `### Estado actual\n${health.join('\n')}\n\n**PostgreSQL:** ${database}\n\n### Logs recientes\n${logs.join('\n')}\n${errorSection}${analysisNote}\n_Consultado el ${formatDate(evidence.collectedAt)}._`
}

function App() {
  const [messages, setMessages] = useState<Message[]>([
    { id: 0, role: 'assistant', content: 'Hola. Pregúntame por el estado de los servicios, los errores recientes o el flujo de creación de órdenes.' },
  ])
  const [question, setQuestion] = useState('')
  const [sending, setSending] = useState(false)
  const nextId = useRef(1)
  const bottomRef = useRef<HTMLDivElement>(null)

  useEffect(() => { bottomRef.current?.scrollIntoView({ behavior: 'smooth' }) }, [messages, sending])

  async function send(text = question) {
    const submitted = text.trim()
    if (!submitted || sending) return
    setQuestion('')
    setMessages(previous => [...previous, { id: nextId.current++, role: 'user', content: submitted }])
    setSending(true)
    try {
      let answer: string
      let meta: string
      try {
        // El chat intenta primero el análisis completo, también para preguntas de estado.
        const analysis = await readJson<Analysis>(await fetch(`${endpoint}/ask`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ question: submitted, lookbackMinutes: 30 }),
        }))
        answer = analysis.answer
        meta = 'Análisis con IA'
      } catch (cause) {
        // Solo la falta de clave activa el resumen local; los demás errores se muestran.
        if (!(cause instanceof ApiError && cause.status === 503 && cause.message.includes('OPENAI_API_KEY'))) throw cause
        const evidence = await readJson<Evidence>(await fetch(`${endpoint}?lookbackMinutes=30`))
        answer = statusAnswer(evidence, submitted)
        meta = 'Evidencia local · ' + formatDate(evidence.collectedAt)
      }
      setMessages(previous => [...previous, { id: nextId.current++, role: 'assistant', content: answer, meta }])
    } catch (cause) {
      const detail = cause instanceof Error ? cause.message : 'No se pudo completar la consulta.'
      setMessages(previous => [...previous, { id: nextId.current++, role: 'assistant', content: `No pude consultar el diagnóstico. ${detail}` }])
    } finally {
      setSending(false)
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void send()
  }

  function handleKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault()
      void send()
    }
  }

  return (
    <main className="chat-app">
      <section className="chat-panel" aria-label="Chat de diagnóstico">
        <header className="chat-header">
          <span className="chat-brand"><Activity size={21} /></span>
          <div><h1>Diagnóstico de órdenes</h1><p>Consulta el estado de tus servicios</p></div>
          <span className="chat-label">JCONF 2026</span>
        </header>

        <div className="chat-messages" aria-live="polite">
          {messages.map(message => (
            <div className={`message-row ${message.role}`} key={message.id}>
              {message.role === 'assistant' && <span className="assistant-avatar"><Bot size={19} /></span>}
              <div className="message-content">
                <div className="message-bubble">
                  {message.role === 'assistant'
                    ? <div className="markdown-content"><Markdown remarkPlugins={[remarkGfm]}>{message.content}</Markdown></div>
                    : <p>{message.content}</p>}
                </div>
                {message.meta && <small className="message-meta">{message.meta}</small>}
              </div>
            </div>
          ))}
          {messages.length === 1 && <div className="suggestions" aria-label="Preguntas sugeridas">
            {suggestions.map(suggestion => <Button key={suggestion} type="button" variant="outline" onClick={() => void send(suggestion)}>{suggestion}</Button>)}
          </div>}
          {sending && <div className="message-row assistant"><span className="assistant-avatar"><Bot size={19} /></span><div className="message-bubble typing"><Loader2 size={17} className="spin" /> Consultando servicios…</div></div>}
          <div ref={bottomRef} />
        </div>

        <form className="chat-composer" onSubmit={submit}>
          <div className="composer-box">
            <Textarea aria-label="Pregunta de diagnóstico" placeholder="Pregunta por el estado de los servicios…" value={question} onChange={event => setQuestion(event.target.value)} onKeyDown={handleKeyDown} maxLength={500} rows={2} />
            <Button type="submit" size="icon" aria-label="Enviar pregunta" disabled={sending || !question.trim()}>{sending ? <Loader2 size={18} className="spin" /> : <ArrowUp size={19} />}</Button>
          </div>
          <p><Sparkles size={13} /> Enter para enviar · Shift + Enter para una nueva línea</p>
        </form>
      </section>
    </main>
  )
}

export default App
