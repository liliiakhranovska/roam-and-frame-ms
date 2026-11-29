-- Shipments of the demo orders in services/order-service/seed/seed.sql.

INSERT INTO shipments (id, order_id, customer_id, status, tracking_number, created_at)
SELECT v.id::uuid, v.order_id::uuid, v.customer_id::uuid, v.status, v.tracking_number, v.created_at
FROM (SELECT date_trunc('month', now()) AS this_month) AS m
    CROSS JOIN LATERAL (VALUES
        ('a0000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001',
         'SHIPPED', 'TRK-1000000001', m.this_month - interval '1 month' + interval '3 days 12 hours'),
        ('a0000000-0000-0000-0000-000000000002', 'd0000000-0000-0000-0000-000000000002', 'c0000000-0000-0000-0000-000000000001',
         'SHIPPED', 'TRK-1000000002', m.this_month - interval '1 month' + interval '14 days 12 hours'),
        ('a0000000-0000-0000-0000-000000000003', 'd0000000-0000-0000-0000-000000000003', 'c0000000-0000-0000-0000-000000000001',
         'SHIPPED', 'TRK-1000000003', m.this_month - interval '2 months' + interval '9 days 12 hours'),
        ('a0000000-0000-0000-0000-000000000004', 'd0000000-0000-0000-0000-000000000004', 'c0000000-0000-0000-0000-000000000001',
         'INITIATED', 'TRK-1000000004', greatest(m.this_month, now() - interval '2 days')),
        ('a0000000-0000-0000-0000-000000000005', 'd0000000-0000-0000-0000-000000000005', 'c0000000-0000-0000-0000-000000000002',
         'SHIPPED', 'TRK-1000000005', m.this_month - interval '1 month' + interval '7 days 12 hours')
    ) AS v (id, order_id, customer_id, status, tracking_number, created_at)
ON CONFLICT (order_id) DO UPDATE
    SET status = EXCLUDED.status, created_at = EXCLUDED.created_at;
