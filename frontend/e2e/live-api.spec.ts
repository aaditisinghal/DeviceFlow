import { expect, test } from "@playwright/test";

test("uses the live API and database for receipt, reservation, and shipment", async ({ page, request }) => {
  // Playwright retries share the same database, so each attempt needs isolated records.
  const runId = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  const sku = `LIVE-E2E-${runId}`;
  const warehouseCode = "ATL-LIVE";
  const orderNumber = `ORD-LIVE-${runId}`;

  const receipt = await request.post("http://127.0.0.1:8080/api/v1/inventory/receipts", {
    data: { sku, warehouseCode, quantity: 7 },
  });
  expect(receipt.status()).toBe(201);
  expect((await receipt.json()).available).toBe(7);

  await page.goto("/");
  await expect(page.locator(".inventory-panel").getByText(sku)).toBeVisible();

  await page.getByLabel("Order number").fill(orderNumber);
  await page.getByLabel("SKU", { exact: true }).first().fill(sku);
  await page.getByLabel("Warehouse", { exact: true }).fill(warehouseCode);
  await page.getByLabel("Qty").first().fill("3");
  await page.getByRole("button", { name: "Reserve stock" }).click();

  const order = page.locator(".order-row").filter({ hasText: orderNumber });
  await expect(order).toContainText("RESERVED");
  await expect(order).toBeVisible();
  await expect(page.locator(".inventory-panel").getByRole("row", { name: sku })
    .getByRole("cell", { name: "4", exact: true })).toBeVisible();

  const shipmentResponsePromise = page.waitForResponse((response) =>
    response.url().includes(`/api/v1/orders/${encodeURIComponent(orderNumber)}/shipments`)
    && response.request().method() === "POST",
  );
  await order.getByRole("button", { name: "Ship" }).click();
  const shipmentResponse = await shipmentResponsePromise;
  expect(shipmentResponse.status()).toBe(201);
  await expect(order).toContainText("SHIPPED");
  const createdShipment = await shipmentResponse.json();

  const inventory = await request.get(`http://127.0.0.1:8080/api/v1/inventory/${sku}?warehouse=${warehouseCode}`);
  expect(inventory.ok()).toBeTruthy();
  const finalStock = await inventory.json();
  expect(finalStock.onHand).toBe(4);
  expect(finalStock.reserved).toBe(0);
  expect(finalStock.available).toBe(4);

  const shipment = await request.get(
    `http://127.0.0.1:8080/api/v1/shipments/${encodeURIComponent(createdShipment.shipmentNumber)}`,
  );
  expect(shipment.status(), await shipment.text()).toBe(200);
  expect((await shipment.json()).orderStatus).toBe("SHIPPED");
});
