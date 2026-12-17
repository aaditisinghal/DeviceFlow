import { expect, test, type Page, type Route } from "@playwright/test";

type Order = {
  id: number;
  orderNumber: string;
  status: "RESERVED" | "SHIPPED" | "CANCELLED";
  createdAt: string;
  lines: { sku: string; warehouseCode: string; quantity: number }[];
};

type PurchaseOrder = {
  id: number;
  orderNumber: string;
  vendorName: string;
  status: "CREATED" | "ACKNOWLEDGED" | "PARTIALLY_RECEIVED" | "RECEIVED";
  createdAt: string;
  lines: { sku: string; orderedQuantity: number; receivedQuantity: number; outstandingQuantity: number }[];
};

async function mockOperationsApi(page: Page) {
  const orders: Order[] = [];
  const purchaseOrders: PurchaseOrder[] = [];

  await page.route("**/api/v1/**", async (route: Route) => {
    const request = route.request();
    const path = new URL(request.url()).pathname.replace("/api/v1", "");
    const method = request.method();

    if (method === "GET" && path === "/inventory/page") {
      return route.fulfill({ json: { content: [
        { id: 1, sku: "PHONE-001", warehouseCode: "ATL-01", onHand: 12, reserved: 2, available: 10, updatedAt: "2026-01-01T12:00:00Z" },
      ], page: 0, size: 100, totalElements: 1, totalPages: 1, first: true, last: true } });
    }
    if (method === "GET" && path.startsWith("/inventory/alerts/page")) {
      return route.fulfill({ json: { content: [], page: 0, size: 100, totalElements: 0, totalPages: 0, first: true, last: true } });
    }
    if (method === "GET" && path.startsWith("/inventory/movements/page")) {
      return route.fulfill({ json: { content: [
        { id: 1, sku: "PHONE-001", warehouseCode: "ATL-01", movementType: "RECEIPT", quantity: 12, onHandBefore: 0, onHandAfter: 12, reservedBefore: 0, reservedAfter: 0, referenceId: "PO-1", occurredAt: "2026-01-01T12:00:00Z" },
      ], page: 0, size: 8, totalElements: 1, totalPages: 1, first: true, last: true } });
    }
    if (method === "GET" && path === "/orders/page") {
      return route.fulfill({ json: { content: orders, page: 0, size: 100, totalElements: orders.length, totalPages: orders.length ? 1 : 0, first: true, last: true } });
    }
    if (method === "GET" && path === "/purchase-orders/page") {
      return route.fulfill({ json: { content: purchaseOrders, page: 0, size: 100, totalElements: purchaseOrders.length, totalPages: purchaseOrders.length ? 1 : 0, first: true, last: true } });
    }
    if (method === "POST" && path === "/orders") {
      const body = request.postDataJSON() as { orderNumber: string; lines: Order["lines"] };
      const order: Order = { id: orders.length + 1, orderNumber: body.orderNumber, status: "RESERVED", createdAt: "2026-01-01T12:00:00Z", lines: body.lines };
      orders.unshift(order);
      return route.fulfill({ status: 201, json: order });
    }
    if (method === "POST" && /^\/orders\/[^/]+\/shipments$/.test(path)) {
      const orderNumber = decodeURIComponent(path.split("/")[2]);
      const order = orders.find((item) => item.orderNumber === orderNumber);
      if (!order) return route.fulfill({ status: 404, json: { message: "Order not found" } });
      order.status = "SHIPPED";
      return route.fulfill({ status: 201, json: { shipmentNumber: "SHP-" + orderNumber, orderNumber } });
    }
    if (method === "POST" && /^\/orders\/[^/]+\/cancel$/.test(path)) {
      const orderNumber = decodeURIComponent(path.split("/")[2]);
      const order = orders.find((item) => item.orderNumber === orderNumber);
      if (!order) return route.fulfill({ status: 404, json: { message: "Order not found" } });
      order.status = "CANCELLED";
      return route.fulfill({ status: 200, json: order });
    }
    if (method === "POST" && path === "/purchase-orders") {
      const body = request.postDataJSON() as { orderNumber: string; vendorName: string; lines: { sku: string; quantity: number }[] };
      const po: PurchaseOrder = {
        id: purchaseOrders.length + 1, orderNumber: body.orderNumber, vendorName: body.vendorName,
        status: "CREATED", createdAt: "2026-01-01T12:00:00Z",
        lines: body.lines.map((line) => ({ sku: line.sku, orderedQuantity: line.quantity, receivedQuantity: 0, outstandingQuantity: line.quantity })),
      };
      purchaseOrders.unshift(po);
      return route.fulfill({ status: 201, json: po });
    }
    if (method === "POST" && /^\/purchase-orders\/[^/]+\/acknowledge$/.test(path)) {
      const orderNumber = decodeURIComponent(path.split("/")[2]);
      const po = purchaseOrders.find((item) => item.orderNumber === orderNumber);
      if (!po) return route.fulfill({ status: 404, json: { message: "Purchase order not found" } });
      po.status = "ACKNOWLEDGED";
      return route.fulfill({ status: 200, json: po });
    }
    if (method === "POST" && path === "/vendor-events/receipts") {
      const body = request.postDataJSON() as { orderNumber: string; sku: string; quantity: number };
      const po = purchaseOrders.find((item) => item.orderNumber === body.orderNumber);
      const line = po?.lines.find((item) => item.sku === body.sku);
      if (!po || !line) return route.fulfill({ status: 404, json: { message: "Purchase order line not found" } });
      line.receivedQuantity += body.quantity;
      line.outstandingQuantity -= body.quantity;
      po.status = line.outstandingQuantity === 0 ? "RECEIVED" : "PARTIALLY_RECEIVED";
      return route.fulfill({ status: 200, json: { duplicate: false } });
    }
    return route.fulfill({ status: 404, json: { message: `Unhandled mock API route: ${method} ${path}` } });
  });
}

test.beforeEach(async ({ page }) => {
  await mockOperationsApi(page);
  await page.goto("/");
});

test("shows inventory health and recent activity", async ({ page }) => {
  await expect(page.getByRole("heading", { name: "Operations overview" })).toBeVisible();
  await expect(page.locator(".inventory-panel").getByText("PHONE-001")).toBeVisible();
  await expect(page.getByText("Units on hand")).toBeVisible();
  await expect(page.getByText("Inventory activity")).toBeVisible();
  await expect(page.getByText("RECEIPT", { exact: true })).toBeVisible();
});

test("creates a customer order and ships the reservation", async ({ page }) => {
  await page.getByLabel("Order number").fill("ORD-E2E-100");
  await page.getByLabel("SKU", { exact: true }).first().fill("PHONE-001");
  await page.getByLabel("Warehouse", { exact: true }).fill("ATL-01");
  await page.getByLabel("Qty").first().fill("2");
  await page.getByRole("button", { name: "Reserve stock" }).click();

  const order = page.locator(".order-row").filter({ hasText: "ORD-E2E-100" });
  await expect(order).toContainText("RESERVED");
  await order.getByRole("button", { name: "Ship" }).click();
  await expect(order).toContainText("SHIPPED");
  await expect(order.getByRole("button", { name: "Ship" })).toHaveCount(0);
});


test("cancels a customer order and releases its reservation", async ({ page }) => {
  await page.getByLabel("Order number").fill("ORD-E2E-101");
  await page.getByLabel("SKU", { exact: true }).first().fill("PHONE-001");
  await page.getByLabel("Warehouse", { exact: true }).fill("ATL-01");
  await page.getByLabel("Qty").first().fill("1");
  await page.getByRole("button", { name: "Reserve stock" }).click();

  const order = page.locator(".order-row").filter({ hasText: "ORD-E2E-101" });
  await expect(order).toContainText("RESERVED");
  await order.getByRole("button", { name: "Cancel" }).click();
  await expect(order).toContainText("CANCELLED");
  await expect(order.getByRole("button", { name: "Cancel" })).toHaveCount(0);
});

test("creates, acknowledges, and receives a purchase order", async ({ page }) => {
  await page.getByLabel("PO number").fill("PO-E2E-100");
  await page.getByLabel("Vendor").fill("Acme Devices");
  await page.getByLabel("SKU", { exact: true }).nth(1).fill("PHONE-001");
  await page.getByLabel("Qty").nth(1).fill("4");
  await page.getByRole("button", { name: "Create PO" }).click();

  const po = page.locator(".procurement-panel .order-row").filter({ hasText: "PO-E2E-100" });
  await expect(po).toContainText("CREATED");
  await po.getByRole("button", { name: "Acknowledge" }).click();
  await expect(po).toContainText("ACKNOWLEDGED");
  await po.getByRole("button", { name: "Receive" }).click();
  await expect(po).toContainText("RECEIVED");
  await expect(po).toContainText("PHONE-001 4/4");
});
