import { expect, test } from "@playwright/test";

test("reserves and ships inventory through the live API and dashboard", async ({ page, request }) => {
  const suffix = Date.now().toString();
  const sku = `LIVE-${suffix}`;
  const warehouseCode = "ATL-E2E";
  const orderNumber = `LIVE-ORD-${suffix}`;

  const receipt = await request.post("http://127.0.0.1:8080/api/v1/inventory/receipts", {
    data: { sku, warehouseCode, quantity: 10 },
  });
  expect(receipt.status()).toBe(201);

  await page.goto("/");
  const inventoryRow = page.locator(".inventory-panel tbody tr").filter({ hasText: sku });
  await expect(inventoryRow).toContainText("10");

  await page.getByLabel("Order number").fill(orderNumber);
  await page.getByLabel("SKU", { exact: true }).first().fill(sku);
  await page.getByLabel("Warehouse", { exact: true }).fill(warehouseCode);
  await page.getByLabel("Qty").first().fill("2");
  await page.getByRole("button", { name: "Reserve stock" }).click();

  const order = page.locator(".order-row").filter({ hasText: orderNumber });
  await expect(order).toContainText("RESERVED");
  await order.getByRole("button", { name: "Ship" }).click();
  await expect(order).toContainText("SHIPPED");

  const inventoryResponse = await request.get(
    `http://127.0.0.1:8080/api/v1/inventory/${encodeURIComponent(sku)}?warehouse=${encodeURIComponent(warehouseCode)}`,
  );
  expect(inventoryResponse.ok()).toBeTruthy();
  const inventory = await inventoryResponse.json() as { onHand: number; reserved: number; available: number };
  expect(inventory).toMatchObject({ onHand: 8, reserved: 0, available: 8 });
});
