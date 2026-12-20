-- Test schema, run by Dev Services as the first init script. The same schema serves the legacy copies
-- and the new code. Column types are facts the filters rely on: due_date and created_at are DATE (so
-- time filters CAST their bind to DATE). Flags are realistic 'Y'/'N' CHAR(1) columns.

CREATE TABLE orders (
  id          NUMBER(12)   PRIMARY KEY,
  site        VARCHAR2(8)  NOT NULL,
  line_id     VARCHAR2(16) NOT NULL,
  order_no    VARCHAR2(20) NOT NULL,
  product     VARCHAR2(20) NOT NULL,
  status      VARCHAR2(12) NOT NULL,
  priority    NUMBER(2)    NOT NULL,
  due_date    DATE         NOT NULL,
  created_at  DATE         NOT NULL,
  qty         NUMBER(6)    NOT NULL,
  is_deleted  CHAR(1)      DEFAULT 'N' NOT NULL
);

CREATE INDEX orders_site_line_due ON orders (site, line_id, due_date);

CREATE TABLE tool_quals (
  tool_id     VARCHAR2(16) NOT NULL,
  product     VARCHAR2(20) NOT NULL,
  line_id     VARCHAR2(16) NOT NULL,
  active      CHAR(1)      NOT NULL,
  PRIMARY KEY (tool_id, product, line_id)
);
