import { useCallback, useEffect, useMemo, useState, type FormEvent, type ReactNode } from "react";
import { useAuth } from "./auth/AuthProvider";
import { getAccessToken } from "./auth/token";

type PageResult<T> = { content: T[]; page: number; size: number; totalElements: number; totalPages: number; first: boolean; last: boolean };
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
type PurchaseOrderLine = { sku: string; orderedQuantity: number; receivedQuantity: number; outstandingQuantity: number };
type PurchaseOrder = {
  id: number; orderNumber: string; vendorName: string;
  status: "CREATED" | "ACKNOWLEDGED" | "PARTIALLY_RECEIVED" | "RECEIVED";
  createdAt: string; lines: PurchaseOrderLine[];
};

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api/v1${path}`, {
    ...init,
    headers: { "Content-Type": "application/json", ...(getAccessToken() ? { Authorization: `Bearer ${getAccessToken()}` } : {}), ...init?.headers },
  });
  if (!response.ok) {
    const payload = await response.json().catch(() => null) as { message?: string } | null;
    throw new Error(payload?.message ?? `Request failed (${response.status})`);
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

async function fetchAllPages<T>(path: string): Promise<T[]> {
  const separator = path.includes("?") ? "&" : "?";
  const first = await api<PageResult<T>>(`${path}${separator}page=0&size=100`);
  if (first.totalPages <= 1) return first.content;
  const remaining: PageResult<T>[] = [];
  const maxConcurrentPages = 5;
  for (let offset = 1; offset < first.totalPages; offset += maxConcurrentPages) {
    const pageNumbers = Array.from(
      { length: Math.min(maxConcurrentPages, first.totalPages - offset) },
      (_, index) => offset + index,
    );
    const batch = await Promise.all(pageNumbers.map((page) =>
      api<PageResult<T>>(`${path}${separator}page=${page}&size=100`),
    ));
    remaining.push(...batch);
  }
  return [...first.content, ...remaining.flatMap((page) => page.content)];
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(new Date(value));
}

function App() {
  const [inventory, setInventory] = useState<InventoryItem[]>([]);
  const [alerts, setAlerts] = useState<InventoryAlert[]>([]);
  const [movements, setMovements] = useState<Movement[]>([]);
  const [orders, setOrders] = useState<CustomerOrder[]>([]);
  const [purchaseOrders, setPurchaseOrders] = useState<PurchaseOrder[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyOrder, setBusyOrder] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [orderNumber, setOrderNumber] = useState("");
  const [sku, setSku] = useState("");
  const [warehouseCode, setWarehouseCode] = useState("ATL-01");
  const [quantity, setQuantity] = useState(1);
  const [poNumber, setPoNumber] = useState("");
  const [vendorName, setVendorName] = useState("");
  const [poSku, setPoSku] = useState("");
  const [poQuantity, setPoQuantity] = useState(10);
  const [receiptWarehouse, setReceiptWarehouse] = useState("ATL-01");

  const refresh = useCallback(async () => {
    try {
      const [stock, stockAlerts, history, customerOrders, vendorOrders] = await Promise.all([
        fetchAllPages<InventoryItem>("/inventory/page"),
        fetchAllPages<InventoryAlert>("/inventory/alerts/page?threshold=5"),
        api<PageResult<Movement>>("/inventory/movements/page?page=0&size=8"),
        fetchAllPages<CustomerOrder>("/orders/page"),
        fetchAllPages<PurchaseOrder>("/purchase-orders/page"),
      ]);
      setInventory(stock);
      setAlerts(stockAlerts);
      setMovements(history.content);
      setOrders(customerOrders);
      setPurchaseOrders(vendorOrders);
      setError("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to load DeviceFlow data");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!auth.isReady || (auth.enabled && !auth.isAuthenticated)) return;
    void refresh();
  }, [refresh, auth.enabled, auth.isAuthenticated, auth.isReady]);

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

  async function createPurchaseOrder(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    try {
      setBusyOrder("po-create");
      await api<PurchaseOrder>("/purchase-orders", {
        method: "POST",
        body: JSON.stringify({ orderNumber: poNumber, vendorName, lines: [{ sku: poSku, quantity: poQuantity }] }),
      });
      setPoNumber("");
      setVendorName("");
      setPoSku("");
      setPoQuantity(10);
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not create purchase order");
    } finally {
      setBusyOrder(null);
    }
  }

  async function purchaseOrderAction(order: PurchaseOrder, action: "acknowledge" | "receive", line?: PurchaseOrderLine) {
    try {
      setBusyOrder(order.orderNumber);
      if (action === "acknowledge") {
        await api(`/purchase-orders/${encodeURIComponent(order.orderNumber)}/acknowledge`, { method: "POST" });
      } else if (line) {
        await api("/vendor-events/receipts", {
          method: "POST",
          body: JSON.stringify({
            eventId: `RCPT-${order.orderNumber}-${line.sku}-${Date.now()}`,
            orderNumber: order.orderNumber,
            sku: line.sku,
            warehouseCode: receiptWarehouse,
            quantity: line.outstandingQuantity,
          }),
        });
      }
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : `Could not ${action} purchase order`);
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
        <div className="topbar-right"><span className="live-dot" /> Operations workspace <span className="version">API v1</span>{auth.enabled && (auth.isAuthenticated ? <><span className="version">{String(auth.user?.profile.preferred_username ?? "Signed in")}</span><button className="button button-secondary" onClick={() => void auth.logout()}>Sign out</button></> : <button className="button button-primary" onClick={() => void auth.login()} disabled={!auth.isReady}>Sign in</button>)}</div>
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

      {auth.enabled && !auth.isAuthenticated && <div className="panel" role="status"><strong>Sign in to access operations.</strong><p>DeviceFlow uses Keycloak OpenID Connect. Your API access is determined by your assigned role.</p></div>}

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

      <section className="panel procurement-panel">
        <PanelTitle title="Vendor procurement" subtitle="Create purchase orders, acknowledge vendors, and receive stock" action={<span className="count-pill">{purchaseOrders.length} purchase orders</span>} />
        <form className="order-form" onSubmit={createPurchaseOrder}>
          <div className="form-heading"><strong>Create a purchase order</strong><span>One SKU per purchase order entry</span></div>
          <div className="form-fields procurement-fields">
            <label>PO number<input value={poNumber} onChange={(e) => setPoNumber(e.target.value)} maxLength={48} placeholder="PO-1048" required /></label>
            <label>Vendor<input value={vendorName} onChange={(e) => setVendorName(e.target.value)} maxLength={120} placeholder="Acme Devices" required /></label>
            <label>SKU<input value={poSku} onChange={(e) => setPoSku(e.target.value)} maxLength={64} placeholder="PHONE-001" required /></label>
            <label>Qty<input type="number" min={1} value={poQuantity} onChange={(e) => setPoQuantity(Number(e.target.value))} required /></label>
            <button className="button button-primary" type="submit" disabled={busyOrder !== null}>{busyOrder === "po-create" ? "Creating…" : "Create PO"}</button>
          </div>
          <div className="receipt-warehouse"><label>Receiving warehouse<input value={receiptWarehouse} onChange={(e) => setReceiptWarehouse(e.target.value)} maxLength={32} required /></label><span>Applied when recording vendor receipts.</span></div>
        </form>
        {loading ? <Loading /> : purchaseOrders.length === 0 ? <Empty text="No purchase orders yet." /> : (
          <div className="purchase-order-list">{purchaseOrders.map((po) => (
            <article className="purchase-order" key={po.id}>
              <div className="purchase-order-heading">
                <div className="order-main"><strong>{po.orderNumber}</strong><span>{po.vendorName}</span></div>
                <span className={`status status-${po.status.toLowerCase().replaceAll("_", "-")}`}>{po.status.replaceAll("_", " ")}</span>
                {po.status === "CREATED" && <button className="text-button" disabled={busyOrder !== null} onClick={() => void purchaseOrderAction(po, "acknowledge")}>{busyOrder === po.orderNumber ? "Working…" : "Acknowledge"}</button>}
              </div>
              {po.lines.map((line) => (
                <div className="purchase-line" key={line.sku}>
                  <span>{line.sku}</span><span>{line.receivedQuantity} / {line.orderedQuantity} received</span>
                  <span>{line.outstandingQuantity} outstanding</span>
                  {(po.status === "ACKNOWLEDGED" || po.status === "PARTIALLY_RECEIVED") && line.outstandingQuantity > 0 &&
                    <button className="text-button" disabled={busyOrder !== null} onClick={() => void purchaseOrderAction(po, "receive", line)}>{busyOrder === po.orderNumber ? "Working…" : `Receive ${line.outstandingQuantity}`}</button>}
                </div>
              ))}
            </article>
          ))}</div>
        )}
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
