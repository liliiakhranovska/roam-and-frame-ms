-- Demo cart of lily.swan@gmail.com. Names and prices come from Catalog when the cart is read.

INSERT INTO cart_items (customer_id, sku, quantity) VALUES
    ('c0000000-0000-0000-0000-000000000001', 'ACC-003', 2),
    ('c0000000-0000-0000-0000-000000000001', 'SHO-002', 1),
    ('c0000000-0000-0000-0000-000000000001', 'WAT-003', 1)
ON CONFLICT (customer_id, sku) DO UPDATE SET quantity = EXCLUDED.quantity;
