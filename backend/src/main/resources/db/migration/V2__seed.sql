-- StockPulse seed data (brief, Addendum A)
INSERT INTO products (id, sku, name, category, current_price, stock_level, reorder_threshold, demand_velocity, status) VALUES
  ('PRD-001', 'SKU-ELEC-001', 'Wireless Earbuds Pro',     'ELECTRONICS', 79.99,  45, 20, 3,  'ACTIVE'),
  ('PRD-002', 'SKU-ELEC-002', 'USB-C Hub 7-Port',         'ELECTRONICS', 34.99, 120, 30, 1,  'ACTIVE'),
  ('PRD-003', 'SKU-APP-001',  'Organic Cotton T-Shirt',   'APPAREL',     24.99,   8, 15, 12, 'PRICE_REVIEW_PENDING'),
  ('PRD-004', 'SKU-APP-002',  'Running Shorts — Navy',    'APPAREL',     39.99,  55, 20, 2,  'ACTIVE'),
  ('PRD-005', 'SKU-HOME-001', 'Ceramic Pour-Over Set',    'HOME',        49.99,  22, 10, 4,  'ACTIVE'),
  ('PRD-006', 'SKU-HOME-002', 'LED Desk Lamp — Dimmable', 'HOME',        59.99,   0, 15, 0,  'OUT_OF_STOCK'),
  ('PRD-007', 'SKU-ELEC-003', 'Portable Charger 20K',     'ELECTRONICS', 44.99,  18, 25, 8,  'ACTIVE'),
  ('PRD-008', 'SKU-APP-003',  'Hoodie — Heather Grey',    'APPAREL',     54.99,  11, 12, 15, 'ACTIVE');

-- PRD-003: stock 8 < threshold 15, flagged for review with nothing queued; the startup
--          reconciler queues INITIAL suggestions for it. The next order fires INVENTORY_LOW.
-- PRD-008: stock 11 < threshold 12, velocity 15 vs apparel peer average 7 → spike at > 21
--          (spike multiplier 3). About 7 simulated orders cross it.
