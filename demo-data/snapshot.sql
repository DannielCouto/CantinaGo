-- SCRUM-1286 (D4): what generate.py needs from the database, as one JSON document (psql -At).
-- Money as text, so no float rounding. "busy" is the real activity of the last six weeks, which the
-- synthetic history must not overlap; "paid_weeks" the real weekly payouts that will survive the
-- cleanup. k6 accounts (k6-...@ua.test) never get a synthetic history.
WITH accounts AS (
  SELECT u.id, r.role FROM users u JOIN user_roles r ON r.user_id = u.id
  WHERE u.email LIKE '%@ua.test' AND u.email !~ '^k6-'
)
SELECT json_build_object(
  'usage_rules', (SELECT json_build_object(
      'max_rental_minutes', max_rental_minutes, 'deposit', deposit::text,
      'overtime_block_minutes', overtime_block_minutes, 'overtime_block_price', overtime_block_price::text,
      'sla_normal_hours', sla_normal_hours, 'sla_critical_hours', sla_critical_hours)
    FROM usage_rules WHERE id = 1),
  'order_rules', (SELECT json_build_object(
      'campus_fee', campus_fee::text, 'address_fee', address_fee::text, 'min_lead_minutes', min_lead_minutes,
      'campus_latitude', campus_latitude, 'campus_longitude', campus_longitude,
      'service_radius_km', service_radius_km::text)
    FROM order_rules WHERE id = 1),
  'users', (SELECT json_object_agg(role, ids) FROM (
      SELECT role, json_agg(id ORDER BY id) AS ids FROM accounts
      WHERE role IN ('COURIER', 'CUSTOMER', 'TECHNICIAN', 'MANAGER', 'OPERATOR') GROUP BY role) g),
  'vendors', (SELECT json_agg(json_build_object(
      'id', v.id, 'name', v.name,
      'hours', (SELECT coalesce(json_agg(json_build_array(to_char(h.opens_at, 'HH24:MI'), to_char(h.closes_at, 'HH24:MI'))
                                ORDER BY h.opens_at), '[]') FROM vendor_hours h WHERE h.vendor_id = v.id),
      'order_hours', (SELECT coalesce(json_agg(json_build_array(to_char(h.opens_at, 'HH24:MI'), to_char(h.closes_at, 'HH24:MI'))
                                      ORDER BY h.opens_at), '[]') FROM vendor_order_hours h WHERE h.vendor_id = v.id),
      'products', (SELECT coalesce(json_agg(json_build_object(
                     'id', p.id, 'name', p.name, 'price', p.price::text,
                     'weekdays', (SELECT coalesce(json_agg(d.weekday ORDER BY d.weekday), '[]')
                                  FROM product_days d WHERE d.product_id = p.id)) ORDER BY p.id), '[]')
                   FROM products p WHERE p.vendor_id = v.id)) ORDER BY v.id)
    FROM vendors v),
  'buildings', (SELECT json_agg(json_build_object(
      'id', b.id, 'name', b.name, 'latitude', b.latitude, 'longitude', b.longitude,
      'rooms', (SELECT coalesce(json_agg(r.room ORDER BY r.position), '[]') FROM building_rooms r
                WHERE r.building_id = b.id)) ORDER BY b.id)
    FROM buildings b),
  'ebikes', (SELECT json_agg(json_build_object('id', id, 'code', code) ORDER BY id) FROM ebikes
             WHERE status <> 'RETIRED'),
  'stations', (SELECT json_agg(json_build_object('id', id) ORDER BY id) FROM stations),
  'busy', json_build_object(
    'courier', (SELECT coalesce(json_agg(json_build_object('id', id, 'from', f, 'to', t) ORDER BY f), '[]') FROM (
        SELECT r.courier_id AS id, r.started_at AS f, coalesce(r.ended_at, now()) AS t FROM rentals r
        WHERE NOT r.demo_data AND coalesce(r.ended_at, now()) > now() - interval '6 weeks'
        UNION ALL
        SELECT o.courier_id, o.assigned_at, coalesce(o.delivered_at, now()) FROM orders o
        WHERE NOT o.demo_data AND o.courier_id IS NOT NULL AND o.assigned_at IS NOT NULL
          AND coalesce(o.delivered_at, now()) > now() - interval '6 weeks') c),
    'ebike', (SELECT coalesce(json_agg(json_build_object('id', id, 'from', f, 'to', t) ORDER BY f), '[]') FROM (
        SELECT r.ebike_id AS id, r.started_at AS f, coalesce(r.ended_at, now()) AS t FROM rentals r
        WHERE NOT r.demo_data AND coalesce(r.ended_at, now()) > now() - interval '6 weeks'
        UNION ALL
        SELECT t.ebike_id, t.opened_at, coalesce(t.closed_at, now()) FROM tickets t
        WHERE NOT t.demo_data AND coalesce(t.closed_at, now()) > now() - interval '6 weeks') e)),
  'paid_weeks', (SELECT coalesce(json_agg(to_char(r.period_start, 'YYYY-MM-DD') ORDER BY r.period_start), '[]')
    FROM payout_runs r
    WHERE r.period_kind = 'WEEK' AND NOT r.demo_data
      AND NOT EXISTS (SELECT 1 FROM courier_payouts cp JOIN orders o ON o.payout_id = cp.id
                      WHERE cp.run_id = r.id AND o.demo_data)),
  -- Weeks (Monday, Lisbon) with real deliveries that are unpaid, or will be once the cleanup deletes the
  -- run that paid them: a synthetic run there would stop the manager from paying them weekly.
  'unpaid_real_weeks', (SELECT coalesce(json_agg(DISTINCT to_char(date_trunc('week', o.delivered_at AT TIME ZONE 'Europe/Lisbon'), 'YYYY-MM-DD')), '[]')
    FROM orders o
    WHERE NOT o.demo_data AND o.status = 'DELIVERED'
      AND (o.payout_id IS NULL OR o.payout_id IN (
        SELECT cp.id FROM courier_payouts cp JOIN payout_runs r ON r.id = cp.run_id
        WHERE r.demo_data OR EXISTS (SELECT 1 FROM courier_payouts cp2 JOIN orders d ON d.payout_id = cp2.id
                                     WHERE cp2.run_id = r.id AND d.demo_data))))
);
