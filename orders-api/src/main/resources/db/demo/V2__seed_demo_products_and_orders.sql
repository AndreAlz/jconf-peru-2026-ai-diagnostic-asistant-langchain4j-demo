-- Datos de ejemplo para Docker Compose. Flyway aplica esta migración una sola vez.
INSERT INTO products (name, normalized_name) VALUES
    ('Monitor 4K de 27 pulgadas', 'monitor 4k de 27 pulgadas'),
    ('Teclado mecánico', 'teclado mecánico'),
    ('Mouse inalámbrico', 'mouse inalámbrico'),
    ('Auriculares Bluetooth', 'auriculares bluetooth'),
    ('Webcam Full HD', 'webcam full hd'),
    ('Soporte para portátil', 'soporte para portátil'),
    ('SSD externo 1 TB', 'ssd externo 1 tb')
ON CONFLICT (normalized_name) DO NOTHING;

DO $$
DECLARE
    sample RECORD;
    new_order_id BIGINT;
    created_time TIMESTAMPTZ;
BEGIN
    FOR sample IN
        SELECT * FROM (VALUES
            ('Monitor 4K de 27 pulgadas', 1),
            ('Teclado mecánico', 2),
            ('Mouse inalámbrico', 3),
            ('Auriculares Bluetooth', 1),
            ('Webcam Full HD', 2),
            ('Soporte para portátil', 1),
            ('SSD externo 1 TB', 2),
            ('Monitor 4K de 27 pulgadas', 2),
            ('Teclado mecánico', 1),
            ('SSD externo 1 TB', 1)
        ) AS samples(product_name, quantity)
    LOOP
        new_order_id := nextval('order_id_seq');
        created_time := clock_timestamp() - INTERVAL '4 seconds';

        INSERT INTO orders (id, product_id, quantity, status, created_at)
        SELECT new_order_id, id, sample.quantity, 'CONFIRMED', created_time
        FROM products
        WHERE normalized_name = lower(sample.product_name);

        INSERT INTO order_events (order_id, step, type, description, occurred_at) VALUES
            (new_order_id, 0, 'RECEIVED', 'Pedido recibido', created_time),
            (new_order_id, 1, 'INVENTORY_RESERVED', 'Inventario reservado', created_time + INTERVAL '1 second'),
            (new_order_id, 2, 'PAYMENT_AUTHORIZED', 'Pago autorizado', created_time + INTERVAL '2 seconds'),
            (new_order_id, 3, 'CONFIRMED', 'Pedido confirmado', created_time + INTERVAL '3 seconds');
    END LOOP;
END $$;
