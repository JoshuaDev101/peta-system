package com.example;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    private static final String DB_URL = "jdbc:sqlite:seller.db";
    private static final Scanner scan = new Scanner(System.in);

    public static void main(String[] args) {
        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            initDatabase(conn);

            int choice;
            do {
                System.out.println("\n=====SELLER SYSTEM=====");
                System.out.println("1. View System Menu");
                System.out.println("2. Create Order");
                System.out.println("3. View Recommended Food");
                System.out.println("4. Sales Report");
                System.out.println("0. Exit");
                choice = readInt("Select a number: ");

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
                        System.out.println("Exited!");
                        break;
                    default:
                        System.out.println("Invalid option. Try again.");
                }
            } while (choice != 0);

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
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
            System.out.println("\n=====SYSTEM MENU=====");
            System.out.println("1. Add new Menu");
            System.out.println("2. View Current list of Menu");
            System.out.println("3. Update Price");
            System.out.println("4. Delete Menu");
            System.out.println("5. Back");
            choice = readInt("Select a number: ");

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
                    System.out.println("Returning to main menu...");
                    break;
                default:
                    System.out.println("Invalid option. Try again.");
            }
        } while (choice != 5);
    }

    private static void addMenu(Connection conn) throws SQLException {
        System.out.println("\n=====ADD MENU=====");
        System.out.print("Input new menu: ");
        String name = scan.nextLine().trim();
        if (name.isEmpty()) {
            System.out.println("Menu name cannot be empty.");
            return;
        }
        double price = readDouble("Input " + name + " price: ");
        if (price < 0) {
            System.out.println("Price cannot be negative.");
            return;
        }

        String sql = "INSERT INTO menu (name, price) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setDouble(2, price);
            ps.executeUpdate();
            System.out.println("Menu successfully added!");
        } catch (SQLException e) {
            if (e.getMessage().contains("UNIQUE")) {
                System.out.println("That menu already exists. Use 'Update Price' instead.");
            } else {
                throw e;
            }
        }
    }

    private static boolean viewMenu(Connection conn) throws SQLException {
        System.out.println("\n=====CURRENT MENU=====");
        boolean hasItems = false;
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, name, price FROM menu ORDER BY id")) {
            while (rs.next()) {
                hasItems = true;
                System.out.println("==============================================");
                System.out.printf("[%d] %s - PHP %.2f%n", rs.getInt("id"), rs.getString("name"), rs.getDouble("price"));
            }
            if (hasItems) {
                System.out.println("==============================================");
            }
        }
        if (!hasItems) {
            System.out.println("No menu items available yet.");
        }
        return hasItems;
    }

    private static void updatePrice(Connection conn) throws SQLException {
        if (!viewMenu(conn)) return;

        int id = readInt("Enter menu ID to update: ");
        double newPrice = readDouble("Enter new price: ");
        if (newPrice < 0) {
            System.out.println("Price cannot be negative.");
            return;
        }

        String sql = "UPDATE menu SET price = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, newPrice);
            ps.setInt(2, id);
            int rows = ps.executeUpdate();
            System.out.println(rows > 0 ? "Price successfully updated!" : "Menu ID not found.");
        }
    }

    private static void deleteMenu(Connection conn) throws SQLException {
        if (!viewMenu(conn)) return;

        int id = readInt("Enter menu ID to delete: ");
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM menu WHERE id = ?")) {
            ps.setInt(1, id);
            int rows = ps.executeUpdate();
            System.out.println(rows > 0 ? "Menu successfully deleted!" : "Menu ID not found.");
        }
    }

    // ---------- 2. CREATE ORDER ----------
    private static void createOrder(Connection conn) throws SQLException {
        System.out.println("\n=====CREATE ORDER=====");
        if (!viewMenu(conn)) return;

        List<Object[]> cart = new ArrayList<>(); // {name, price, quantity}
        double total = 0;

        while (true) {
            int id = readInt("Enter menu ID to order (0 to finish): ");
            if (id == 0) break;

            try (PreparedStatement ps = conn.prepareStatement("SELECT name, price FROM menu WHERE id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("Menu ID not found.");
                        continue;
                    }
                    String name = rs.getString("name");
                    double price = rs.getDouble("price");
                    int qty = readInt("Quantity for " + name + ": ");
                    if (qty <= 0) {
                        System.out.println("Quantity must be at least 1.");
                        continue;
                    }
                    cart.add(new Object[]{name, price, qty});
                    total += price * qty;
                    System.out.println("Added: " + qty + " x " + name);
                }
            }
        }

        if (cart.isEmpty()) {
            System.out.println("No items ordered. Order cancelled.");
            return;
        }

        System.out.println("\n-----ORDER SUMMARY-----");
        for (Object[] item : cart) {
            double price = (double) item[1];
            int qty = (int) item[2];
            System.out.printf("%d x %s @ %.2f = %.2f%n", qty, item[0], price, price * qty);
        }
        System.out.printf("TOTAL: PHP %.2f%n", total);

        System.out.print("Confirm order? (y/n): ");
        String confirm = scan.nextLine().trim();
        if (!confirm.equalsIgnoreCase("y")) {
            System.out.println("Order cancelled.");
            return;
        }

        // Save order + items in one transaction
        try {
            conn.setAutoCommit(false);

            long orderId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO orders (total_amount) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setDouble(1, total);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    orderId = keys.getLong(1);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO order_items (order_id, menu_name, price, quantity) VALUES (?, ?, ?, ?)")) {
                for (Object[] item : cart) {
                    ps.setLong(1, orderId);
                    ps.setString(2, (String) item[0]);
                    ps.setDouble(3, (double) item[1]);
                    ps.setInt(4, (int) item[2]);
                    ps.executeUpdate();
                }
            }

            conn.commit();
            System.out.println("Order #" + orderId + " saved successfully!");
        } catch (SQLException e) {
            conn.rollback();
            System.out.println("Failed to save order: " + e.getMessage());
        } finally {
            conn.setAutoCommit(true);
        }
    }

    // ---------- 3. RECOMMENDED FOOD ----------
    private static void recommendedFood(Connection conn) throws SQLException {
        System.out.println("\n=====RECOMMENDED FOOD=====");
        String sql = "SELECT menu_name, SUM(quantity) AS sold FROM order_items "
                + "GROUP BY menu_name ORDER BY sold DESC LIMIT 3";
        boolean any = false;
        int rank = 1;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                any = true;
                System.out.printf("#%d %s (sold: %d)%n", rank++, rs.getString("menu_name"), rs.getInt("sold"));
            }
        }
        if (!any) {
            System.out.println("No sales yet. Create an order first!");
        }
    }

    // ---------- 4. SALES REPORT ----------
    private static void salesReport(Connection conn) throws SQLException {
        System.out.println("\n=====SALES REPORT=====");

        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) AS cnt, COALESCE(SUM(total_amount), 0) AS total FROM orders")) {
            rs.next();
            System.out.println("Total orders : " + rs.getInt("cnt"));
            System.out.printf("Total sales  : PHP %.2f%n", rs.getDouble("total"));
        }

        System.out.println("\n--- Sales per item ---");
        String sql = "SELECT menu_name, SUM(quantity) AS qty, SUM(quantity * price) AS revenue "
                + "FROM order_items GROUP BY menu_name ORDER BY revenue DESC";
        boolean any = false;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                any = true;
                System.out.printf("%-20s qty: %-5d PHP %.2f%n",
                        rs.getString("menu_name"), rs.getInt("qty"), rs.getDouble("revenue"));
            }
        }
        if (!any) {
            System.out.println("No sales recorded yet.");
        }
    }

    // ---------- INPUT HELPERS ----------
    private static int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(scan.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid whole number.");
            }
        }
    }

    private static double readDouble(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Double.parseDouble(scan.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid number.");
            }
        }
    }
}