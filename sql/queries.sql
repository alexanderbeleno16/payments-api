-- Total paid by credit number.
SELECT
    numero_credito,
    SUM(valor) AS total_pagado
FROM payments
GROUP BY numero_credito
ORDER BY numero_credito;

-- Top 5 credits by total paid in an inclusive date range.
-- Replace the example start and end dates as needed.
SELECT
    numero_credito,
    SUM(valor) AS total_pagado
FROM payments
WHERE fecha BETWEEN DATE '2026-01-01' AND DATE '2026-12-31'
GROUP BY numero_credito
ORDER BY total_pagado DESC, numero_credito ASC
LIMIT 5;
