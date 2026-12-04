package pt.ua.cantinago.catalog.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** A dish or item on a point of sale's menu (US2.1). */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long vendorId;
    private String name;
    private String description;
    private BigDecimal price;

    /** US2.2: a sold-out product cannot be ordered. */
    private boolean soldOut;

    /** US2.1: the weekdays it is served on; none means every day. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_days", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "weekday")
    @Enumerated(EnumType.STRING)
    private Set<DayOfWeek> days = new HashSet<>();

    protected Product() {
        // JPA
    }

    /** A product served every day. */
    public Product(long vendorId, String name, String description, BigDecimal price) {
        this(vendorId, name, description, price, Set.of());
    }

    public Product(long vendorId, String name, String description, BigDecimal price, Set<DayOfWeek> days) {
        this.vendorId = vendorId;
        this.name = name;
        this.description = description;
        this.price = price;
        this.days = new HashSet<>(days);
    }

    public boolean isServedOn(LocalDate date) {
        return days.isEmpty() || days.contains(date.getDayOfWeek());
    }

    public Long getId() {
        return id;
    }

    public long getVendorId() {
        return vendorId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public boolean isSoldOut() {
        return soldOut;
    }

    public void setSoldOut(boolean soldOut) {
        this.soldOut = soldOut;
    }
}
