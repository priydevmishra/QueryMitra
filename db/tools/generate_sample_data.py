"""Writes db/sample/02-data.sql: fixed sample data for the online store.

The random seed is fixed, so running this again produces exactly the same file.
You only need it if you want to change the sample data; the SQL file is committed.

    python3 db/tools/generate_sample_data.py
"""
import random
from datetime import date, datetime, timedelta
from pathlib import Path

random.seed(42)
START = date(2025, 1, 1)
END = date(2026, 6, 30)  # last day with data
DAYS = (END - START).days

FIRST = ["Aarav", "Vivaan", "Aditya", "Ishaan", "Rohan", "Ananya", "Diya", "Priya",
         "Kavya", "Meera", "Arjun", "Sai", "Neha", "Pooja", "Rahul", "Sneha", "Vikram",
         "Riya", "Karan", "Nisha"]
LAST = ["Sharma", "Verma", "Patel", "Reddy", "Iyer", "Gupta", "Singh", "Nair", "Das", "Khan"]
CITIES = ["Mumbai", "Delhi", "Bengaluru", "Hyderabad", "Chennai", "Pune", "Kolkata", "Jaipur"]
PRODUCTS = [  # name, category, price
    ("Wireless Earbuds", "Electronics", 2499), ("Smartwatch", "Electronics", 5999),
    ("Bluetooth Speaker", "Electronics", 1899), ("Power Bank", "Electronics", 1299),
    ("Laptop Stand", "Electronics", 1499), ("USB-C Hub", "Electronics", 2199),
    ("Python Crash Course", "Books", 699), ("Atomic Habits", "Books", 499),
    ("The Alchemist", "Books", 299), ("Data Science Handbook", "Books", 899),
    ("Steel Water Bottle", "Home", 549), ("Pressure Cooker", "Home", 2299),
    ("Bedsheet Set", "Home", 1199), ("Table Lamp", "Home", 999), ("Wall Clock", "Home", 799),
    ("Cotton Kurta", "Clothing", 1299), ("Denim Jeans", "Clothing", 1799),
    ("Running Shoes", "Clothing", 3499), ("Winter Jacket", "Clothing", 3999),
    ("Yoga Mat", "Sports", 899), ("Cricket Bat", "Sports", 2799),
    ("Badminton Racket", "Sports", 1599), ("Football", "Sports", 699),
    ("Dumbbell Pair", "Sports", 1999), ("Cycling Gloves", "Sports", 499),
]


def sql(v):
    if v is None:
        return "NULL"
    if isinstance(v, bool):
        return "1" if v else "0"
    if isinstance(v, (int, float)):
        return str(v)
    return "'" + str(v).replace("'", "''") + "'"


def rand_time(day):
    return datetime(day.year, day.month, day.day) + timedelta(seconds=random.randint(8 * 3600, 23 * 3600))


def insert(table, cols, rows):
    out = [f"INSERT INTO {table} ({', '.join(cols)}) VALUES"]
    out.append(",\n".join("(" + ", ".join(sql(v) for v in r) + ")" for r in rows) + ";\n")
    return "\n".join(out)


customers = []
for i in range(1, 61):
    name = f"{random.choice(FIRST)} {random.choice(LAST)}"
    email = f"{name.lower().replace(' ', '.')}{i}@example.com"
    segment = "business" if random.random() < 0.2 else "consumer"
    signup = START + timedelta(days=random.randint(0, DAYS - 30))
    customers.append((i, name, email, random.choice(CITIES), segment, signup.isoformat()))

products = []
for i, (name, cat, price) in enumerate(PRODUCTS, start=1):
    cost = round(price * random.uniform(0.5, 0.75), 2)
    products.append((i, name, cat, price, cost, i not in (9, 25)))

orders, payments = [], []
pay_id = 1
for oid in range(1, 401):
    c = random.choice(customers)
    signup = date.fromisoformat(c[5])
    day = signup + timedelta(days=random.randint(0, (END - signup).days))
    p = random.choice(products)
    qty = random.choice([1, 1, 1, 1, 2, 2, 3, 5]) if c[4] == "business" else random.choice([1, 1, 1, 2])
    discount = random.choice([0, 0, 0, 50, 100, 200])
    status = random.choices(["delivered", "shipped", "placed", "cancelled", "returned"],
                            [70, 8, 5, 10, 7])[0]
    ordered_at = rand_time(day)
    orders.append((oid, c[0], p[0], qty, p[3], discount, status, ordered_at.isoformat(sep=" ")))

    total = round(qty * p[3] - discount, 2)
    method = random.choice(["card", "upi", "upi", "netbanking", "cod", "wallet"])
    when = ordered_at + timedelta(minutes=random.randint(1, 30))
    if random.random() < 0.12:  # a failed attempt before the real payment
        payments.append((pay_id, oid, total, method, "failed", when.isoformat(sep=" ")))
        pay_id += 1
        when += timedelta(minutes=5)
    if status == "cancelled" and random.random() < 0.5:
        continue  # cancelled before paying
    payments.append((pay_id, oid, total, method, "success", when.isoformat(sep=" ")))
    pay_id += 1
    if status == "returned":
        refund_at = when + timedelta(days=random.randint(3, 15))
        payments.append((pay_id, oid, total, method, "refunded", refund_at.isoformat(sep=" ")))
        pay_id += 1

visits = []
for vid in range(1, 1501):
    day = START + timedelta(days=random.randint(0, DAYS))
    cust = random.choice(customers)[0] if random.random() < 0.6 else None
    visits.append((vid, cust, rand_time(day).isoformat(sep=" "),
                   random.choices(["organic", "ads", "email", "social", "direct"], [35, 25, 10, 15, 15])[0],
                   random.choices(["mobile", "desktop", "tablet"], [60, 32, 8])[0],
                   random.randint(1, 15), random.random() < 0.08))

parts = [
    "-- Generated by db/tools/generate_sample_data.py (seed 42). Do not edit by hand.\n",
    "-- Data covers 2025-01-01 to 2026-06-30.\n\nUSE shop;\n",
    insert("customers", ["customer_id", "name", "email", "city", "segment", "signup_date"], customers),
    insert("products", ["product_id", "name", "category", "price", "cost", "is_active"], products),
    insert("orders", ["order_id", "customer_id", "product_id", "quantity", "unit_price", "discount",
                      "status", "order_date"], orders),
    insert("payments", ["payment_id", "order_id", "amount", "method", "status", "paid_at"], payments),
    insert("visits", ["visit_id", "customer_id", "visited_at", "source", "device", "page_views",
                      "converted"], visits),
]
Path(__file__).resolve().parents[1].joinpath("sample", "02-data.sql").write_text("\n".join(parts))
print(f"customers={len(customers)} products={len(products)} orders={len(orders)} "
      f"payments={len(payments)} visits={len(visits)}")
