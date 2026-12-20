-- Fixture rows, second Dev Services init script. Absolute dates around FIXED_NOW = 2030-01-15 08:00:00
-- (support/Support.kt). The shadow test inserts its own rows (line LS) relative to SYSDATE.

-- Site T, line LF: one case per filter (contract/OrderFilterContractIT, DueWithinDaysTimeIT).
-- status-in [RELEASED, WIP]: 101, 102 pass; 103 rejected.
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (101, 'T', 'LF', 'N101', 'P0', 'RELEASED', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (102, 'T', 'LF', 'N102', 'P0', 'WIP', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (103, 'T', 'LF', 'N103', 'P0', 'CLOSED', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
-- due-within-days 7: cutoff 2030-01-22 08:00:00. 111 one second before, 112 exactly, 113 one second after.
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (111, 'T', 'LF', 'N111', 'P0', 'RELEASED', 5, TIMESTAMP '2030-01-22 07:59:59', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (112, 'T', 'LF', 'N112', 'P0', 'RELEASED', 5, TIMESTAMP '2030-01-22 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (113, 'T', 'LF', 'N113', 'P0', 'RELEASED', 5, TIMESTAMP '2030-01-22 08:00:01', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
-- min-priority 3: 121 (3), 122 (9) pass; 123 (2) rejected.
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (121, 'T', 'LF', 'N121', 'P0', 'RELEASED', 3, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (122, 'T', 'LF', 'N122', 'P0', 'RELEASED', 9, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (123, 'T', 'LF', 'N123', 'P0', 'RELEASED', 2, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
-- qualified-tool-exists: 131 (Q1, active tool) passes; 132 (Q2, no tool), 133 (Q3, inactive tool) rejected.
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (131, 'T', 'LF', 'N131', 'Q1', 'RELEASED', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (132, 'T', 'LF', 'N132', 'Q2', 'RELEASED', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (133, 'T', 'LF', 'N133', 'Q3', 'RELEASED', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T1', 'Q1', 'LF', 'Y');
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T1', 'Q3', 'LF', 'N');

-- Sites A, B, C, line LM: the profile matrix (ProfileMatrixIT). Each site selects rows with its real
-- profile at FIXED_NOW; each also has one row its own filters reject (203, 213, 223).
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (201, 'A', 'LM', 'N201', 'P1', 'RELEASED', 5, TIMESTAMP '2030-01-18 08:00:00', TIMESTAMP '2030-01-03 08:00:00', 30, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (202, 'A', 'LM', 'N202', 'P1', 'RELEASED', 4, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-02 08:00:00', 30, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (203, 'A', 'LM', 'N203', 'P1', 'RELEASED', 1, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (211, 'B', 'LM', 'N211', 'P1', 'RELEASED', 5, TIMESTAMP '2030-01-20 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 30, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (212, 'B', 'LM', 'N212', 'P1', 'WIP', 5, TIMESTAMP '2030-01-19 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 30, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (213, 'B', 'LM', 'N213', 'P9', 'RELEASED', 5, TIMESTAMP '2030-01-19 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (221, 'C', 'LM', 'N221', 'P1', 'REWORK', 9, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 30, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (222, 'C', 'LM', 'N222', 'P1', 'WIP', 3, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 30, 'N');
INSERT INTO orders (id, site, line_id, order_no, product, status, priority, due_date, created_at, qty, is_deleted) VALUES (223, 'C', 'LM', 'N223', 'P1', 'CLOSED', 5, TIMESTAMP '2030-01-16 08:00:00', TIMESTAMP '2030-01-01 08:00:00', 10, 'N');
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T1', 'P1', 'LM', 'Y');
