-- Shadow fixture for planning, line LS. Inserted by PlanningShadowIT before its tests, never by
-- Dev Services: dates are relative to SYSDATE at insert time because legacy SQL reads the real SYSDATE.
-- Products: P1 has one active tool on LS, P2 has two, P3 has none, P4 has one inactive.
-- Each row says what it proves. M = matched (both sides select), R = both reject, X = a declared
-- MigrationChange of that site must prove it (rows of docs/migration/planning.md in brackets).
-- Statements end with a semicolon at the end of the line; the test splits on that.

DELETE FROM orders WHERE line_id = 'LS';
DELETE FROM tool_quals WHERE line_id = 'LS';
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T1', 'P1', 'LS', 'Y');
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T1', 'P2', 'LS', 'Y');
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T2', 'P2', 'LS', 'Y');
INSERT INTO tool_quals (tool_id, product, line_id, active) VALUES ('T1', 'P4', 'LS', 'N');

-- site A: status-in [RELEASED, WIP], due-within-days 7, min-priority 3; fifo
-- 1001 M
INSERT INTO orders VALUES (1001, 'A', 'LS', 'A-1001', 'P1', 'RELEASED', 5, SYSDATE + 3, SYSDATE - 2, 10, 'N');
-- 1002 R min-priority (legacy: in memory)
INSERT INTO orders VALUES (1002, 'A', 'LS', 'A-1002', 'P1', 'WIP', 2, SYSDATE + 3, SYSDATE - 2, 10, 'N');
-- 1003 R status-in
INSERT INTO orders VALUES (1003, 'A', 'LS', 'A-1003', 'P1', 'CLOSED', 5, SYSDATE + 3, SYSDATE - 2, 10, 'N');
-- 1004 R due-within-days
INSERT INTO orders VALUES (1004, 'A', 'LS', 'A-1004', 'P1', 'RELEASED', 5, SYSDATE + 20, SYSDATE - 2, 10, 'N');
-- 1005 X BoundNowReplacesSysdate [D8]: due 1 h inside legacy's cutoff, outside the new side's
INSERT INTO orders VALUES (1005, 'A', 'LS', 'A-1005', 'P1', 'RELEASED', 5, SYSDATE + 7 - 1/24, SYSDATE - 2, 10, 'N');
-- 1006 R deleted; A already had the fix, so not a difference for A [D1]
INSERT INTO orders VALUES (1006, 'A', 'LS', 'A-1006', 'P1', 'RELEASED', 5, SYSDATE + 3, SYSDATE - 2, 10, 'Y');
-- 1007 M (older, so fifo puts it first)
INSERT INTO orders VALUES (1007, 'A', 'LS', 'A-1007', 'P1', 'WIP', 8, SYSDATE + 1, SYSDATE - 5, 10, 'N');

-- site B: status-in [RELEASED, WIP], due-within-days 14, qualified-tool-exists; due-date-first
-- 2001 M
INSERT INTO orders VALUES (2001, 'B', 'LS', 'B-2001', 'P1', 'RELEASED', 5, SYSDATE + 10, SYSDATE - 2, 10, 'N');
-- 2002 X JoinDuplicatesRemoved [D9]: two active tools, legacy returns it twice
INSERT INTO orders VALUES (2002, 'B', 'LS', 'B-2002', 'P2', 'RELEASED', 5, SYSDATE + 10, SYSDATE - 2, 10, 'N');
-- 2003 X BugFixMovedToCore [D1]: deleted, legacy B returns it
INSERT INTO orders VALUES (2003, 'B', 'LS', 'B-2003', 'P1', 'RELEASED', 5, SYSDATE + 5, SYSDATE - 2, 10, 'Y');
-- 2004 X BoundNowReplacesSysdate [D8]
INSERT INTO orders VALUES (2004, 'B', 'LS', 'B-2004', 'P1', 'RELEASED', 5, SYSDATE + 14 - 1/24, SYSDATE - 2, 10, 'N');
-- 2005 R qualified-tool-exists (no tool)
INSERT INTO orders VALUES (2005, 'B', 'LS', 'B-2005', 'P3', 'RELEASED', 5, SYSDATE + 5, SYSDATE - 2, 10, 'N');
-- 2006 R status-in
INSERT INTO orders VALUES (2006, 'B', 'LS', 'B-2006', 'P1', 'CLOSED', 5, SYSDATE + 5, SYSDATE - 2, 10, 'N');
-- 2007 R due-within-days
INSERT INTO orders VALUES (2007, 'B', 'LS', 'B-2007', 'P1', 'RELEASED', 5, SYSDATE + 30, SYSDATE - 2, 10, 'N');
-- 2008 R qualified-tool-exists (inactive tool only)
INSERT INTO orders VALUES (2008, 'B', 'LS', 'B-2008', 'P4', 'RELEASED', 5, SYSDATE + 5, SYSDATE - 2, 10, 'N');
-- 2009, 2010 M: same due date, priority decides (due-date-first)
INSERT INTO orders VALUES (2009, 'B', 'LS', 'B-2009', 'P1', 'WIP', 2, SYSDATE + 5, SYSDATE - 2, 10, 'N');
INSERT INTO orders VALUES (2010, 'B', 'LS', 'B-2010', 'P1', 'RELEASED', 9, SYSDATE + 5, SYSDATE - 2, 10, 'N');

-- site C: status-in [RELEASED, WIP, REWORK], qualified-tool-exists; priority-band rushAt 8
-- 3001 M rush
INSERT INTO orders VALUES (3001, 'C', 'LS', 'C-3001', 'P1', 'REWORK', 9, SYSDATE + 9, SYSDATE - 2, 10, 'N');
-- 3002 M
INSERT INTO orders VALUES (3002, 'C', 'LS', 'C-3002', 'P1', 'RELEASED', 4, SYSDATE + 2, SYSDATE - 2, 10, 'N');
-- 3003 X JoinDuplicatesRemoved [D9]
INSERT INTO orders VALUES (3003, 'C', 'LS', 'C-3003', 'P2', 'WIP', 5, SYSDATE + 3, SYSDATE - 2, 10, 'N');
-- 3004 X BugFixMovedToCore [D1]
INSERT INTO orders VALUES (3004, 'C', 'LS', 'C-3004', 'P1', 'RELEASED', 5, SYSDATE + 3, SYSDATE - 2, 10, 'Y');
-- 3005 R status-in
INSERT INTO orders VALUES (3005, 'C', 'LS', 'C-3005', 'P1', 'CLOSED', 5, SYSDATE + 3, SYSDATE - 2, 10, 'N');
-- 3006 R qualified-tool-exists
INSERT INTO orders VALUES (3006, 'C', 'LS', 'C-3006', 'P3', 'RELEASED', 5, SYSDATE + 3, SYSDATE - 2, 10, 'N');
-- 3007 M rush
INSERT INTO orders VALUES (3007, 'C', 'LS', 'C-3007', 'P1', 'WIP', 8, SYSDATE + 4, SYSDATE - 2, 10, 'N');
