import { expect, test } from "@playwright/test";

test("uses the live API and database for receipt, reservation, and shipment", async ({ page, request }) => {
  const sku = "LIVE-E2E-PHONE";
  const warehouseCode = "ATL-LIVE";
  const orderNumber = "ORD-LIVE-E2E-001";
  const shipmentNumber = `SHP-${orderNumber}`;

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
  await expect(page.locator(".inventory-panel").getByText("4", { exact: true })).toBeVisible();

  await order.getByRole("button", { name: "Ship" }).click();
  await expect(order).toContainText("SHIPPED");

  const inventory = await request.get(`http://127.0.0.1:8080/api/v1/inventory/${sku}?warehouse=${warehouseCode}`);
  expect(inventory.ok()).toBeTruthy();
  const finalStock = await inventory.json();
  expect(finalStock.onHand).toBe(4);
  expect(finalStock.reserved).toBe(0);
  expect(finalStock.available).toBe(4);

  const shipment = await request.get(`http://127.0.0.1:8080/api/v1/shipments/${shipmentNumber}`);
  expect(shipment.ok()).toBeTruthy();
  expect((await shipment.json()).orderStatus).toBe("SHIPPED");
});
