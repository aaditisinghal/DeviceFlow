import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from "react";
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

export default function App() {
  const auth = useAuth();
  const canAccess = !auth.enabled || auth.isAuthenticated;
  const refreshVersion = useRef(0);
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
    const requestVersion = ++refreshVersion.current;
    setLoading(true);
    try {
      const [stock, stockAlerts, history, customerOrders, vendorOrders] = await Promise.all([
        fetchAllPages<InventoryItem>("/inventory/page"),
        fetchAllPages<InventoryAlert>("/inventory/alerts/page?threshold=5"),
        api<PageResult<Movement>>("/inventory/movements/page?page=0&size=8"),
        fetchAllPages<CustomerOrder>("/orders/page"),
        fetchAllPages<PurchaseOrder>("/purchase-orders/page"),
      ]);
      if (requestVersion !== refreshVersion.current) return;
      setInventory(stock);
      setAlerts(stockAlerts);
      setMovements(history.content);
      setOrders(customerOrders);
      setPurchaseOrders(vendorOrders);
      setError("");
    } catch (err) {
      if (requestVersion === refreshVersion.current) {
        setError(err instanceof Error ? err.message : "Unable to load DeviceFlow data");
      }
    } finally {
      if (requestVersion === refreshVersion.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!auth.isReady) return;
    if (auth.enabled && !auth.isAuthenticated) {
      refreshVersion.current += 1;
      setInventory([]);
      setAlerts([]);
      setMovements([]);
      setOrders([]);
      setPurchaseOrders([]);
      setError("");
      setLoading(false);
      return;
    }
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
            eventId: `RCPT-${order.id}-${line.sku}`,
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
        <button className="button button-secondary" onClick={() => void refresh()} disabled={loading || !canAccess}>
          <span aria-hidden="true">↻</span> Refresh data
        </button>
      </section>

      {error && <div className="error-banner" role="alert"><span>{error}</span><button onClick={() => setError("")}>Dismiss</button></div>}

      {auth.enabled && !auth.isAuthenticated && <div className="panel" role="status"><strong>Sign in to access operations.</strong><p>DeviceFlow uses Keycloak OpenID Connect. Your API access is determined by your assigned role.</p></div>}

      <section className="metric-grid" aria-label="Operations summary">
        <Metric label="Units on hand" value={totals.units} note={`${inventory.length} SKU / warehouse records`} icon="▦" />
        <Metric label="Reserved units" value={totals.reserved} note="Committed to customer orders" icon="◷" />
        <Metric label="Available units" value={totals.available} note="Ready to promise" icon="↗" />
        <Metric label="Open orders" value={totals.activeOrders} note="Awaiting fulfillment" icon="▤" />
      </section>

      <section className="content-grid">
        <div className="panel inventory-panel">
          <PanelHeading title="Inventory" eyebrow="STOCK POSITION" detail="Current quantity by SKU and warehouse" />
          {loading ? <Loading /> : <table><thead><tr><th>SKU</th><th>Warehouse</th><th>On hand</th><th>Reserved</th><th>Available</th><th>Updated</th></tr></thead><tbody>
            {inventory.map((item) => <tr key={item.id}><td className="sku">{item.sku}</td><td>{item.warehouseCode}</td><td>{item.onHand}</td><td>{item.reserved}</td><td><strong>{item.available}</strong></td><td>{formatDate(item.updatedAt)}</td></tr>)}
            {!inventory.length && <tr><td colSpan={6} className="empty">No inventory records yet.</td></tr>}
          </tbody></table>}
        </div>
        <div className="panel alerts-panel">
          <PanelHeading title="Stock alerts" eyebrow="NEEDS ATTENTION" detail="Items at or below the alert threshold" />
          {loading ? <Loading /> : alerts.length ? <ul className="alert-list">{alerts.map((alert) => <li key={`${alert.sku}-${alert.warehouseCode}`}><span className={alert.severity === "OUT_OF_STOCK" ? "alert-critical" : "alert-warning"}>{alert.severity === "OUT_OF_STOCK" ? "Out of stock" : "Low stock"}</span><strong>{alert.sku}</strong><small>{alert.warehouseCode} · {alert.available} available</small></li>)}</ul> : <p className="empty">No stock alerts.</p>}
        </div>
      </section>

      <section className="content-grid lower-grid">
        <div className="panel orders-panel">
          <PanelHeading title="Customer orders" eyebrow="FULFILLMENT" detail="Reserve, ship, or cancel customer demand" />
          <form className="inline-form" onSubmit={createOrder}>
            <label>Order number<input required value={orderNumber} onChange={(event) => setOrderNumber(event.target.value)} /></label>
            <label>SKU<input required value={sku} onChange={(event) => setSku(event.target.value)} /></label>
            <label>Warehouse<input required value={warehouseCode} onChange={(event) => setWarehouseCode(event.target.value)} /></label>
            <label>Qty<input type="number" min="1" required value={quantity} onChange={(event) => setQuantity(Number(event.target.value))} /></label>
            <button className="button button-primary" disabled={busyOrder === "create" || !canAccess}>Reserve stock</button>
          </form>
          <div className="order-list">{orders.map((order) => <div className="order-row" key={order.id}><div><strong>{order.orderNumber}</strong><small>{order.lines.map((line) => `${line.sku} × ${line.quantity}`).join(", ")}</small></div><span className={`status status-${order.status.toLowerCase()}`}>{order.status}</span><div className="row-actions">{order.status === "RESERVED" && <><button className="button button-secondary" disabled={busyOrder === order.orderNumber || !canAccess} onClick={() => void orderAction(order, "ship")}>Ship</button><button className="button button-danger" disabled={busyOrder === order.orderNumber || !canAccess} onClick={() => void orderAction(order, "cancel")}>Cancel</button></>}</div></div>)}</div>
        </div>
        <div className="panel procurement-panel">
          <PanelHeading title="Vendor procurement" eyebrow="REPLENISHMENT" detail="Create purchase orders and receive stock" />
          <form className="inline-form procurement-form" onSubmit={createPurchaseOrder}>
            <label>PO number<input required value={poNumber} onChange={(event) => setPoNumber(event.target.value)} /></label>
            <label>Vendor<input required value={vendorName} onChange={(event) => setVendorName(event.target.value)} /></label>
            <label>SKU<input required value={poSku} onChange={(event) => setPoSku(event.target.value)} /></label>
            <label>Qty<input type="number" min="1" required value={poQuantity} onChange={(event) => setPoQuantity(Number(event.target.value))} /></label>
            <button className="button button-primary" disabled={busyOrder === "po-create" || !canAccess}>Create PO</button>
          </form>
          <label className="warehouse-select">Receive into warehouse<input value={receiptWarehouse} onChange={(event) => setReceiptWarehouse(event.target.value)} /></label>
          <div className="order-list">{purchaseOrders.map((order) => <div className="order-row" key={order.id}><div><strong>{order.orderNumber}</strong><small>{order.vendorName} · {order.lines.map((line) => `${line.sku} ${line.receivedQuantity}/${line.orderedQuantity}`).join(", ")}</small></div><span className={`status status-${order.status.toLowerCase()}`}>{order.status}</span><div className="row-actions">{order.status === "CREATED" && <button className="button button-secondary" disabled={busyOrder === order.orderNumber || !canAccess} onClick={() => void purchaseOrderAction(order, "acknowledge")}>Acknowledge</button>}{order.lines.some((line) => line.outstandingQuantity > 0) && order.status !== "CREATED" && <button className="button button-secondary" disabled={busyOrder === order.orderNumber || !canAccess} onClick={() => void purchaseOrderAction(order, "receive", order.lines.find((line) => line.outstandingQuantity > 0))}>Receive</button>}</div></div>)}</div>
        </div>
      </section>

      <section className="panel activity-panel">
        <PanelHeading title="Inventory activity" eyebrow="AUDIT TRAIL" detail="Latest stock movements with before-and-after balances" />
        {loading ? <Loading /> : <table><thead><tr><th>Time</th><th>SKU</th><th>Warehouse</th><th>Movement</th><th>Quantity</th><th>On hand</th><th>Reserved</th><th>Reference</th></tr></thead><tbody>
          {movements.map((movement) => <tr key={movement.id}><td>{formatDate(movement.occurredAt)}</td><td className="sku">{movement.sku}</td><td>{movement.warehouseCode}</td><td>{movement.movementType}</td><td>{movement.quantity}</td><td>{movement.onHandBefore} → {movement.onHandAfter}</td><td>{movement.reservedBefore} → {movement.reservedAfter}</td><td>{movement.referenceId ?? "—"}</td></tr>)}
          {!movements.length && <tr><td colSpan={8} className="empty">No inventory activity yet.</td></tr>}
        </tbody></table>}
      </section>
    </main>
  );
}

function Metric({ label, value, note, icon }: { label: string; value: number; note: string; icon: string }) {
  return <article className="metric-card"><div className="metric-top"><span>{label}</span><span className="metric-icon">{icon}</span></div><strong>{value.toLocaleString()}</strong><small>{note}</small></article>;
}
function PanelHeading({ title, eyebrow, detail }: { title: string; eyebrow: string; detail: string }) {
  return <div className="panel-heading"><div><p className="eyebrow">{eyebrow}</p><h2>{title}</h2></div><span>{detail}</span></div>;
}
function Loading() { return <p className="empty">Loading operational data…</p>; }
