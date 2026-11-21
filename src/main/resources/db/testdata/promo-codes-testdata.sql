-- Базовый PERCENT
INSERT INTO promo_codes
  (code, discount_type, discount_value, valid_from, valid_to,
   min_order_amount, total_usage_limit, one_per_user, incompatible_with_discounts)
VALUES
  ('PERCENT15', 'PERCENT', 15.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, FALSE, FALSE),

  -- FIXED с кэпом (U3)
  ('FIXED500', 'FIXED', 500.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, FALSE, FALSE),

  -- Лимит 1 (U7, A3, S2)
  ('LIMIT1', 'PERCENT', 15.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, 1, FALSE, FALSE),

  -- Один раз на пользователя (U8, A2, S3)
  ('ONCE', 'PERCENT', 10.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, TRUE, FALSE),

  -- Несовместим со скидками (U9, S1)
  ('INCOMPAT', 'PERCENT', 10.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   NULL, NULL, FALSE, TRUE),

  -- Минимум 10 (U4, S2)
  ('MIN10', 'PERCENT', 10.00,
   NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
   10.00, 1, FALSE, FALSE),

  -- Просрочен (U5)
  ('EXPIRED', 'PERCENT', 10.00,
   NOW() - INTERVAL '2 days', NOW() - INTERVAL '1 day',
   NULL, NULL, FALSE, FALSE),

  -- Ещё не начался
  ('FUTURE', 'PERCENT', 10.00,
   NOW() + INTERVAL '1 day', NOW() + INTERVAL '2 days',
   NULL, NULL, FALSE, FALSE);