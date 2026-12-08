-- QueryMitra sample online store.
-- Runs automatically the first time the sample MySQL container starts.

USE shop;

CREATE TABLE customers (
  customer_id  INT          NOT NULL AUTO_INCREMENT COMMENT 'Unique customer id',
  name         VARCHAR(100) NOT NULL COMMENT 'Full name',
  email        VARCHAR(150) NOT NULL UNIQUE COMMENT 'Login email',
  city         VARCHAR(60)  NOT NULL COMMENT 'City in India',
  segment      ENUM('consumer','business') NOT NULL COMMENT 'consumer = individual buyer, business = company account',
  signup_date  DATE         NOT NULL COMMENT 'Date the account was created',
  PRIMARY KEY (customer_id)
) COMMENT = 'People and companies who have an account in the store';

CREATE TABLE products (
  product_id   INT           NOT NULL AUTO_INCREMENT COMMENT 'Unique product id',
  name         VARCHAR(100)  NOT NULL COMMENT 'Product name',
  category     VARCHAR(50)   NOT NULL COMMENT 'Electronics, Books, Home, Clothing or Sports',
  price        DECIMAL(10,2) NOT NULL COMMENT 'Current list price in INR',
  cost         DECIMAL(10,2) NOT NULL COMMENT 'What the store pays the supplier, in INR',
  is_active    BOOLEAN       NOT NULL COMMENT '1 = still sold, 0 = discontinued',
  PRIMARY KEY (product_id)
) COMMENT = 'Items the store sells';

CREATE TABLE orders (
  order_id     INT           NOT NULL AUTO_INCREMENT COMMENT 'Unique order id',
  customer_id  INT           NOT NULL COMMENT 'Who placed the order',
  product_id   INT           NOT NULL COMMENT 'What was ordered (one product per order)',
  quantity     INT           NOT NULL COMMENT 'Number of units',
  unit_price   DECIMAL(10,2) NOT NULL COMMENT 'Price per unit at the time of the order, in INR',
  discount     DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT 'Total discount on the order, in INR',
  status       ENUM('placed','shipped','delivered','cancelled','returned') NOT NULL COMMENT 'Current order status',
  order_date   DATETIME      NOT NULL COMMENT 'When the order was placed',
  PRIMARY KEY (order_id),
  KEY idx_orders_date (order_date),
  CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers (customer_id),
  CONSTRAINT fk_orders_product  FOREIGN KEY (product_id)  REFERENCES products (product_id)
) COMMENT = 'One row per order';

CREATE TABLE payments (
  payment_id   INT           NOT NULL AUTO_INCREMENT COMMENT 'Unique payment id',
  order_id     INT           NOT NULL COMMENT 'Order this payment belongs to. An order can have several payments, for example a failed attempt and then a success',
  amount       DECIMAL(10,2) NOT NULL COMMENT 'Amount in INR',
  method       ENUM('card','upi','netbanking','cod','wallet') NOT NULL COMMENT 'How the customer paid',
  status       ENUM('success','failed','refunded') NOT NULL COMMENT 'success = money received, failed = attempt failed, refunded = money returned',
  paid_at      DATETIME      NOT NULL COMMENT 'When the payment attempt happened',
  PRIMARY KEY (payment_id),
  CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (order_id)
) COMMENT = 'Payment attempts for orders';

CREATE TABLE visits (
  visit_id     INT          NOT NULL AUTO_INCREMENT COMMENT 'Unique visit id',
  customer_id  INT          NULL COMMENT 'Logged-in customer, or NULL for an anonymous visitor',
  visited_at   DATETIME     NOT NULL COMMENT 'When the visit started',
  source       ENUM('organic','ads','email','social','direct') NOT NULL COMMENT 'Where the visitor came from',
  device       ENUM('mobile','desktop','tablet') NOT NULL COMMENT 'Device type',
  page_views   INT          NOT NULL COMMENT 'Pages viewed in the visit',
  converted    BOOLEAN      NOT NULL COMMENT '1 = the visit ended with an order',
  PRIMARY KEY (visit_id),
  KEY idx_visits_date (visited_at),
  CONSTRAINT fk_visits_customer FOREIGN KEY (customer_id) REFERENCES customers (customer_id)
) COMMENT = 'Website visits';
