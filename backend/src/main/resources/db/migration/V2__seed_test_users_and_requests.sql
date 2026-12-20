-- Task #3: synthetic test data for the assessment. These are NOT real people or credentials.
-- Every account's password is: Password123!   (stored only as a BCrypt hash)
-- Flyway runs this once per database, and ON CONFLICT makes it safe to re-run by hand.

INSERT INTO app_user (email, full_name, password_hash, role) VALUES
    ('alice.employee@example.test', 'Alice Test (employee)', '$2a$10$jsAx9EACC3ng4nuAACBHBeeD.STnkTM84rCslfjus79n0iaCWxIH.', 'EMPLOYEE'),
    ('bob.employee@example.test',   'Bob Test (employee)',   '$2a$10$jsAx9EACC3ng4nuAACBHBeeD.STnkTM84rCslfjus79n0iaCWxIH.', 'EMPLOYEE'),
    ('maria.manager@example.test',  'Maria Test (manager)',  '$2a$10$jsAx9EACC3ng4nuAACBHBeeD.STnkTM84rCslfjus79n0iaCWxIH.', 'MANAGER')
ON CONFLICT (email) DO NOTHING;

-- A few requests so every status is visible on first start.
-- Dates are counted from the next Monday after the database is created, so they always
-- fall on working days and the pending requests stay in the future.
WITH base AS (
    SELECT CURRENT_DATE + (8 - EXTRACT(ISODOW FROM CURRENT_DATE))::int AS next_monday
)
INSERT INTO leave_request (employee_id, leave_type, start_date, end_date, note, status, decided_by, decided_at, decision_comment)
SELECT e.id, v.leave_type, b.next_monday + v.start_offset, b.next_monday + v.end_offset, v.note, v.status,
       CASE WHEN v.status IN ('APPROVED', 'REJECTED') THEN m.id END,
       CASE WHEN v.status IN ('APPROVED', 'REJECTED') THEN now() END,
       v.decision_comment
FROM (VALUES
    -- email,                        type,    start, end, note,          status,     manager comment
    ('alice.employee@example.test', 'ANNUAL',   7,  11, 'Family trip',  'PENDING',  NULL),                                           -- Mon-Fri
    ('alice.employee@example.test', 'SICK',   -14, -13, 'Flu',          'APPROVED', NULL),                                           -- past Mon-Tue
    ('bob.employee@example.test',   'ANNUAL',  14,  14, NULL,           'PENDING',  NULL),                                           -- one Monday
    ('bob.employee@example.test',   'OTHER',    0,   1, 'Moving house', 'REJECTED', 'Team release that week; please pick other dates.') -- Mon-Tue
) AS v(email, leave_type, start_offset, end_offset, note, status, decision_comment)
CROSS JOIN base b
JOIN app_user e ON e.email = v.email
JOIN app_user m ON m.email = 'maria.manager@example.test'
WHERE NOT EXISTS (SELECT 1 FROM leave_request);
