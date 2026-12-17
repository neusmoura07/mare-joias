-- V13: Adiciona cor/banho opcional às variações de produto e ao snapshot dos itens do pedido

ALTER TABLE product_sizes ADD COLUMN color VARCHAR(50);

ALTER TABLE order_items ADD COLUMN color VARCHAR(50);
