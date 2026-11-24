import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import {
  Activity, ArrowDownRight, ArrowRight, Box, Check, CheckCircle2,
  ChevronRight, Clock3, Hash, Layers3, Loader2, PackagePlus, Plus,
  RefreshCw, Search, ShoppingBag, Sparkles, X,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Separator } from '@/components/ui/separator'
import { Skeleton } from '@/components/ui/skeleton'
import {
  Table, TableBody, TableCell, TableHead, TableHeader, TableRow,
} from '@/components/ui/table'
import './App.css'

type Order = {
  id: number
  product: string
  quantity: number
  status: string
  summary: string
  createdAt: string
}

type OrderEvent = {
  type: string
  description: string
  occurredAt: string
}

type OrderDetail = Order & { events: OrderEvent[] }

const endpoint = '/api/bff/orders'

async function readJson<T>(response: Response): Promise<T> {
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    const detail = payload && typeof payload.detail === 'string' ? payload.detail : null
    throw new Error(detail ?? `La solicitud falló (${response.status}).`)
  }
  return payload as T
}

function formatDate(value: string, withTime = true) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return 'Fecha no disponible'
  return new Intl.DateTimeFormat('es-PE', {
    day: '2-digit', month: 'short', year: 'numeric',
    ...(withTime ? { hour: '2-digit', minute: '2-digit' } : {}),
  }).format(date)
}

function statusLabel(status: string) {
  return status === 'CONFIRMED' ? 'Confirmada' : status.replaceAll('_', ' ').toLowerCase()
}

function eventTitle(type: string) {
  const titles: Record<string, string> = {
    RECEIVED: 'Orden recibida',
    INVENTORY_RESERVED: 'Inventario reservado',
    PAYMENT_AUTHORIZED: 'Pago autorizado',
    CONFIRMED: 'Orden confirmada',
  }
  return titles[type] ?? type.replaceAll('_', ' ')
}

function App() {
  const [orders, setOrders] = useState<Order[]>([])
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [detail, setDetail] = useState<OrderDetail | null>(null)
  const [loading, setLoading] = useState(true)
  const [detailLoading, setDetailLoading] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [detailError, setDetailError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [product, setProduct] = useState('')
  const [quantity, setQuantity] = useState('1')
  const [search, setSearch] = useState('')

  const loadOrders = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const data = await readJson<Order[]>(await fetch(endpoint))
      setOrders(data)
      setSelectedId(current => current && data.some(order => order.id === current) ? current : data[0]?.id ?? null)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'No se pudo cargar la lista.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { void loadOrders() }, [loadOrders])

  useEffect(() => {
    if (selectedId === null) {
      setDetail(null)
      return
    }
    const controller = new AbortController()
    setDetail(null)
    setDetailError(null)
    setDetailLoading(true)
    void fetch(`${endpoint}/${selectedId}`, { signal: controller.signal })
      .then(response => readJson<OrderDetail>(response))
      .then(setDetail)
      .catch(cause => {
        if (!controller.signal.aborted) {
          setDetailError(cause instanceof Error ? cause.message : 'No se pudo cargar el detalle.')
        }
      })
      .finally(() => { if (!controller.signal.aborted) setDetailLoading(false) })
    return () => controller.abort()
  }, [selectedId])

  const visibleOrders = useMemo(() => {
    const term = search.trim().toLowerCase()
    return term ? orders.filter(order =>
      order.product.toLowerCase().includes(term) || String(order.id).includes(term),
    ) : orders
  }, [orders, search])

  const units = useMemo(() => orders.reduce((total, order) => total + order.quantity, 0), [orders])

  async function createOrder(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const name = product.trim()
    const amount = Number(quantity)
    if (!name || !Number.isInteger(amount) || amount < 1) {
      setFormError('Escribe un producto y una cantidad de al menos 1.')
      return
    }
    setSubmitting(true)
    setFormError(null)
    try {
      const created = await readJson<Order>(await fetch(endpoint, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ product: name, quantity: amount }),
      }))
      setProduct('')
      setQuantity('1')
      setSearch('')
      setSelectedId(created.id)
      await loadOrders()
    } catch (cause) {
      setFormError(cause instanceof Error ? cause.message : 'No se pudo crear la orden.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark"><Layers3 size={22} strokeWidth={2.4} /></div>
          <div><span className="brand-name">forma</span><span className="brand-subtitle">ORDER STUDIO</span></div>
        </div>
        <div className="sidebar-section-label">WORKSPACE</div>
        <nav aria-label="Navegación principal">
          <a className="nav-link active" href="#ordenes"><ShoppingBag size={18} /> Órdenes <ChevronRight size={16} className="nav-chevron" /></a>
          <a className="nav-link" href="http://localhost:3000" target="_blank" rel="noreferrer"><Activity size={18} /> Observabilidad <ArrowRight size={15} className="nav-chevron" /></a>
        </nav>
        <div className="sidebar-bottom">
          <div className="system-dot" /> Sistema operativo
          <span>Orders Service · BFF</span>
        </div>
      </aside>

      <main id="ordenes" className="main-content">
        <header className="topbar">
          <div className="breadcrumb"><span>Workspace</span><ChevronRight size={15} /><strong>Órdenes</strong></div>
          <div className="topbar-right"><span className="environment-pill"><span /> ENTORNO LOCAL</span><div className="avatar">JC</div></div>
        </header>

        <div className="page-content">
          <section className="page-heading">
            <div><div className="eyebrow"><Sparkles size={14} /> PANEL DE CONTROL</div><h1>Órdenes</h1><p>Gestiona tus pedidos y sigue cada paso de su procesamiento.</p></div>
            <Button variant="outline" onClick={() => void loadOrders()} disabled={loading} className="refresh-button"><RefreshCw size={16} className={loading ? 'animate-spin' : ''} /> Actualizar</Button>
          </section>

          <section className="stats-grid" aria-label="Resumen de órdenes">
            <Card className="stat-card"><CardContent><div className="stat-top"><span>Total de órdenes</span><div className="stat-icon purple"><ShoppingBag size={19} /></div></div><div className="stat-number">{loading && orders.length === 0 ? '—' : orders.length}</div><div className="stat-caption"><span className="stat-up"><ArrowDownRight size={14} /></span> Registradas en esta sesión</div></CardContent></Card>
            <Card className="stat-card"><CardContent><div className="stat-top"><span>Unidades solicitadas</span><div className="stat-icon blue"><Box size={19} /></div></div><div className="stat-number">{loading && orders.length === 0 ? '—' : units}</div><div className="stat-caption">Suma de todos los productos</div></CardContent></Card>
            <Card className="stat-card"><CardContent><div className="stat-top"><span>Estado de servicio</span><div className="stat-icon green"><Activity size={19} /></div></div><div className="stat-status"><span className={error ? 'status-dot offline' : 'status-dot'} />{error ? 'Sin conexión' : 'Conectado'}</div><div className="stat-caption">Orders BFF ↔ Orders Service</div></CardContent></Card>
          </section>

          <div className="content-grid">
            <section className="orders-panel" aria-labelledby="orders-title">
              <div className="section-heading"><div><div className="section-kicker">TODAS LAS ÓRDENES</div><h2 id="orders-title">Pedidos recientes <span className="count-badge">{orders.length}</span></h2><p>Selecciona una orden para ver su recorrido completo.</p></div></div>
              <div className="toolbar"><div className="search-wrap"><Search size={17} /><Input aria-label="Buscar orden" placeholder="Buscar por producto o número..." value={search} onChange={event => setSearch(event.target.value)} />{search && <button aria-label="Limpiar búsqueda" onClick={() => setSearch('')}><X size={15} /></button>}</div></div>
              {error && <div className="alert error" role="alert">{error} <Button variant="link" onClick={() => void loadOrders()}>Reintentar</Button></div>}
              <div className="table-wrap"><Table><TableHeader><TableRow><TableHead>ORDEN</TableHead><TableHead>PRODUCTO</TableHead><TableHead>FECHA</TableHead><TableHead>ESTADO</TableHead><TableHead><span className="sr-only">Ver detalle</span></TableHead></TableRow></TableHeader><TableBody>
                {loading && orders.length === 0 ? Array.from({ length: 4 }, (_, i) => <TableRow key={i}><TableCell colSpan={5}><Skeleton className="h-12 w-full" /></TableCell></TableRow>) : visibleOrders.map(order => (
                  <TableRow key={order.id} className={selectedId === order.id ? 'selected-row' : 'order-row'} onClick={() => setSelectedId(order.id)} tabIndex={0} onKeyDown={event => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); setSelectedId(order.id) } }} aria-label={`Ver detalle de la orden ${order.id}`}>
                    <TableCell><span className="order-id">#{String(order.id).padStart(4, '0')}</span></TableCell>
                    <TableCell><div className="product-cell"><div className="product-icon"><Box size={17} /></div><div><strong>{order.product}</strong><span>{order.quantity} {order.quantity === 1 ? 'unidad' : 'unidades'}</span></div></div></TableCell>
                    <TableCell className="date-cell">{formatDate(order.createdAt)}</TableCell>
                    <TableCell><Badge className="confirmed-badge" variant="secondary"><span />{statusLabel(order.status)}</Badge></TableCell>
                    <TableCell><ChevronRight size={16} className="row-chevron" /></TableCell>
                  </TableRow>
                ))}
              </TableBody></Table></div>
              {!loading && !error && visibleOrders.length === 0 && <div className="empty-state"><div><ShoppingBag size={25} /></div><h3>{search ? 'Sin resultados' : 'Aún no hay órdenes'}</h3><p>{search ? 'Prueba con otro producto o número.' : 'Crea tu primera orden desde el formulario.'}</p></div>}
              <div className="table-footer">Mostrando {visibleOrders.length} de {orders.length} órdenes</div>
            </section>

            <div className="side-column">
              <Card className="create-card"><CardHeader><div className="card-heading-icon"><PackagePlus size={19} /></div><CardTitle>Nueva orden</CardTitle><CardDescription>Agrega un producto para iniciar el proceso.</CardDescription></CardHeader><CardContent><form onSubmit={createOrder} className="order-form"><div><Label htmlFor="product">Producto</Label><Input id="product" placeholder="Ej. Teclado mecánico" value={product} onChange={event => setProduct(event.target.value)} required maxLength={120} /></div><div><Label htmlFor="quantity">Cantidad</Label><Input id="quantity" type="number" min="1" step="1" inputMode="numeric" value={quantity} onChange={event => setQuantity(event.target.value)} required /></div>{formError && <p className="form-error" role="alert">{formError}</p>}<Button type="submit" className="submit-button" disabled={submitting}>{submitting ? <Loader2 size={17} className="animate-spin" /> : <Plus size={17} />}{submitting ? 'Creando orden...' : 'Crear orden'}<ArrowRight size={16} className="submit-arrow" /></Button></form></CardContent></Card>

              <Card className="detail-card"><CardHeader><div className="detail-header"><div><div className="section-kicker">SEGUIMIENTO</div><CardTitle>Detalle de orden</CardTitle></div>{detail && <span className="detail-id">#{String(detail.id).padStart(4, '0')}</span>}</div></CardHeader><CardContent>
                {detailLoading ? <div className="detail-skeleton"><Skeleton className="h-16 w-full" /><Skeleton className="h-24 w-full" /><Skeleton className="h-24 w-full" /></div> : detailError ? <div className="alert error" role="alert">{detailError}</div> : detail ? <>
                  <div className="detail-product"><div className="detail-product-icon"><Box size={23} /></div><div><span>PRODUCTO</span><strong>{detail.product}</strong><p>{detail.summary}</p></div></div>
                  <div className="detail-facts"><div><span><Hash size={14} /> Cantidad</span><strong>{detail.quantity} {detail.quantity === 1 ? 'unidad' : 'unidades'}</strong></div><div><span><Clock3 size={14} /> Creada</span><strong>{formatDate(detail.createdAt)}</strong></div><div><span><CheckCircle2 size={14} /> Estado</span><Badge className="confirmed-badge" variant="secondary"><span />{statusLabel(detail.status)}</Badge></div></div>
                  <Separator className="detail-separator" />
                  <div className="timeline-heading"><span>HISTORIAL DE LA ORDEN</span><Badge variant="outline">{detail.events.length} pasos</Badge></div>
                  <ol className="timeline">{detail.events.map((event, index) => <li key={`${event.type}-${index}`}><div className="timeline-marker"><Check size={13} /></div><div><strong>{eventTitle(event.type)}</strong><p>{event.description}</p><time dateTime={event.occurredAt}>{formatDate(event.occurredAt)}</time></div></li>)}</ol>
                </> : <div className="detail-empty"><div><ShoppingBag size={24} /></div><p>Selecciona una orden para ver su detalle y los pasos de procesamiento.</p></div>}
              </CardContent></Card>
            </div>
          </div>
          <footer className="page-footer">ORDER STUDIO <span>·</span> Impulsado por Orders Service y OpenTelemetry</footer>
        </div>
      </main>
    </div>
  )
}

export default App
