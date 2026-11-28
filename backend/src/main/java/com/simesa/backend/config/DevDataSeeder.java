package com.simesa.backend.config;

import com.simesa.backend.model.CashShift;
import com.simesa.backend.model.Category;
import com.simesa.backend.model.CustomerOrder;
import com.simesa.backend.model.DiningTable;
import com.simesa.backend.model.Invoice;
import com.simesa.backend.model.InvoiceDetail;
import com.simesa.backend.model.OrderItem;
import com.simesa.backend.model.Payment;
import com.simesa.backend.model.PreparationArea;
import com.simesa.backend.model.Product;
import com.simesa.backend.model.PurchaseDetail;
import com.simesa.backend.model.PurchaseInvoice;
import com.simesa.backend.model.Recipe;
import com.simesa.backend.model.Reservation;
import com.simesa.backend.model.Role;
import com.simesa.backend.model.Sector;
import com.simesa.backend.model.Supply;
import com.simesa.backend.model.Supplier;
import com.simesa.backend.model.SystemConfig;
import com.simesa.backend.model.User;
import com.simesa.backend.model.enums.CashShiftStatus;
import com.simesa.backend.model.enums.ItemStatus;
import com.simesa.backend.model.enums.OrderStatus;
import com.simesa.backend.model.enums.PaymentMethod;
import com.simesa.backend.model.enums.ReservationStatus;
import com.simesa.backend.model.enums.TableStatus;
import com.simesa.backend.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sembrado curado de datos de demostración (build de despliegue v1.0).
 * <p>
 * Volumen exacto del build integral:
 * <ul>
 *   <li>Usuarios: 1 por rol (los 4 con patrón {@code createIfAbsent}: no se
 *       duplican ni se resetea su contraseña si ya existen).</li>
 *   <li>Mesas: 8 en 3 sectores — Salón (M-01..M-04), Terraza (T-01..T-03) y
 *       VIP (V-01); 6 AVAILABLE, 1 RESERVED (con reserva ACTIVE futura) y
 *       1 OCCUPIED (coherente con la orden abierta).</li>
 *   <li>Catálogo: 3 categorías, 6 productos (4 simples + 2 compuestos con
 *       {@link Recipe}), 6 insumos con 1 bajo el mínimo (alerta de inventario).</li>
 *   <li>Compras: 2 proveedores y 1 factura de compra con 2 detalles.</li>
 *   <li>Órdenes: 4 en total (1 OPEN sobre la mesa OCCUPIED, 1 SENT con ítems,
 *       2 PAID con Payment + Invoice + InvoiceDetail).</li>
 *   <li>Caja: 1 turno OPEN del cajero con fondo inicial razonable.</li>
 * </ul>
 * Idempotencia: claves naturales (nombre/código/RIF/UUID fijo) con
 * {@code orElseGet}; las tablas sin clave natural (reservas, recetas, compras,
 * turno de caja) se siembran solo cuando están vacías o sin turno abierto.
 * Todo el sembrado corre en una transacción y queda con {@code syncStatus}
 * SYNCED y estampas de tiempo pasadas/plausibles (backdating final).
 */
@Configuration
public class DevDataSeeder implements CommandLineRunner {

    /** UUID fijos del sembrado: claves de idempotencia de las 4 órdenes demo. */
    private static final UUID UUID_ORDER_OPEN = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID UUID_ORDER_SENT = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID UUID_ORDER_PAID_1 = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID UUID_ORDER_PAID_2 = UUID.fromString("44444444-4444-4444-4444-444444444444");

    /** UUID fijos de los ítems de las órdenes demo (clave única order_id + client_uuid). */
    private static final UUID UUID_ITEM_OPEN_1 = UUID.fromString("11111111-1111-1111-1111-111111111112");
    private static final UUID UUID_ITEM_OPEN_2 = UUID.fromString("11111111-1111-1111-1111-111111111113");
    private static final UUID UUID_ITEM_SENT_1 = UUID.fromString("22222222-2222-2222-2222-222222222223");
    private static final UUID UUID_ITEM_SENT_2 = UUID.fromString("22222222-2222-2222-2222-222222222224");
    private static final UUID UUID_ITEM_PAID_1_1 = UUID.fromString("33333333-3333-3333-3333-333333333334");
    private static final UUID UUID_ITEM_PAID_1_2 = UUID.fromString("33333333-3333-3333-3333-333333333335");
    private static final UUID UUID_ITEM_PAID_2_1 = UUID.fromString("44444444-4444-4444-4444-444444444445");
    private static final UUID UUID_ITEM_PAID_2_2 = UUID.fromString("44444444-4444-4444-4444-444444444446");

    /** Tasa IVA del system_config (§8.1): usada en las facturas demo. */
    private static final BigDecimal IVA = new BigDecimal("0.16");
    private static final int SCALE_MONEY = 2;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SectorRepository sectorRepository;

    @Autowired
    private DiningTableRepository diningTableRepository;

    @Autowired
    private PreparationAreaRepository preparationAreaRepository;

    /** (M5 §8.1) Fila única de parámetros globales que la caja consume (RF-30/RF-31). */
    @Autowired
    private SystemConfigRepository systemConfigRepository;

    /** (M7 §6) Reserva formal de ejemplo para el libro de reservas (Fase 7.1). */
    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private SupplyRepository supplyRepository;

    @Autowired
    private RecipeRepository recipeRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private PurchaseInvoiceRepository purchaseInvoiceRepository;

    @Autowired
    private PurchaseDetailRepository purchaseDetailRepository;

    @Autowired
    private CustomerOrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private InvoiceDetailRepository invoiceDetailRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private CashShiftRepository cashShiftRepository;

    /** El sembrado completo corre en una sola transacción (Atomicidad + backdating). */
    @Autowired
    private TransactionTemplate transactionTemplate;

    /** Backdating de estampas de tiempo con JPQL bulk update al final del sembrado. */
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void run(String... args) {
        transactionTemplate.executeWithoutResult(status -> seedAll());
        printSummary();
    }

    // ------------------------------------------------------------------
    // Sembrado principal
    // ------------------------------------------------------------------

    private void seedAll() {
        Map<String, User> users = seedUsers();
        seedSectorsAndTables();
        seedPreparationAreas();
        seedSystemConfig();
        seedReservation();
        Map<String, Category> categories = seedCategories();
        Map<String, Supply> supplies = seedSupplies();
        Map<String, Product> products = seedProducts(categories);
        seedRecipes(products, supplies);
        Map<String, Supplier> suppliers = seedSuppliers();
        seedPurchaseInvoice(suppliers, supplies, users);
        CashShift cashShift = seedCashShift(users);
        seedOrders(products, users, cashShift);
        backdateTimestamps();
    }

    /**
     * Usuarios demo: 1 por rol. Todos usan {@code createIfAbsent} (hallazgo A-1
     * de la auditoría de seguridad): no se duplican y NO se re-normaliza el hash
     * del admin si ya existe (antes se reseteaba admin/admin123 en cada
     * arranque, pisando cualquier cambio de contraseña hecho por el operador).
     */
    private Map<String, User> seedUsers() {
        Role adminRole = roleRepository.findByName("admin")
                .orElseGet(() -> saveSynced(roleRepository, new Role("admin", "Administrador: acceso total al sistema.")));
        Role waiterRole = roleRepository.findByName("waiter")
                .orElseGet(() -> saveSynced(roleRepository, new Role("waiter", "Mesonero: apertura y edición de comandas en salón y atención de mesas.")));
        Role cashierRole = roleRepository.findByName("cashier")
                .orElseGet(() -> saveSynced(roleRepository, new Role("cashier", "Cajero: turnos de caja, cobros y facturación de comandas.")));
        Role kitchenRole = roleRepository.findByName("kitchen")
                .orElseGet(() -> saveSynced(roleRepository, new Role("kitchen", "Cocina/Barra: visualización y preparación de pedidos en pantalla KDS.")));

        Map<String, User> users = new HashMap<>();
        users.put("admin", createIfAbsent("admin", "admin123", "Administrador Principal", adminRole));
        users.put("mesonero", createIfAbsent("mesonero", "mesonero123", "Mesonero de Pruebas", waiterRole));
        users.put("cajero", createIfAbsent("cajero", "cajero123", "Cajero de Pruebas", cashierRole));
        users.put("cocina", createIfAbsent("cocina", "cocina123", "Cocina de Pruebas", kitchenRole));
        return users;
    }

    /**
     * Crea el usuario solo si no existe (no duplica ni resetea su contraseña).
     * Aplica también al admin: la contraseña solo se siembra en el primer
     * arranque; los cambios posteriores del operador se respetan (A-1).
     */
    private User createIfAbsent(String username, String rawPassword, String fullName, Role role) {
        User user = userRepository.findByUsername(username).orElseGet(() -> {
            User created = new User(username, passwordEncoder.encode(rawPassword), fullName, role);
            created.setIsActive(true);
            return userRepository.save(created);
        });
        if (user.getId() != null) {
            System.out.println("DevDataSeeder: usuario '" + username
                    + "' ya existe, se conserva su contraseña actual");
        }
        return user;
    }

    /**
     * Sectores y mesas demo: Salón (M-01..M-04), Terraza (T-01..T-03) y VIP (V-01).
     * Todas nacen AVAILABLE; los estados RESERVED (M-04, por la reserva futura) y
     * OCCUPIED (V-01, por la orden abierta) los aplican los sembrados coherentes.
     * Idempotencia por clave natural: {@code findByName} / {@code findByNumberIdentifier}.
     */
    private void seedSectorsAndTables() {
        Sector salon = sectorRepository.findByName("Salón")
                .orElseGet(() -> saveSynced(sectorRepository, new Sector("Salón")));
        Sector terraza = sectorRepository.findByName("Terraza")
                .orElseGet(() -> saveSynced(sectorRepository, new Sector("Terraza")));
        Sector vip = sectorRepository.findByName("VIP")
                .orElseGet(() -> saveSynced(sectorRepository, new Sector("VIP")));

        saveTableIfAbsent(salon, "M-01", 4);
        saveTableIfAbsent(salon, "M-02", 4);
        saveTableIfAbsent(salon, "M-03", 2);
        saveTableIfAbsent(salon, "M-04", 6);
        saveTableIfAbsent(terraza, "T-01", 4);
        saveTableIfAbsent(terraza, "T-02", 2);
        saveTableIfAbsent(terraza, "T-03", 4);
        saveTableIfAbsent(vip, "V-01", 8);
    }

    /** Crea la mesa demo solo si no existe (estado AVAILABLE, activa). */
    private void saveTableIfAbsent(Sector sector, String numberIdentifier, int capacity) {
        diningTableRepository.findByNumberIdentifier(numberIdentifier)
                .orElseGet(() -> {
                    DiningTable table = new DiningTable();
                    table.setSector(sector);
                    table.setNumberIdentifier(numberIdentifier);
                    table.setCapacity(capacity);
                    table.setStatus(TableStatus.AVAILABLE);
                    table.setIsActive(true);
                    return saveSynced(diningTableRepository, table);
                });
    }

    /**
     * Áreas de preparación de RF-18: «Cocina» y «Barra» activas; los nombres
     * coinciden con los {@code destinationArea} de productos e ítems (KDS).
     */
    private void seedPreparationAreas() {
        preparationAreaRepository.findByName("Cocina")
                .orElseGet(() -> saveArea("Cocina", "Cocina general"));
        preparationAreaRepository.findByName("Barra")
                .orElseGet(() -> saveArea("Barra", "Barra de bebidas"));
    }

    /** Crea un área de preparación demo (activa) con su descripción. */
    private PreparationArea saveArea(String name, String description) {
        PreparationArea area = new PreparationArea();
        area.setName(name);
        area.setDescription(description);
        area.setIsActive(true);
        return saveSynced(preparationAreaRepository, area);
    }

    /**
     * (M5 §8.1) Fila única de {@code system_config} (id = 1): identidad del
     * establecimiento, tasa 36.0000 y alícuotas 16.00/3.00. Reiniciar no duplica
     * ni sobrescribe valores editados por el administrador.
     */
    private void seedSystemConfig() {
        systemConfigRepository.findById(1).orElseGet(() -> {
            SystemConfig config = new SystemConfig();
            config.setCompanyName("Restaurante SIMESA");
            config.setCompanyTaxId("J-00000000-0");
            config.setAddress("Dirección principal del establecimiento");
            config.setPhone("0000-0000000");
            config.setLogoPath(null);
            config.setExchangeRate(new BigDecimal("36.0000"));
            config.setIvaPercentage(new BigDecimal("16.00"));
            config.setIgtfPercentage(new BigDecimal("3.00"));
            config.setSyncStatus("SYNCED");
            return systemConfigRepository.save(config);
        });
    }

    /**
     * Reserva demo única (M7 §6): 1 reserva ACTIVE futura sobre M-04, que justifica
     * la mesa RESERVED. La mesa queda RESERVED solo si estaba AVAILABLE
     * (RN-R2/RN-R3). Idempotencia: sin clave natural → solo si la tabla está vacía.
     */
    private void seedReservation() {
        if (reservationRepository.count() > 0) {
            return;
        }
        DiningTable m04 = diningTableRepository.findByNumberIdentifier("M-04").orElse(null);
        if (m04 == null) {
            return;
        }
        Reservation reservation = new Reservation();
        reservation.setTable(m04);
        reservation.setClientName("Reserva Familiar Pérez");
        reservation.setClientPhone("0414-1111111");
        reservation.setReservationTime(nowUtc().plusHours(26));
        reservation.setStatus(ReservationStatus.ACTIVE);
        saveSynced(reservationRepository, reservation);
        if (m04.getStatus() == TableStatus.AVAILABLE) {
            m04.setStatus(TableStatus.RESERVED);
            saveSynced(diningTableRepository, m04);
        }
    }

    /** Categorías demo (3): Entradas y Platos Fuertes → Cocina; Bebidas → Barra. */
    private Map<String, Category> seedCategories() {
        Map<String, Category> categories = new HashMap<>();
        categories.put("Entradas", saveCategoryIfAbsent("Entradas", "Aperitivos y sopas", "Cocina"));
        categories.put("Platos Fuertes", saveCategoryIfAbsent("Platos Fuertes", "Platos principales", "Cocina"));
        categories.put("Bebidas", saveCategoryIfAbsent("Bebidas", "Bebidas frías y calientes", "Barra"));
        return categories;
    }

    private Category saveCategoryIfAbsent(String name, String description, String destinationArea) {
        return categoryRepository.findByName(name).orElseGet(() -> {
            Category category = new Category();
            category.setName(name);
            category.setDescription(description);
            category.setDestinationArea(destinationArea);
            category.setIsActive(true);
            return saveSynced(categoryRepository, category);
        });
    }

    /**
     * Insumos demo (6) con stock saludable; INS-005 «Pescado Fresco» queda por
     * debajo de su mínimo para mostrar la alerta de inventario.
     */
    private Map<String, Supply> seedSupplies() {
        Map<String, Supply> supplies = new HashMap<>();
        supplies.put("INS-001", saveSupplyIfAbsent("INS-001", "Carne de Res", "kg", "kg", 1, "6.5000", "12.5000", "3.0000"));
        supplies.put("INS-002", saveSupplyIfAbsent("INS-002", "Arroz Blanco", "kg", "kg", 1, "2.6000", "25.0000", "5.0000"));
        supplies.put("INS-003", saveSupplyIfAbsent("INS-003", "Caraotas Negras", "kg", "kg", 1, "3.2000", "8.0000", "2.0000"));
        supplies.put("INS-004", saveSupplyIfAbsent("INS-004", "Harina de Maíz", "kg", "kg", 1, "2.1000", "18.0000", "4.0000"));
        supplies.put("INS-005", saveSupplyIfAbsent("INS-005", "Pescado Fresco", "kg", "kg", 1, "5.8000", "1.5000", "3.0000"));
        supplies.put("INS-006", saveSupplyIfAbsent("INS-006", "Cerveza Nacional", "unidad", "caja", 24, "1.1000", "96.0000", "24.0000"));
        return supplies;
    }

    private Supply saveSupplyIfAbsent(String code, String name, String unitBase, String unitPurchase,
                                      int conversionFactor, String unitCost, String stock, String minStock) {
        Supply existing = supplyRepository.findByCode(code);
        if (existing != null) {
            return existing;
        }
        Supply supply = new Supply();
        supply.setCode(code);
        supply.setName(name);
        supply.setUnitBase(unitBase);
        supply.setUnitPurchase(unitPurchase);
        supply.setConversionFactor(new BigDecimal(conversionFactor));
        supply.setUnitCost(new BigDecimal(unitCost));
        supply.setStockCurrent(new BigDecimal(stock));
        supply.setMinStock(new BigDecimal(minStock));
        supply.setIsActive(true);
        return saveSynced(supplyRepository, supply);
    }

    /**
     * Productos demo (6): 4 simples + 2 compuestos. Idempotencia por nombre.
     */
    private Map<String, Product> seedProducts(Map<String, Category> categories) {
        Map<String, Product> products = new HashMap<>();
        products.put("Sopa de Pescado", saveProductIfAbsent("Sopa de Pescado",
                "Sopa caliente de pescado fresco del día", "5.50", false, "0.00", "Cocina", categories.get("Entradas")));
        products.put("Tequeños", saveProductIfAbsent("Tequeños",
                "Tequeños de queso blanco frito (6 unidades)", "4.00", false, "0.00", "Cocina", categories.get("Entradas")));
        products.put("Pabellón Criollo", saveProductIfAbsent("Pabellón Criollo",
                "Carne mechada, arroz, caraotas y arepa", "12.50", true, "0.00", "Cocina", categories.get("Platos Fuertes")));
        products.put("Pescado Frito con Arroz", saveProductIfAbsent("Pescado Frito con Arroz",
                "Filete de pescado frito con arroz blanco", "14.00", true, "0.00", "Cocina", categories.get("Platos Fuertes")));
        products.put("Agua Mineral 500 ml", saveProductIfAbsent("Agua Mineral 500 ml",
                "Botella de agua mineral", "1.50", false, "50.00", "Barra", categories.get("Bebidas")));
        products.put("Cerveza Nacional", saveProductIfAbsent("Cerveza Nacional",
                "Botella de cerveza nacional bien fría", "3.00", false, "96.00", "Barra", categories.get("Bebidas")));
        return products;
    }

    private Product saveProductIfAbsent(String name, String description, String price, boolean composite,
                                        String stock, String destinationArea, Category category) {
        return productRepository.findByName(name).orElseGet(() -> {
            Product product = new Product();
            product.setCategory(category);
            product.setName(name);
            product.setDescription(description);
            product.setBasePrice(new BigDecimal(price));
            product.setIsComposite(composite);
            product.setStockCurrent(new BigDecimal(stock));
            product.setDestinationArea(destinationArea);
            product.setIsActive(true);
            return saveSynced(productRepository, product);
        });
    }

    /**
     * Recetas de los 2 productos compuestos apuntando a insumos (deducción de
     * inventario). Idempotencia: sin clave natural → solo si {@code recipes} está vacía.
     */
    private void seedRecipes(Map<String, Product> products, Map<String, Supply> supplies) {
        if (recipeRepository.count() > 0) {
            return;
        }
        Product pabellon = products.get("Pabellón Criollo");
        Product pescado = products.get("Pescado Frito con Arroz");
        if (pabellon != null) {
            saveRecipeLine(pabellon, supplies.get("INS-001"), "0.2500");
            saveRecipeLine(pabellon, supplies.get("INS-002"), "0.1500");
            saveRecipeLine(pabellon, supplies.get("INS-003"), "0.1000");
        }
        if (pescado != null) {
            saveRecipeLine(pescado, supplies.get("INS-005"), "0.3000");
            saveRecipeLine(pescado, supplies.get("INS-002"), "0.1200");
        }
    }

    private void saveRecipeLine(Product product, Supply supply, String quantity) {
        if (product == null || supply == null) {
            return;
        }
        Recipe recipe = new Recipe();
        recipe.setProduct(product);
        recipe.setSupply(supply);
        recipe.setQuantity(new BigDecimal(quantity));
        saveSynced(recipeRepository, recipe);
    }

    /** Proveedores demo (2). Idempotencia por RIF ({@code tax_id} único). */
    private Map<String, Supplier> seedSuppliers() {
        Map<String, Supplier> suppliers = new HashMap<>();
        suppliers.put("J-30123456-7", saveSupplierIfAbsent("J-30123456-7", "Distribuidora Alimentos CA",
                "0261-7511234", "ventas@distribuidoraalimentos.com", "Zona Industrial Norte, Galpón 4"));
        suppliers.put("J-40123456-9", saveSupplierIfAbsent("J-40123456-9", "Bebidas del Lago CA",
                "0261-7525678", "pedidos@bebidasdellago.com", "Av. Principal, C.C. Lago, Local 12"));
        return suppliers;
    }

    private Supplier saveSupplierIfAbsent(String taxId, String name, String phone, String email, String address) {
        Supplier existing = supplierRepository.findByTaxId(taxId);
        if (existing != null) {
            return existing;
        }
        Supplier supplier = new Supplier();
        supplier.setTaxId(taxId);
        supplier.setName(name);
        supplier.setPhone(phone);
        supplier.setEmail(email);
        supplier.setAddress(address);
        supplier.setIsActive(true);
        return saveSynced(supplierRepository, supplier);
    }

    /**
     * Factura de compra demo (RF-27): cabecera + 2 detalles válidos (cantidad en
     * unidades de compra y costo por unidad de compra). Sin clave natural → solo
     * si {@code purchase_invoices} está vacía. El stock/costo de los insumos ya
     * refleja el saldo post-compra (no se re-aplica el cálculo del servicio).
     */
    private void seedPurchaseInvoice(Map<String, Supplier> suppliers, Map<String, Supply> supplies,
                                     Map<String, User> users) {
        if (purchaseInvoiceRepository.count() > 0) {
            return;
        }
        Supplier supplier = suppliers.get("J-30123456-7");
        User admin = users.get("admin");
        Supply carne = supplies.get("INS-001");
        Supply arroz = supplies.get("INS-002");
        if (supplier == null || admin == null || carne == null || arroz == null) {
            return;
        }
        PurchaseInvoice invoice = new PurchaseInvoice();
        invoice.setSupplier(supplier);
        invoice.setInvoiceNumber("FAC-2026-0451");
        invoice.setEmissionDate(LocalDate.now(ZoneOffset.UTC).minusDays(1));
        invoice.setTotalAmount(new BigDecimal("52.00"));
        invoice.setUser(admin);
        saveSynced(purchaseInvoiceRepository, invoice);

        savePurchaseDetail(invoice, carne, "4.0000", "6.5000");
        savePurchaseDetail(invoice, arroz, "10.0000", "2.6000");
    }

    private void savePurchaseDetail(PurchaseInvoice invoice, Supply supply, String quantity, String unitCost) {
        PurchaseDetail detail = new PurchaseDetail();
        detail.setInvoice(invoice);
        detail.setSupply(supply);
        detail.setQuantityPurchased(new BigDecimal(quantity));
        detail.setUnitCost(new BigDecimal(unitCost));
        saveSynced(purchaseDetailRepository, detail);
    }

    /**
     * Turno de caja demo: 1 turno OPEN del cajero, abierto hace ~30 h (coherente
     * con las 2 facturas cobradas de ayer dentro del turno), con fondo inicial
     * razonable en LCU y divisas. Idempotencia: solo si el cajero no tiene turno
     * OPEN (RN-08).
     */
    private CashShift seedCashShift(Map<String, User> users) {
        User cajero = users.get("cajero");
        if (cajero == null || cashShiftRepository.existsByUserIdAndStatus(cajero.getId(), CashShiftStatus.OPEN)) {
            return cashShiftRepository.findByUserIdAndStatus(cajero == null ? -1 : cajero.getId(), CashShiftStatus.OPEN)
                    .stream().findFirst().orElse(null);
        }
        CashShift cashShift = new CashShift();
        cashShift.setUser(cajero);
        cashShift.setOpenedAt(nowUtc().minusHours(30));
        cashShift.setClosedAt(null);
        cashShift.setInitialCashLcu(new BigDecimal("200.00"));
        cashShift.setInitialCashFc(new BigDecimal("50.00"));
        cashShift.setFinalCountedCash(null);
        cashShift.setStatus(CashShiftStatus.OPEN);
        return saveSynced(cashShiftRepository, cashShift);
    }

    /**
     * Órdenes demo (4 en total), insertadas vía repositorios respetando relaciones,
     * estados y la lógica de mesas del OrderService:
     * <ol>
     *   <li>OPEN en curso sobre la mesa OCCUPIED (V-01) → mesa OCCUPIED.</li>
     *   <li>SENT (enviada a cocina) con 2 ítems (visibles en la cola KDS).</li>
     *   <li>PAID con su Invoice (FAC-000001), InvoiceDetail y Payment (ayer).</li>
     *   <li>PAID con su Invoice (FAC-000002), InvoiceDetail y Payment (ayer).</li>
     * </ol>
     * Idempotencia: clave natural = {@code client_uuid} fijo por orden.
     */
    private void seedOrders(Map<String, Product> products, Map<String, User> users, CashShift cashShift) {
        User mesonero = users.get("mesonero");
        if (mesonero == null) {
            return;
        }
        Product cerveza = products.get("Cerveza Nacional");
        Product pabellon = products.get("Pabellón Criollo");
        Product sopa = products.get("Sopa de Pescado");
        Product tequenos = products.get("Tequeños");
        Product agua = products.get("Agua Mineral 500 ml");

        // (1) Orden abierta en curso sobre la mesa OCCUPIED (V-01).
        if (orderRepository.findByClientUuid(UUID_ORDER_OPEN).isEmpty()) {
            DiningTable v01 = diningTableRepository.findByNumberIdentifier("V-01").orElse(null);
            if (v01 != null && cerveza != null && pabellon != null) {
                CustomerOrder order = baseOrder(UUID_ORDER_OPEN, v01, mesonero, 2, OrderStatus.OPEN, null);
                saveSynced(orderRepository, order);
                saveOrderItem(order, UUID_ITEM_OPEN_1, cerveza, 2, ItemStatus.PENDING);
                saveOrderItem(order, UUID_ITEM_OPEN_2, pabellon, 1, ItemStatus.PENDING);
                if (v01.getStatus() == TableStatus.AVAILABLE) {
                    v01.setStatus(TableStatus.OCCUPIED);
                    saveSynced(diningTableRepository, v01);
                }
            }
        }

        // (2) Orden enviada a cocina (cola KDS) con 2 ítems.
        if (orderRepository.findByClientUuid(UUID_ORDER_SENT).isEmpty()) {
            DiningTable t01 = diningTableRepository.findByNumberIdentifier("T-01").orElse(null);
            if (t01 != null && pabellon != null && agua != null) {
                CustomerOrder order = baseOrder(UUID_ORDER_SENT, t01, mesonero, 2, OrderStatus.SENT,
                        nowUtc().minusMinutes(45));
                saveSynced(orderRepository, order);
                saveOrderItem(order, UUID_ITEM_SENT_1, pabellon, 1, ItemStatus.PENDING);
                saveOrderItem(order, UUID_ITEM_SENT_2, agua, 2, ItemStatus.PENDING);
            }
        }

        // (3) y (4) Órdenes cobradas/cerradas con su Payment e Invoice (ayer).
        if (cashShift != null) {
            seedPaidOrder(UUID_ORDER_PAID_1, "M-01", mesonero, 2, nowUtc().minusDays(1),
                    new BigDecimal("20.88"), "FAC-000001",
                    new OrderItemSpec(UUID_ITEM_PAID_1_1, sopa, 1),
                    new OrderItemSpec(UUID_ITEM_PAID_1_2, pabellon, 1));
            seedPaidOrder(UUID_ORDER_PAID_2, "M-02", mesonero, 3, nowUtc().minusDays(1).minusMinutes(150),
                    new BigDecimal("11.60"), "FAC-000002",
                    new OrderItemSpec(UUID_ITEM_PAID_2_1, cerveza, 2),
                    new OrderItemSpec(UUID_ITEM_PAID_2_2, tequenos, 1));
        }
    }

    /** Especificación mínima de un ítem de las órdenes cobradas. */
    private record OrderItemSpec(UUID uuid, Product product, int quantity) {
    }

    /** Orden demo base con datos comunes (mesa, mesonero, comensales, estado). */
    private CustomerOrder baseOrder(UUID uuid, DiningTable table, User user, int diners,
                                    OrderStatus status, OffsetDateTime sentAt) {
        CustomerOrder order = new CustomerOrder();
        order.setClientUuid(uuid);
        order.setTable(table);
        order.setUser(user);
        order.setDinersCount(diners);
        order.setClientName(null);
        order.setClientTaxId(null);
        order.setStatus(status);
        order.setSentAt(sentAt);
        return order;
    }

    /** Ítem de orden demo: snapshot de precio del producto y área de destino KDS. */
    private void saveOrderItem(CustomerOrder order, UUID itemUuid, Product product, int quantity,
                               ItemStatus status) {
        OrderItem item = new OrderItem();
        item.setClientUuid(itemUuid);
        item.setOrder(order);
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setUnitPrice(product.getBasePrice());
        item.setStatus(status);
        item.setDestinationArea(product.getDestinationArea());
        saveSynced(orderItemRepository, item);
    }

    /**
     * Orden cobrada: PAID + Invoice (RN-03, correlativo fijo) + InvoiceDetail
     * (snapshot por ítem, RN-01) + Payment en efectivo LCU con IVA 16 %.
     * ElIGTF queda en 0 (no hay efectivo en divisas) y el vuelto en el pago.
     */
    private void seedPaidOrder(UUID orderUuid, String tableNumber, User mesonero, int diners,
                               OffsetDateTime chargedAt, BigDecimal total, String sequentialNumber,
                               OrderItemSpec... items) {
        if (orderRepository.findByClientUuid(orderUuid).isPresent()) {
            return;
        }
        DiningTable table = diningTableRepository.findByNumberIdentifier(tableNumber).orElse(null);
        if (table == null || items.length == 0) {
            return;
        }
        CustomerOrder order = baseOrder(orderUuid, table, mesonero, diners, OrderStatus.PAID, chargedAt.minusMinutes(30));
        order.setClientName("Cliente de Contado");
        order.setClientTaxId("V-00000000-0");
        order.setSentAt(chargedAt.minusMinutes(30));
        saveSynced(orderRepository, order);

        // Ítems entregados con snapshot de precio.
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItemSpec spec : items) {
            if (spec.product() == null) {
                continue;
            }
            saveOrderItem(order, spec.uuid(), spec.product(), spec.quantity(), ItemStatus.DELIVERED);
            subtotal = subtotal.add(spec.product().getBasePrice()
                    .multiply(BigDecimal.valueOf(spec.quantity())));
        }
        subtotal = subtotal.setScale(SCALE_MONEY, RoundingMode.HALF_UP);
        BigDecimal tax = subtotal.multiply(IVA).setScale(SCALE_MONEY, RoundingMode.HALF_UP);
        BigDecimal totalAmount = subtotal.add(tax);

        // Factura correlativa fija (RN-03) dentro del turno abierto.
        SystemConfig config = systemConfigRepository.findById(1).orElse(null);
        Invoice invoice = new Invoice();
        invoice.setOrder(order);
        invoice.setCashShift(cashShiftForInvoice());
        invoice.setSequentialNumber(sequentialNumber);
        invoice.setEmissionDate(chargedAt);
        invoice.setSubtotal(subtotal);
        invoice.setTaxAmount(tax);
        invoice.setIgtfAmount(BigDecimal.ZERO);
        invoice.setTotalAmount(totalAmount);
        invoice.setClientName("Cliente de Contado");
        invoice.setClientTaxId("V-00000000-0");
        invoice.setExchangeRate(config != null ? config.getExchangeRate() : new BigDecimal("36.0000"));
        saveSynced(invoiceRepository, invoice);

        // Snapshot de líneas facturadas (RF-24): una fila por ítem no anulado.
        for (OrderItemSpec spec : items) {
            if (spec.product() == null) {
                continue;
            }
            InvoiceDetail detail = new InvoiceDetail();
            detail.setInvoice(invoice);
            detail.setProductName(spec.product().getName());
            detail.setQuantity(spec.quantity());
            detail.setUnitPrice(spec.product().getBasePrice());
            detail.setSubtotal(spec.product().getBasePrice()
                    .multiply(BigDecimal.valueOf(spec.quantity())).setScale(SCALE_MONEY, RoundingMode.HALF_UP));
            saveSynced(invoiceDetailRepository, detail);
        }

        // Pago en efectivo LCU cubriendo el total; vuelto registrado en el pago.
        // El IGTF queda en 0 (no hay efectivo en divisas).
        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setPaymentMethod(PaymentMethod.CASH_LCU);
        payment.setAmountPaidLcu(total);
        payment.setAmountPaidFc(BigDecimal.ZERO);
        payment.setReferenceNumber(null);
        payment.setChangeGivenLcu(total.subtract(totalAmount).max(BigDecimal.ZERO));
        payment.setChangeGivenFc(BigDecimal.ZERO);
        saveSynced(paymentRepository, payment);
    }

    /**
     * Turno usado por las facturas demo: el turno OPEN del cajero (abierto ~30 h
     * atrás, coherente con facturas de ayer).
     */
    private CashShift cashShiftForInvoice() {
        User cajero = userRepository.findByUsername("cajero").orElse(null);
        if (cajero == null) {
            return null;
        }
        return cashShiftRepository
                .findByUserIdAndStatus(cajero.getId(), CashShiftStatus.OPEN)
                .stream().findFirst().orElse(null);
    }

    /**
     * Backdating de estampas de tiempo (created_at/updated_at) de las órdenes,
     * ítems, facturas, detalles, pagos, compra y turno demo: PrePersist sella
     * "ahora", por lo que al final se re-sellan con JPQL para dejar la línea de
     * tiempo plausible (facturas/pagos de ayer, orden abierta de hoy).
     */
    private void backdateTimestamps() {
        entityManager.flush();
        OffsetDateTime yesterdayNoon = nowUtc().minusDays(1);
        OffsetDateTime yesterdayEarlier = nowUtc().minusDays(1).minusMinutes(150);
        OffsetDateTime recentOpen = nowUtc().minusMinutes(20);
        OffsetDateTime recentSent = nowUtc().minusMinutes(45);

        backdateByUuid(CustomerOrder.class, "CustomerOrder", UUID_ORDER_OPEN, recentOpen);
        backdateByUuid(CustomerOrder.class, "CustomerOrder", UUID_ORDER_SENT, recentSent);
        backdateByUuid(CustomerOrder.class, "CustomerOrder", UUID_ORDER_PAID_1, yesterdayNoon);
        backdateByUuid(CustomerOrder.class, "CustomerOrder", UUID_ORDER_PAID_2, yesterdayEarlier);

        backdateItemsByOrderUuid(UUID_ITEM_OPEN_1, recentOpen);
        backdateItemsByOrderUuid(UUID_ITEM_OPEN_2, recentOpen);
        backdateItemsByOrderUuid(UUID_ITEM_SENT_1, recentSent);
        backdateItemsByOrderUuid(UUID_ITEM_SENT_2, recentSent);
        backdateItemsByOrderUuid(UUID_ITEM_PAID_1_1, yesterdayNoon);
        backdateItemsByOrderUuid(UUID_ITEM_PAID_1_2, yesterdayNoon);
        backdateItemsByOrderUuid(UUID_ITEM_PAID_2_1, yesterdayEarlier);
        backdateItemsByOrderUuid(UUID_ITEM_PAID_2_2, yesterdayEarlier);

        backdateInvoice("FAC-000001", yesterdayNoon);
        backdateInvoice("FAC-000002", yesterdayEarlier);
        backdateByNumber(InvoiceDetail.class, "InvoiceDetail", "invoice.sequentialNumber",
                "FAC-000001", yesterdayNoon);
        backdateByNumber(InvoiceDetail.class, "InvoiceDetail", "invoice.sequentialNumber",
                "FAC-000002", yesterdayEarlier);
        backdateByNumber(Payment.class, "Payment", "invoice.sequentialNumber", "FAC-000001", yesterdayNoon);
        backdateByNumber(Payment.class, "Payment", "invoice.sequentialNumber", "FAC-000002", yesterdayEarlier);

        backdateByField(PurchaseInvoice.class, "PurchaseInvoice", "invoiceNumber", "FAC-2026-0451",
                nowUtc().minusDays(1));
        cashShiftRepository.findByUserIdAndStatus(
                        userRepository.findByUsername("cajero").map(User::getId).orElse(-1),
                        CashShiftStatus.OPEN)
                .stream().findFirst()
                .ifPresent(shift -> backdateById(CashShift.class, "CashShift", shift.getId(), nowUtc().minusHours(30)));
    }

    /** JPQL bulk update genérico: re-sella created_at/updated_at por id. */
    private void backdateById(Class<?> entity, String entityName, Integer id, OffsetDateTime time) {
        entityManager.createQuery(
                        "UPDATE " + entityName + " e SET e.createdAt = :t, e.updatedAt = :t WHERE e.id = :id")
                .setParameter("t", time)
                .setParameter("id", id)
                .executeUpdate();
    }

    /** Re-sellado por UUID de comanda (órdenes). */
    private void backdateByUuid(Class<?> entity, String entityName, UUID uuid, OffsetDateTime time) {
        entityManager.createQuery(
                        "UPDATE " + entityName + " e SET e.createdAt = :t, e.updatedAt = :t WHERE e.clientUuid = :u")
                .setParameter("t", time)
                .setParameter("u", uuid)
                .executeUpdate();
    }

    /** Re-sellado de ítems de una orden demo (subconsulta por client_uuid). */
    private void backdateItemsByOrderUuid(UUID itemUuid, OffsetDateTime time) {
        entityManager.createQuery(
                        "UPDATE OrderItem i SET i.createdAt = :t, i.updatedAt = :t WHERE i.clientUuid = :u")
                .setParameter("t", time)
                .setParameter("u", itemUuid)
                .executeUpdate();
    }

    /** Re-sellado de factura por correlativo (RN-03). */
    private void backdateInvoice(String sequentialNumber, OffsetDateTime time) {
        entityManager.createQuery(
                        "UPDATE Invoice i SET i.createdAt = :t, i.updatedAt = :t WHERE i.sequentialNumber = :n")
                .setParameter("t", time)
                .setParameter("n", sequentialNumber)
                .executeUpdate();
    }

    /** Re-sellado por factura (detalle/pago → correlativo de la factura, vía subconsulta). */
    private void backdateByNumber(Class<?> entity, String entityName, String path,
                                  String sequentialNumber, OffsetDateTime time) {
        entityManager.createQuery(
                        "UPDATE " + entityName + " e SET e.createdAt = :t, e.updatedAt = :t "
                                + "WHERE e." + path.split("\\.")[0] + ".id IN "
                                + "(SELECT i.id FROM Invoice i WHERE i.sequentialNumber = :n)")
                .setParameter("t", time)
                .setParameter("n", sequentialNumber)
                .executeUpdate();
    }

    /** Re-sellado por campo simple (compra demo). */
    private void backdateByField(Class<?> entity, String entityName, String field, String value,
                                 OffsetDateTime time) {
        entityManager.createQuery(
                        "UPDATE " + entityName + " e SET e.createdAt = :t, e.updatedAt = :t WHERE e." + field + " = :v")
                .setParameter("t", time)
                .setParameter("v", value)
                .executeUpdate();
    }

    /** Hora UTC actual (patrón Auditable). */
    private OffsetDateTime nowUtc() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    /**
     * Guarda la entidad y fija {@code syncStatus = SYNCED}: el {@code @PrePersist}
     * de {@link com.simesa.backend.model.Auditable} sella PENDING al insertar, así
     * que el segundo {@code save} (UPDATE) consolida el estado sincronizado.
     */
    private <E extends com.simesa.backend.model.Auditable, ID> E saveSynced(
            org.springframework.data.jpa.repository.JpaRepository<E, ID> repository, E entity) {
        E saved = repository.save(entity);
        saved.setSyncStatus("SYNCED");
        return repository.save(saved);
    }

    /** Resumen en consola con los conteos exactos del build. */
    private void printSummary() {
        long available = diningTableRepository.findAll().stream()
                .filter(t -> t.getStatus() == TableStatus.AVAILABLE).count();
        long reserved = diningTableRepository.findAll().stream()
                .filter(t -> t.getStatus() == TableStatus.RESERVED).count();
        long occupied = diningTableRepository.findAll().stream()
                .filter(t -> t.getStatus() == TableStatus.OCCUPIED).count();
        System.out.println("DevDataSeeder: usuarios demo listos (admin, mesonero, cajero, cocina; "
                + "cada uno solo se crea si no existe y se conserva su contraseña)");
        System.out.println("DevDataSeeder: 3 sectores y 8 mesas (" + available + " AVAILABLE, "
                + reserved + " RESERVED, " + occupied + " OCCUPIED)");
        System.out.println("DevDataSeeder: 2 áreas de preparación de ejemplo listas");
        System.out.println("DevDataSeeder: configuración del sistema lista");
        System.out.println("DevDataSeeder: 1 reserva ACTIVE futura (mesa M-04 RESERVED)");
        System.out.println("DevDataSeeder: catálogo listo — " + categoryRepository.count()
                + " categorías, " + productRepository.count() + " productos (2 compuestos), "
                + supplyRepository.count() + " insumos (1 bajo mínimo), "
                + recipeRepository.count() + " líneas de receta");
        System.out.println("DevDataSeeder: compras listas — " + supplierRepository.count()
                + " proveedores, " + purchaseInvoiceRepository.count() + " factura de compra con "
                + purchaseDetailRepository.count() + " detalles");
        System.out.println("DevDataSeeder: órdenes listas — " + orderRepository.count()
                + " órdenes (1 OPEN, 1 SENT, 2 PAID), " + invoiceRepository.count()
                + " facturas, " + paymentRepository.count() + " pagos");
        System.out.println("DevDataSeeder: 1 turno de caja OPEN del cajero (fondo inicial 200.00 LCU / 50.00 FC)");
    }
}
