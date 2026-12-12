import { useCallback, useEffect, useMemo, useState, type FormEvent, type ReactNode } from "react";

type InventoryItem = {
  id: number; sku: string; warehouseCode: string; onHand: number;
  reserved: number; available: number; updatedAt: string;
};
type InventoryAlert = {
  sku: string; warehouseCode: string; onHand: number; reserved: number;
  available: number; severity: "OUT_OF_STOCK" | "LOW_STOCK"; threshold: number;
};
type Movement = {
  id: number; sku: string; warehouseCode: string; movementType: string; quantity: number;
  onHandBefore: number; onHandAfter: number; reservedBefore: number; reservedAfter: number;
  referenceId: string | null; occurredAt: string;
};
type OrderLine = { sku: string; warehouseCode: string; quantity: number };
type CustomerOrder = {
  id: number; orderNumber: string; status: "RESERVED" | "SHIPPED" | "CANCELLED";
  createdAt: string; lines: OrderLine[];
};

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api/v1${path}`, {
    ...init,
    headers: { "Content-Type": "application/json", ...init?.headers },
  });
  if (!response.ok) {
    const payload = await response.json().catch(() => null) as { message?: string } | null;
    throw new Error(payload?.message ?? `Request failed (${response.status})`);
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
}

function App() {
  const [inventory, setInventory] = useState<InventoryItem[]>([]);
  const [alerts, setAlerts] = useState<InventoryAlert[]>([]);
  const [movements, setMovements] = useState<Movement[]>([]);
  const [orders, setOrders] = useState<CustomerOrder[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyOrder, setBusyOrder] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [orderNumber, setOrderNumber] = useState("");
  const [sku, setSku] = useState("");
  const [warehouseCode, setWarehouseCode] = useState("ATL-01");
  const [quantity, setQuantity] = useState(1);

  const refresh = useCallback(async () => {
    try {
      const [stock, stockAlerts, history, customerOrders] = await Promise.all([
        api<InventoryItem[]>("/inventory"),
        api<InventoryAlert[]>("/inventory/alerts?threshold=5"),
        api<Movement[]>("/inventory/movements"),
        api<CustomerOrder[]>("/orders"),
      ]);
      setInventory(stock);
      setAlerts(stockAlerts);
      setMovements(history.slice(0, 8));
      setOrders(customerOrders);
      setError("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to load DeviceFlow data");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { void refresh(); }, [refresh]);

  const totals = useMemo(() => ({
    units: inventory.reduce((sum, item) => sum + item.onHand, 0),
    reserved: inventory.reduce((sum, item) => sum + item.reserved, 0),
    available: inventory.reduce((sum, item) => sum + item.available, 0),
    activeOrders: orders.filter((order) => order.status === "RESERVED").length,
  }), [inventory, orders]);

  async function createOrder(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    try {
      setBusyOrder("create");
      await api<CustomerOrder>("/orders", {
        method: "POST",
        body: JSON.stringify({ orderNumber, lines: [{ sku, warehouseCode, quantity }] }),
      });
      setOrderNumber("");
      setSku("");
      setQuantity(1);
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not create order");
    } finally {
      setBusyOrder(null);
    }
  }

  async function orderAction(order: CustomerOrder, action: "ship" | "cancel") {
    try {
      setBusyOrder(order.orderNumber);
      if (action === "ship") {
        await api(`/orders/${encodeURIComponent(order.orderNumber)}/shipments`, {
          method: "POST",
          body: JSON.stringify({ shipmentNumber: `SHP-${order.orderNumber}` }),
        });
      } else {
        await api(`/orders/${encodeURIComponent(order.orderNumber)}/cancel`, { method: "POST" });
      }
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : `Could not ${action} order`);
    } finally {
      setBusyOrder(null);
    }
  }

  return (
    <main className="shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="DeviceFlow home">
          <span className="brand-mark">D</span>
          <span>deviceflow<span className="brand-dot">.</span></span>
        </a>
        <div className="topbar-right"><span className="live-dot" /> Operations workspace <span className="version">API v1</span></div>
      </header>

      <section className="page-heading">
        <div>
          <p className="eyebrow">SUPPLY CHAIN CONTROL CENTER</p>
          <h1>Operations overview</h1>
          <p className="subtitle">Inventory health, order flow, and fulfillment activity in one place.</p>
        </div>
        <button className="button button-secondary" onClick={() => void refresh()} disabled={loading}>
          <span aria-hidden="true">↻</span> Refresh data
        </button>
      </section>

      {error && <div className="error-banner" role="alert"><span>{error}</span><button onClick={() => setError("")}>Dismiss</button></div>}

      <section className="metric-grid" aria-label="Operations summary">
        <Metric label="Units on hand" value={totals.units} note={`${inventory.length} SKU / warehouse records`} icon="▦" />
        <Metric label="Reserved units" value={totals.reserved} note="Committed to customer orders" icon="◷" />
        <Metric label="Available units" value={totals.available} note="Ready for allocation" icon="◇" />
        <Metric label="Open orders" value={totals.activeOrders} note="Awaiting shipment or cancellation" icon="⇢" />
      </section>

      <section className="content-grid">
        <div className="panel inventory-panel">
          <PanelTitle title="Inventory" subtitle="Stock position by SKU and warehouse" action={<span className="count-pill">{inventory.length} records</span>} />
          {loading ? <Loading /> : inventory.length === 0 ? <Empty text="No inventory records yet." /> : (
            <div className="table-wrap">
              <table>
                <thead><tr><th>SKU</th><th>Warehouse</th><th>On hand</th><th>Reserved</th><th>Available</th></tr></thead>
                <tbody>{inventory.map((item) => (
                  <tr key={item.id}>
                    <td className="sku-cell">{item.sku}</td><td>{item.warehouseCode}</td>
                    <td>{item.onHand}</td><td>{item.reserved}</td>
                    <td><span className={`availability ${item.available === 0 ? "danger" : item.available <= 5 ? "warning" : "healthy"}`}>{item.available}</span></td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
          )}
        </div>

        <div className="panel alerts-panel">
          <PanelTitle title="Stock alerts" subtitle="Items at or below 5 available units" action={<span className="alert-count">{alerts.length}</span>} />
          {loading ? <Loading /> : alerts.length === 0 ? <Empty text="All tracked inventory is above the alert threshold." /> : (
            <div className="alert-list">{alerts.map((alert) => (
              <div className="alert-row" key={`${alert.sku}-${alert.warehouseCode}`}>
                <span className={`alert-icon ${alert.severity === "OUT_OF_STOCK" ? "alert-icon-danger" : ""}`}>{alert.severity === "OUT_OF_STOCK" ? "!" : "↓"}</span>
                <div className="alert-copy"><strong>{alert.sku}</strong><span>{alert.warehouseCode} · {alert.reserved} reserved</span></div>
                <span className="alert-available">{alert.available} left</span>
              </div>
            ))}</div>
          )}
        </div>
      </section>

      <section className="content-grid lower-grid">
        <div className="panel orders-panel">
          <PanelTitle title="Customer orders" subtitle="Reserve, ship, or cancel customer demand" action={<span className="count-pill">{orders.length} total</span>} />
          <form className="order-form" onSubmit={createOrder}>
            <div className="form-heading"><strong>Create an order</strong><span>Single-line order entry</span></div>
            <div className="form-fields">
              <label>Order number<input value={orderNumber} onChange={(e) => setOrderNumber(e.target.value)} maxLength={48} placeholder="ORD-2048" required /></label>
              <label>SKU<input value={sku} onChange={(e) => setSku(e.target.value)} maxLength={64} placeholder="PHONE-001" required /></label>
              <label>Warehouse<input value={warehouseCode} onChange={(e) => setWarehouseCode(e.target.value)} maxLength={32} required /></label>
              <label>Qty<input type="number" min={1} value={quantity} onChange={(e) => setQuantity(Number(e.target.value))} required /></label>
              <button className="button button-primary" type="submit" disabled={busyOrder !== null}>{busyOrder === "create" ? "Creating…" : "Reserve stock"}</button>
            </div>
          </form>
          {loading ? <Loading /> : orders.length === 0 ? <Empty text="No customer orders yet." /> : (
            <div className="order-list">{orders.map((order) => (
              <div className="order-row" key={order.id}>
                <div className="order-main"><strong>{order.orderNumber}</strong><span>{order.lines.map((line) => `${line.sku} × ${line.quantity}`).join(" · ")}</span></div>
                <span className={`status status-${order.status.toLowerCase()}`}>{order.status}</span>
                {order.status === "RESERVED" && <div className="order-actions">
                  <button className="text-button" disabled={busyOrder !== null} onClick={() => void orderAction(order, "ship")}>{busyOrder === order.orderNumber ? "Working…" : "Ship"}</button>
                  <button className="text-button muted" disabled={busyOrder !== null} onClick={() => void orderAction(order, "cancel")}>Cancel</button>
                </div>}
              </div>
            ))}</div>
          )}
        </div>

        <div className="panel activity-panel">
          <PanelTitle title="Inventory activity" subtitle="Latest stock movements" action={<span className="count-pill">Recent</span>} />
          {loading ? <Loading /> : movements.length === 0 ? <Empty text="Inventory movements will appear here." /> : (
            <div className="activity-list">{movements.map((movement) => (
              <div className="activity-row" key={movement.id}>
                <span className={`activity-marker marker-${movement.movementType.toLowerCase().replaceAll("_", "-")}`} />
                <div className="activity-copy"><strong>{movement.movementType.replaceAll("_", " ")}</strong><span>{movement.sku} · {movement.warehouseCode}</span><small>{formatDate(movement.occurredAt)}</small></div>
                <span className="movement-qty">{movement.quantity > 0 ? `+${movement.quantity}` : movement.quantity}</span>
              </div>
            ))}</div>
          )}
        </div>
      </section>

      <footer className="footer"><span>DEVICEFLOW OPERATIONS</span><span>Inventory · Procurement · Fulfillment</span></footer>
    </main>
  );
}

function Metric({ label, value, note, icon }: { label: string; value: number; note: string; icon: string }) {
  return <article className="metric-card"><div className="metric-top"><span>{label}</span><span className="metric-icon">{icon}</span></div><strong>{value.toLocaleString()}</strong><small>{note}</small></article>;
}

function PanelTitle({ title, subtitle, action }: { title: string; subtitle: string; action?: ReactNode }) {
  return <div className="panel-title"><div><h2>{title}</h2><p>{subtitle}</p></div>{action}</div>;
}
function Loading() { return <div className="empty-state">Loading live data…</div>; }
function Empty({ text }: { text: string }) { return <div className="empty-state">{text}</div>; }

export default App;
