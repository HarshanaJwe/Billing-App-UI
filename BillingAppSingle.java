import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;



/**
 * BillingAppSingle.java
 * Single-file Billing Management System (MVP)
 *
 * Stores products in products.csv
 * Exports invoices to invoices/INV_<timestamp>.txt
 *
 * No external libraries required.
 */
public class BillingAppSingle extends JFrame {

    // --- Models ---
    static class Product {
        String code;
        String name;
        double price;
        int stock;

        Product(String code, String name, double price, int stock) {
            this.code = code;
            this.name = name;
            this.price = price;
            this.stock = stock;
        }

        public String toCsv() {
            return escape(code) + "," + escape(name) + "," + price + "," + stock;
        }

        static Product fromCsv(String line) {
            String[] parts = splitCsv(line);
            if (parts.length < 4) return null;
            try {
                String c = parts[0];
                String n = parts[1];
                double p = Double.parseDouble(parts[2]);
                int s = Integer.parseInt(parts[3]);
                return new Product(c, n, p, s);
            } catch (Exception e) {
                return null;
            }
        }

        private static String escape(String s) {
            if (s == null) return "";
            return s.replace("\"", "\"\"");
        }

        private static String[] splitCsv(String line) {
            // Very small CSV parser for our known format (no commas expected in fields typically)
            // But handle quotes quickly:
            List<String> out = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            boolean inQuotes = false;
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '"') {
                    if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"'); // escaped quote
                        i++;
                    } else {
                        inQuotes = !inQuotes;
                    }
                } else if (ch == ',' && !inQuotes) {
                    out.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(ch);
                }
            }
            out.add(cur.toString());
            return out.toArray(new String[0]);
        }
    }

    static class InvoiceItem {
        String productCode;
        String description;
        int qty;
        double unitPrice;

        InvoiceItem(String productCode, String description, int qty, double unitPrice) {
            this.productCode = productCode;
            this.description = description;
            this.qty = qty;
            this.unitPrice = unitPrice;
        }

        double lineTotal() {
            return qty * unitPrice;
        }
    }

    // --- Storage (CSV) ---
    static class Storage {
        private static final String PRODUCTS_FILE = "products.csv";
        static void ensureFiles() {
            try {
                Path p = Paths.get(PRODUCTS_FILE);
                if (!Files.exists(p)) {
                    Files.createFile(p);
                    // write header optional - we'll keep simple data-only file
                }
                Path invDir = Paths.get("invoices");
                if (!Files.exists(invDir)) Files.createDirectories(invDir);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        static List<Product> loadProducts() {
            List<Product> list = new ArrayList<>();
            try {
                Path p = Paths.get(PRODUCTS_FILE);
                if (!Files.exists(p)) {
                    return list;
                }
                List<String> lines = Files.readAllLines(p);
                for (String l : lines) {
                    if (l.trim().isEmpty()) continue;
                    Product pr = Product.fromCsv(l);
                    if (pr != null) list.add(pr);
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
            return list;
        }

        static void saveProducts(List<Product> list) throws IOException {
            Path p = Paths.get(PRODUCTS_FILE);
            try (BufferedWriter bw = Files.newBufferedWriter(p)) {
                for (Product pr : list) {
                    bw.write(pr.toCsv());
                    bw.newLine();
                }
            }
        }

        static void exportInvoice(String invoiceNo, List<InvoiceItem> items, double subtotal, double tax, double total) throws IOException {
            String fname = "invoices/" + invoiceNo + ".txt";
            try (BufferedWriter bw = Files.newBufferedWriter(Paths.get(fname))) {
                bw.write("Invoice No: " + invoiceNo);
                bw.newLine();
                bw.write("Date: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
                bw.newLine();
                bw.newLine();
                bw.write(String.format("%-10s %-30s %5s %10s %10s", "Code", "Description", "Qty", "Unit", "Line"));
                bw.newLine();
                bw.write("--------------------------------------------------------------------------------");
                bw.newLine();
                for (InvoiceItem it : items) {
                    bw.write(String.format("%-10s %-30s %5d %10.2f %10.2f", it.productCode, it.description, it.qty, it.unitPrice, it.lineTotal()));
                    bw.newLine();
                }
                bw.newLine();
                bw.write(String.format("Subtotal: %.2f", subtotal));
                bw.newLine();
                bw.write(String.format("Tax (8%%): %.2f", tax));
                bw.newLine();
                bw.write(String.format("Total: %.2f", total));
                bw.newLine();
            }
        }
    }

    

    // --- GUI components ---
    private JTable tblProducts;
    private DefaultTableModel prodModel;

    private JTextField tfCode, tfName, tfPrice, tfStock;

    private JTable tblInvoice;
    private DefaultTableModel invModel;
    private JTextField tfInvProductCode, tfInvQty;
    private JLabel lblSubtotal, lblTax, lblTotal;

    private List<InvoiceItem> invoiceItems = new ArrayList<>();

    // in-memory product list
    private List<Product> products = new ArrayList<>();

    public BillingAppSingle() {
        super("Billing Management System - Single-file");
        Storage.ensureFiles();
        products = Storage.loadProducts();
        initComponents();
        loadProductsToTable();
    }

    private void initComponents() {
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 700);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        // Top: product management
        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createTitledBorder("Product Management"));

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT));
        tfCode = new JTextField(8);
        tfName = new JTextField(16);
        tfPrice = new JTextField(6);
        tfStock = new JTextField(4);
        JButton btnAdd = new JButton("Add");
        JButton btnUpdate = new JButton("Update");
        JButton btnDelete = new JButton("Delete");

        form.add(new JLabel("Code:")); form.add(tfCode);
        form.add(new JLabel("Name:")); form.add(tfName);
        form.add(new JLabel("Price:")); form.add(tfPrice);
        form.add(new JLabel("Stock:")); form.add(tfStock);
        form.add(btnAdd); form.add(btnUpdate); form.add(btnDelete);

        top.add(form, BorderLayout.NORTH);

        prodModel = new DefaultTableModel(new Object[]{"Code","Name","Price","Stock"}, 0) {
            public boolean isCellEditable(int r, int c){ return false; }
        };
        tblProducts = new JTable(prodModel);
        top.add(new JScrollPane(tblProducts), BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);

        // Center: invoice
        JPanel center = new JPanel(new BorderLayout());
        center.setBorder(BorderFactory.createTitledBorder("Create Invoice"));

        JPanel invAdd = new JPanel(new FlowLayout(FlowLayout.LEFT));
        tfInvProductCode = new JTextField(8);
        tfInvQty = new JTextField(4);
        JButton btnAddLine = new JButton("Add Item");
        invAdd.add(new JLabel("Product Code:")); invAdd.add(tfInvProductCode);
        invAdd.add(new JLabel("Qty:")); invAdd.add(tfInvQty);
        invAdd.add(btnAddLine);

        center.add(invAdd, BorderLayout.NORTH);

        invModel = new DefaultTableModel(new Object[]{"Code","Description","Qty","Unit Price","Line Total"},0) {
            public boolean isCellEditable(int r, int c){ return false; }
        };
        tblInvoice = new JTable(invModel);
        center.add(new JScrollPane(tblInvoice), BorderLayout.CENTER);

        JPanel totals = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        lblSubtotal = new JLabel("Subtotal: 0.00");
        lblTax = new JLabel("Tax(8%): 0.00");
        lblTotal = new JLabel("Total: 0.00");
        JButton btnSaveInv = new JButton("Save Invoice");
        JButton btnExport = new JButton("Export Invoice (txt)");
        totals.add(lblSubtotal); totals.add(lblTax); totals.add(lblTotal); totals.add(btnSaveInv); totals.add(btnExport);
        center.add(totals, BorderLayout.SOUTH);

        add(center, BorderLayout.CENTER);

        // Actions
        btnAdd.addActionListener(e -> onAddProduct());
        btnUpdate.addActionListener(e -> onUpdateProduct());
        btnDelete.addActionListener(e -> onDeleteProduct());

        tblProducts.addMouseListener(new MouseAdapter(){
            public void mouseClicked(MouseEvent me){
                int r = tblProducts.getSelectedRow();
                if (r >= 0) {
                    tfCode.setText(prodModel.getValueAt(r,0).toString());
                    tfName.setText(prodModel.getValueAt(r,1).toString());
                    tfPrice.setText(prodModel.getValueAt(r,2).toString());
                    tfStock.setText(prodModel.getValueAt(r,3).toString());
                }
            }
        });

        btnAddLine.addActionListener(e -> onAddInvoiceItem());
        btnSaveInv.addActionListener(e -> onSaveInvoice());
        btnExport.addActionListener(e -> onExportInvoice());
    }

    private void loadProductsToTable() {
        prodModel.setRowCount(0);
        for (Product p : products) {
            prodModel.addRow(new Object[]{p.code, p.name, String.format("%.2f", p.price), p.stock});
        }
    }

    private void onAddProduct() {
        try {
            String code = tfCode.getText().trim();
            String name = tfName.getText().trim();
            double price = Double.parseDouble(tfPrice.getText().trim());
            int stock = Integer.parseInt(tfStock.getText().trim());
            if (code.isEmpty() || name.isEmpty()) throw new IllegalArgumentException("Enter code and name");
            // check duplicate code
            for (Product pr : products) if (pr.code.equalsIgnoreCase(code)) throw new IllegalArgumentException("Code exists");
            Product p = new Product(code, name, price, stock);
            products.add(p);
            Storage.saveProducts(products);
            loadProductsToTable();
            clearProdFields();
            JOptionPane.showMessageDialog(this, "Product added.");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Add product error: " + ex.getMessage());
        }
    }

    private void onUpdateProduct() {
        try {
            String code = tfCode.getText().trim();
            String name = tfName.getText().trim();
            double price = Double.parseDouble(tfPrice.getText().trim());
            int stock = Integer.parseInt(tfStock.getText().trim());
            if (code.isEmpty()) throw new IllegalArgumentException("Enter code");
            boolean found = false;
            for (Product pr : products) {
                if (pr.code.equalsIgnoreCase(code)) {
                    pr.name = name;
                    pr.price = price;
                    pr.stock = stock;
                    found = true;
                    break;
                }
            }
            if (!found) throw new IllegalArgumentException("Product not found");
            Storage.saveProducts(products);
            loadProductsToTable();
            clearProdFields();
            JOptionPane.showMessageDialog(this, "Product updated.");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Update error: " + ex.getMessage());
        }
    }

    private void onDeleteProduct() {
        try {
            String code = tfCode.getText().trim();
            if (code.isEmpty()) throw new IllegalArgumentException("Enter code");
            int conf = JOptionPane.showConfirmDialog(this, "Delete product " + code + "?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (conf != JOptionPane.YES_OPTION) return;
            boolean removed = products.removeIf(pr -> pr.code.equalsIgnoreCase(code));
            if (!removed) throw new IllegalArgumentException("Product not found");
            Storage.saveProducts(products);
            loadProductsToTable();
            clearProdFields();
            JOptionPane.showMessageDialog(this, "Product deleted.");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Delete error: " + ex.getMessage());
        }
    }

    private void clearProdFields() {
        tfCode.setText(""); tfName.setText(""); tfPrice.setText(""); tfStock.setText("");
    }

    private void onAddInvoiceItem() {
        try {
            String code = tfInvProductCode.getText().trim();
            int qty = Integer.parseInt(tfInvQty.getText().trim());
            if (code.isEmpty() || qty <= 0) throw new IllegalArgumentException("Invalid code/qty");
            Product p = null;
            for (Product pr : products) if (pr.code.equalsIgnoreCase(code)) { p = pr; break; }
            if (p == null) throw new IllegalArgumentException("Product not found");
            InvoiceItem it = new InvoiceItem(p.code, p.name, qty, p.price);
            invoiceItems.add(it);
            invModel.addRow(new Object[]{it.productCode, it.description, it.qty, String.format("%.2f", it.unitPrice), String.format("%.2f", it.lineTotal())});
            recalcTotals();
            tfInvProductCode.setText(""); tfInvQty.setText("");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Add item error: " + ex.getMessage());
        }
    }

    private void recalcTotals() {
        double subtotal = 0;
        for (InvoiceItem it : invoiceItems) subtotal += it.lineTotal();
        double tax = subtotal * 0.08;
        double total = subtotal + tax;
        lblSubtotal.setText(String.format("Subtotal: %.2f", subtotal));
        lblTax.setText(String.format("Tax(8%%): %.2f", tax));
        lblTotal.setText(String.format("Total: %.2f", total));
    }

    private void onSaveInvoice() {
        if (invoiceItems.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Invoice has no items");
            return;
        }
        try {
            double subtotal = 0;
            for (InvoiceItem it : invoiceItems) subtotal += it.lineTotal();
            double tax = subtotal * 0.08;
            double total = subtotal + tax;
            String invoiceNo = "INV" + System.currentTimeMillis();
            Storage.exportInvoice(invoiceNo, invoiceItems, subtotal, tax, total);
            JOptionPane.showMessageDialog(this, "Invoice saved as invoices/" + invoiceNo + ".txt");
            invoiceItems.clear();
            invModel.setRowCount(0);
            recalcTotals();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Save invoice error: " + ex.getMessage());
        }
    }

    private void onExportInvoice() {
        onSaveInvoice(); // same behavior (creates file)
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            BillingAppSingle app = new BillingAppSingle();
            app.setVisible(true);
        });
    }
}