package com.example;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    private static final String DB_URL = "jdbc:sqlite:seller.db";
    private static final Scanner scan = new Scanner(System.in);
    private static final int W = 50;               // width of the lines
    private static final double DISCOUNT = 0.20;   // Senior Citizen / PWD = 20%

    // Periods used by Recommended Food and Sales Report
    // ('localtime' makes the dates match your PC's time)
    private static final String[] PERIOD_NAMES = {"Today", "This Week", "This Month", "All Time"};
    private static final String[] PERIOD_WHERE = {
        "date(o.order_date,'localtime') = date('now','localtime')",
        "date(o.order_date,'localtime','weekday 0','-6 days') = date('now','localtime','weekday 0','-6 days')",
        "strftime('%Y-%m', o.order_date,'localtime') = strftime('%Y-%m','now','localtime')",
        "1=1"
    };

    // One item inside the cart
    private static class CartItem {
        String name;
        double price;
        int qty;

        CartItem(String name, double price, int qty) {
            this.name = name;
            this.price = price;
            this.qty = qty;
        }
    }

    public static void main(String[] args) {
        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            initDatabase(conn);

            int choice;
            do {
                header("SELLER SYSTEM");
                option(1, "System Menu");
                option(2, "Create Order");
                option(3, "Recommended Food");
                option(4, "Sales Report");
                option(0, "Exit");
                line();
                choice = readInt("  Select a number: ");

                switch (choice) {
                    case 1:
                        systemMenu(conn);
                        break;
                    case 2:
                        createOrder(conn);
                        break;
                    case 3:
                        recommendedFood(conn);
                        break;
                    case 4:
                        salesReport(conn);
                        break;
                    case 0:
                        success("Thank you! Goodbye.");
                        break;
                    default:
                        error("Invalid option. Try again.");
                }
            } while (choice != 0);

        } catch (SQLException e) {
            error("Database error: " + e.getMessage());
        }
    }

    // ---------- DATABASE SETUP ----------
    private static void initDatabase(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS menu ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "name TEXT NOT NULL UNIQUE, "
                    + "price REAL NOT NULL)");

            st.execute("CREATE TABLE IF NOT EXISTS orders ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "order_date TEXT DEFAULT CURRENT_TIMESTAMP, "
                    + "total_amount REAL NOT NULL)");

            st.execute("CREATE TABLE IF NOT EXISTS order_items ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "order_id INTEGER NOT NULL, "
                    + "menu_name TEXT NOT NULL, "
                    + "price REAL NOT NULL, "
                    + "quantity INTEGER NOT NULL, "
                    + "FOREIGN KEY (order_id) REFERENCES orders(id))");
        }
    }

    // ---------- 1. SYSTEM MENU ----------
    private static void systemMenu(Connection conn) throws SQLException {
        int choice;
        do {
            header("SYSTEM MENU");
            option(1, "Add new Menu");
            option(2, "View Current list of Menu");
            option(3, "Update Price");
            option(4, "Delete Menu");
            option(5, "Back");
            line();
            choice = readInt("  Select a number: ");

            switch (choice) {
                case 1:
                    addMenu(conn);
                    break;
                case 2:
                    viewMenu(conn);
                    break;
                case 3:
                    updatePrice(conn);
                    break;
                case 4:
                    deleteMenu(conn);
                    break;
                case 5:
                    break;
                default:
                    error("Invalid option. Try again.");
            }
        } while (choice != 5);
    }

    private static void addMenu(Connection conn) throws SQLException {
        header("ADD MENU");
        System.out.print("  Input new menu: ");
        String name = scan.nextLine().trim();
        if (name.isEmpty()) {
            error("Menu name cannot be empty.");
            return;
        }
        double price = readDouble("  Input " + name + " price: ");
        if (price < 0) {
            error("Price cannot be negative.");
            return;
        }

        String sql = "INSERT INTO menu (name, price) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setDouble(2, price);
            ps.executeUpdate();
            success(name + " added at PHP " + money(price));
        } catch (SQLException e) {
            if (e.getMessage().contains("UNIQUE")) {
                error("That menu already exists. Use 'Update Price' instead.");
            } else {
                throw e;
            }
        }
    }

    private static boolean viewMenu(Connection conn) throws SQLException {
        header("CURRENT MENU");
        boolean hasItems = false;
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, name, price FROM menu ORDER BY id")) {
            while (rs.next()) {
                if (!hasItems) {
                    System.out.printf("  %-4s %-28s %12s%n", "ID", "ITEM", "PRICE (PHP)");
                    thin();
                }
                hasItems = true;
                System.out.printf("  %-4d %-28s %12s%n",
                        rs.getInt("id"), cut(rs.getString("name"), 28), money(rs.getDouble("price")));
            }
        }
        if (!hasItems) {
            info("No menu items available yet.");
        } else {
            line();
        }
        return hasItems;
    }

    private static void updatePrice(Connection conn) throws SQLException {
        if (!viewMenu(conn)) return;

        int id = readInt("  Enter menu ID to update: ");
        double newPrice = readDouble("  Enter new price: ");
        if (newPrice < 0) {
            error("Price cannot be negative.");
            return;
        }

        String sql = "UPDATE menu SET price = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, newPrice);
            ps.setInt(2, id);
            int rows = ps.executeUpdate();
            if (rows > 0) success("Price updated to PHP " + money(newPrice));
            else error("Menu ID not found.");
        }
    }

    private static void deleteMenu(Connection conn) throws SQLException {
        if (!viewMenu(conn)) return;

        int id = readInt("  Enter menu ID to delete: ");
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM menu WHERE id = ?")) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            if (rows > 0) success("Menu successfully deleted!");
            else error("Menu ID not found.");
        }
    }

    // ---------- 2. CREATE ORDER ----------
    private static void createOrder(Connection conn) throws SQLException {
        header("CREATE ORDER");

        List<CartItem> cart = new ArrayList<>();

        // 1) build the cart: add / change quantity / remove
        int action;
        do {
            if (!cart.isEmpty()) showCart(cart);
            System.out.println();
            option(1, "Add item");
            option(2, "Change quantity");
            option(3, "Remove item");
            option(0, "Finish order");
            action = readInt("  Select a number: ");

            switch (action) {
                case 1:
                    addToCart(conn, cart);
                    break;
                case 2:
                    changeQuantity(cart);
                    break;
                case 3:
                    removeFromCart(cart);
                    break;
                case 0:
                    break;
                default:
                    error("Invalid option. Try again.");
            }
        } while (action != 0);

        if (cart.isEmpty()) {
            info("No items ordered. Order cancelled.");
            return;
        }
        double subtotal = cartTotal(cart);

        // 2) discount (Senior Citizen / PWD = 20%)
        System.out.print("\n  Senior Citizen / PWD? 20% discount (y/n): ");
        boolean hasDiscount = scan.nextLine().trim().equalsIgnoreCase("y");
        double discount = hasDiscount ? Math.round(subtotal * DISCOUNT * 100) / 100.0 : 0;
        double total = subtotal - discount;

        // 3) show summary
        header("ORDER SUMMARY");
        System.out.printf("  %-4s %-22s %8s %10s%n", "QTY", "ITEM", "PRICE", "AMOUNT");
        thin();
        for (CartItem item : cart) {
            System.out.printf("  %-4d %-22s %8s %10s%n",
                    item.qty, cut(item.name, 22), money(item.price), money(item.price * item.qty));
        }
        thin();
        if (hasDiscount) {
            System.out.printf("  %-35s %10s%n", "SUBTOTAL", money(subtotal));
            System.out.printf("  %-35s %10s%n", "SENIOR/PWD DISCOUNT (20%)", "-" + money(discount));
            thin();
        }
        System.out.printf("  %-35s %10s%n", "TOTAL (PHP)", money(total));
        line();

        System.out.print("  Confirm order? (y/n): ");
        if (!scan.nextLine().trim().equalsIgnoreCase("y")) {
            info("Order cancelled.");
            return;
        }

        // 4) save order + items in one transaction
        try {
            conn.setAutoCommit(false);

            long orderId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO orders (total_amount) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setDouble(1, total);   // total AFTER discount
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    orderId = keys.getLong(1);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO order_items (order_id, menu_name, price, quantity) VALUES (?, ?, ?, ?)")) {
                for (CartItem item : cart) {
                    ps.setLong(1, orderId);
                    ps.setString(2, item.name);
                    ps.setDouble(3, item.price);
                    ps.setInt(4, item.qty);
                    ps.executeUpdate();
                }
            }

            conn.commit();
            success("Order #" + orderId + " saved successfully!");
        } catch (SQLException e) {
            conn.rollback();
            error("Failed to save order: " + e.getMessage());
        } finally {
            conn.setAutoCommit(true);
        }
    }

    // ---------- CART HELPERS ----------
    private static void addToCart(Connection conn, List<CartItem> cart) throws SQLException {
        if (!viewMenu(conn)) return;

        int id = readInt("  Enter menu ID to order (0 to cancel): ");
        if (id == 0) return;

        try (PreparedStatement ps = conn.prepareStatement("SELECT name, price FROM menu WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    error("Menu ID not found.");
                    return;
                }
                String name = rs.getString("name");
                double price = rs.getDouble("price");
                int qty = readInt("  Quantity for " + name + ": ");
                if (qty <= 0) {
                    error("Quantity must be at least 1.");
                    return;
                }

                // same item already in the cart? just add to its quantity
                for (CartItem item : cart) {
                    if (item.name.equals(name)) {
                        item.qty += qty;
                        success(name + " is now x" + item.qty);
                        return;
                    }
                }
                cart.add(new CartItem(name, price, qty));
                success("Added " + qty + " x " + name);
            }
        }
    }

    private static void changeQuantity(List<CartItem> cart) {
        if (cart.isEmpty()) {
            info("Your cart is empty.");
            return;
        }
        int n = readInt("  Enter item # to change: ");
        if (n < 1 || n > cart.size()) {
            error("Item # not found.");
            return;
        }
        int qty = readInt("  New quantity: ");
        if (qty <= 0) {
            error("Quantity must be at least 1. Use 'Remove item' to delete it.");
            return;
        }
        CartItem item = cart.get(n - 1);
        item.qty = qty;
        success(item.name + " is now x" + qty);
    }

    private static void removeFromCart(List<CartItem> cart) {
        if (cart.isEmpty()) {
            info("Your cart is empty.");
            return;
        }
        int n = readInt("  Enter item # to remove: ");
        if (n < 1 || n > cart.size()) {
            error("Item # not found.");
            return;
        }
        CartItem removed = cart.remove(n - 1);
        success(removed.name + " removed.");
    }

    private static void showCart(List<CartItem> cart) {
        header("YOUR CART");
        System.out.printf("  %-3s %-4s %-20s %8s %9s%n", "#", "QTY", "ITEM", "PRICE", "AMOUNT");
        thin();
        int i = 1;
        for (CartItem item : cart) {
            System.out.printf("  %-3d %-4d %-20s %8s %9s%n",
                    i++, item.qty, cut(item.name, 20), money(item.price), money(item.price * item.qty));
        }
        thin();
        System.out.printf("  %-33s %9s%n", "SUBTOTAL (PHP)", money(cartTotal(cart)));
        line();
    }

    private static double cartTotal(List<CartItem> cart) {
        double sum = 0;
        for (CartItem item : cart) {
            sum += item.price * item.qty;
        }
        return sum;
    }

    // ---------- 3. RECOMMENDED FOOD ----------
    private static void recommendedFood(Connection conn) throws SQLException {
        header("RECOMMENDED FOOD (Top 3)");
        String[] medals = {"1st", "2nd", "3rd"};

        for (int i = 0; i < PERIOD_NAMES.length; i++) {
            System.out.println("  " + PERIOD_NAMES[i].toUpperCase());
            thin();

            String sql = "SELECT oi.menu_name AS name, SUM(oi.quantity) AS sold "
                    + "FROM order_items oi JOIN orders o ON o.id = oi.order_id "
                    + "WHERE " + PERIOD_WHERE[i] + " "
                    + "GROUP BY oi.menu_name ORDER BY sold DESC LIMIT 3";

            int rank = 0;
            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                while (rs.next()) {
                    System.out.printf("  %-5s %-28s %10s%n",
                            medals[rank++], cut(rs.getString("name"), 28), rs.getInt("sold") + " sold");
                }
            }
            if (rank == 0) {
                System.out.println("  No sales for this period.");
            }
            System.out.println();
        }
        line();
    }

    // ---------- 4. SALES REPORT ----------
    private static void salesReport(Connection conn) throws SQLException {
        header("SALES REPORT");
        System.out.println("  Report date: " + LocalDate.now());
        thin();

        // totals per period
        System.out.printf("  %-14s %8s %20s%n", "PERIOD", "ORDERS", "SALES (PHP)");
        thin();
        for (int i = 0; i < PERIOD_NAMES.length; i++) {
            String sql = "SELECT COUNT(*) AS cnt, COALESCE(SUM(o.total_amount), 0) AS total "
                    + "FROM orders o WHERE " + PERIOD_WHERE[i];
            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                System.out.printf("  %-14s %8d %20s%n",
                        PERIOD_NAMES[i], rs.getInt("cnt"), money(rs.getDouble("total")));
            }
        }
        System.out.println("  (Sales are the amount paid, after discount)");

        // sales per item
        System.out.println();
        System.out.println("  SALES PER ITEM (before discount)");
        thin();
        String sql = "SELECT menu_name, SUM(quantity) AS qty, SUM(quantity * price) AS revenue "
                + "FROM order_items GROUP BY menu_name ORDER BY revenue DESC";
        boolean any = false;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                if (!any) {
                    System.out.printf("  %-24s %6s %14s%n", "ITEM", "QTY", "REVENUE (PHP)");
                    thin();
                }
                any = true;
                System.out.printf("  %-24s %6d %14s%n",
                        cut(rs.getString("menu_name"), 24), rs.getInt("qty"), money(rs.getDouble("revenue")));
            }
        }
        if (!any) {
            info("No sales recorded yet.");
        }
        line();
    }

    // ---------- DESIGN HELPERS ----------
    private static void line() {
        System.out.println("  " + "=".repeat(W));
    }

    private static void thin() {
        System.out.println("  " + "-".repeat(W));
    }

    private static void header(String title) {
        int pad = (W - title.length()) / 2;
        System.out.println();
        line();
        System.out.println("  " + " ".repeat(Math.max(0, pad)) + title);
        line();
    }

    private static void option(int n, String text) {
        System.out.printf("   [%d]  %s%n", n, text);
    }

    private static void success(String msg) {
        System.out.println("  [OK]  " + msg);
    }

    private static void error(String msg) {
        System.out.println("  [!]   " + msg);
    }

    private static void info(String msg) {
        System.out.println("  [i]   " + msg);
    }

    private static String money(double v) {
        return String.format("%,.2f", v);
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    // ---------- INPUT HELPERS ----------
    private static int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(scan.nextLine().trim());
            } catch (NumberFormatException e) {
                error("Please enter a valid whole number.");
            }
        }
    }

    private static double readDouble(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Double.parseDouble(scan.nextLine().trim());
            } catch (NumberFormatException e) {
                error("Please enter a valid number.");
            }
        }
    }
}
