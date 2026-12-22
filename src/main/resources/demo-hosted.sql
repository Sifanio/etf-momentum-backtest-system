-- Synthetic prices used by the existing sample-check backtest.
INSERT INTO daily_bar (code, trade_date, open, high, low, close, volume, amount)
SELECT 'DEMO_A', sample.trade_date, sample.open, sample.high, sample.low, sample.close, 100000, sample.amount
FROM (VALUES
    (DATE '2025-03-03', 10, 10, 10, 10, 1000000),
    (DATE '2025-03-04', 10, 10, 10, 10, 1000000),
    (DATE '2025-03-05', 10, 10, 10, 10, 1000000),
    (DATE '2025-03-06', 10, 10, 10, 10, 1000000),
    (DATE '2025-03-07', 10, 12, 12, 12, 1200000),
    (DATE '2025-03-10', 12, 12, 12, 12, 1200000),
    (DATE '2025-03-11', 12, 12, 11, 11, 1100000),
    (DATE '2025-03-12', 11, 11, 11, 11, 1100000)
) AS sample(trade_date, open, high, low, close, amount)
WHERE NOT EXISTS (
    SELECT 1 FROM daily_bar b WHERE b.code = 'DEMO_A' AND b.trade_date = sample.trade_date
);
