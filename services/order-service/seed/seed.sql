-- Demo orders. Customer ids: see services/customer-service/seed/seed.sql.
-- Order ids are fixed: the shipping seed refers to them.
-- Dates are relative to the day the script runs, so "last month" stays true. Rerun it in a new month.

INSERT INTO orders (id, customer_id, status, total, created_at, shipped_at)
SELECT v.id::uuid, v.customer_id::uuid, v.status, v.total, v.created_at, v.shipped_at
FROM (SELECT date_trunc('month', now()) AS this_month) AS m
    CROSS JOIN LATERAL (VALUES
        -- shipped last month
        ('d0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001', 'SHIPPED', 638.00,
         m.this_month - interval '1 month' + interval '3 days 12 hours', m.this_month - interval '1 month' + interval '5 days 12 hours'),
        ('d0000000-0000-0000-0000-000000000002', 'c0000000-0000-0000-0000-000000000001', 'SHIPPED', 418.00,
         m.this_month - interval '1 month' + interval '14 days 12 hours', m.this_month - interval '1 month' + interval '16 days 12 hours'),
        -- shipped two months ago
        ('d0000000-0000-0000-0000-000000000003', 'c0000000-0000-0000-0000-000000000001', 'SHIPPED', 389.00,
         m.this_month - interval '2 months' + interval '9 days 12 hours', m.this_month - interval '2 months' + interval '11 days 12 hours'),
        -- placed this month, not shipped yet
        ('d0000000-0000-0000-0000-000000000004', 'c0000000-0000-0000-0000-000000000001', 'PLACED', 159.00,
         greatest(m.this_month, now() - interval '2 days'), NULL::timestamptz),
        -- another customer, to show that each customer sees only their own orders
        ('d0000000-0000-0000-0000-000000000005', 'c0000000-0000-0000-0000-000000000002', 'SHIPPED', 69.00,
         m.this_month - interval '1 month' + interval '7 days 12 hours', m.this_month - interval '1 month' + interval '8 days 12 hours')
    ) AS v (id, customer_id, status, total, created_at, shipped_at)
ON CONFLICT (id) DO UPDATE
    SET status = EXCLUDED.status, created_at = EXCLUDED.created_at, shipped_at = EXCLUDED.shipped_at;

INSERT INTO order_items (id, order_id, line_no, sku, name, unit_price, quantity, line_total) VALUES
    ('e0000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001', 1, 'LNS-001', 'Aperture 35mm f/1.8 Prime', 549.00, 1, 549.00),
    ('e0000000-0000-0000-0000-000000000002', 'd0000000-0000-0000-0000-000000000001', 2, 'ACC-002', 'ClearView ND Filter Set 67mm', 89.00, 1, 89.00),
    ('e0000000-0000-0000-0000-000000000003', 'd0000000-0000-0000-0000-000000000002', 1, 'BAG-001', 'Summit Photo Backpack 25L', 189.00, 1, 189.00),
    ('e0000000-0000-0000-0000-000000000004', 'd0000000-0000-0000-0000-000000000002', 2, 'ACC-001', 'Summit Carbon Travel Tripod', 229.00, 1, 229.00),
    ('e0000000-0000-0000-0000-000000000005', 'd0000000-0000-0000-0000-000000000003', 1, 'APP-001', 'NorthPeak Hardshell Jacket', 219.00, 1, 219.00),
    ('e0000000-0000-0000-0000-000000000006', 'd0000000-0000-0000-0000-000000000003', 2, 'APP-003', 'WoolWise Merino Base Layer', 85.00, 2, 170.00),
    ('e0000000-0000-0000-0000-000000000007', 'd0000000-0000-0000-0000-000000000004', 1, 'VID-001', 'SteadyGo 3-Axis Gimbal', 159.00, 1, 159.00),
    ('e0000000-0000-0000-0000-000000000008', 'd0000000-0000-0000-0000-000000000005', 1, 'WAT-001', 'BlueFin Snorkel Set', 69.00, 1, 69.00)
ON CONFLICT (id) DO NOTHING;
