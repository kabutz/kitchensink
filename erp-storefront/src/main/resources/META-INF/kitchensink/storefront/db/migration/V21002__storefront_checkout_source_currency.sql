-- SPDX-License-Identifier: AGPL-3.0-or-later
-- AI-generated educational example. Not production software.

ALTER TABLE storefront_checkout ADD source_currency CHAR(3);

UPDATE storefront_checkout sc
SET source_currency = COALESCE(
    (SELECT book.currency
     FROM pricing_price_book book
     WHERE book.entity_id = sc.entity_id
       AND book.id = sc.price_book_id),
    sc.currency
);

ALTER TABLE storefront_checkout ALTER COLUMN source_currency SET NOT NULL;
