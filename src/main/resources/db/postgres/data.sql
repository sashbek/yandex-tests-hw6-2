-- Идемпотентный демонстрационный набор промокодов.
-- Повторный запуск приложения не должен ломать уже существующие записи.
INSERT INTO promo_codes
  (code, discount_type, discount_value, valid_from, valid_to,
   min_order_amount, total_usage_limit, one_per_user, incompatible_with_discounts)
VALUES
  ('PERCENT15', 'PERCENT', 15.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, FALSE, FALSE),

  ('FIXED500', 'FIXED', 500.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, FALSE, FALSE),

  ('LIMIT1', 'PERCENT', 15.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, 1, FALSE, FALSE),

  ('ONCE', 'PERCENT', 10.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, TRUE, FALSE),

  ('INCOMPAT', 'PERCENT', 10.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, FALSE, TRUE),

  ('MIN10', 'PERCENT', 10.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   10.00, 1, FALSE, FALSE),

  ('EXPIRED', 'PERCENT', 10.00,
   NOW() - INTERVAL '2 days', NOW() - INTERVAL '1 day',
   NULL, NULL, FALSE, FALSE),

  ('FUTURE', 'PERCENT', 10.00,
   NOW() + INTERVAL '1 day', NOW() + INTERVAL '2 days',
   NULL, NULL, FALSE, FALSE)
ON CONFLICT (code) DO NOTHING;
