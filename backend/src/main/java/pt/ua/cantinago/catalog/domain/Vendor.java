package pt.ua.cantinago.catalog.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A point of sale (canteen or bar) with its service hours and staff (Product Specs, 3.4). */
@Entity
@Table(name = "vendors")
public class Vendor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    /** SCRUM-49: position of the point of sale; null when unknown. */
    private Double latitude;
    private Double longitude;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "vendor_hours", joinColumns = @JoinColumn(name = "vendor_id"))
    @OrderBy("opensAt")
    private List<ServiceWindow> windows = new ArrayList<>();

    /** US2.3: when it takes orders, within the service windows. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "vendor_order_hours", joinColumns = @JoinColumn(name = "vendor_id"))
    @OrderBy("opensAt")
    private List<ServiceWindow> orderWindows = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "vendor_staff", joinColumns = @JoinColumn(name = "vendor_id"))
    @Column(name = "user_id")
    private Set<Long> staff = new HashSet<>();

    protected Vendor() {
        // JPA
    }

    public Vendor(String name, List<ServiceWindow> windows, Set<Long> staff) {
        this.name = name;
        this.windows = new ArrayList<>(windows);
        this.orderWindows = new ArrayList<>(windows);
        this.staff = new HashSet<>(staff);
    }

    /** BR16 */
    public ServiceHours hours() {
        return new ServiceHours(windows);
    }

    /** US2.3, BR16: delivery times the point of sale takes orders for. */
    public ServiceHours orderHours() {
        return new ServiceHours(orderWindows);
    }

    /**
     * US2.3: each window lies inside a service window, ends included, and they do not overlap. None
     * means no orders are taken.
     */
    public void setOrderWindows(List<ServiceWindow> chosen) {
        List<ServiceWindow> sorted = chosen.stream().sorted(Comparator.comparing(ServiceWindow::opensAt)).toList();
        for (ServiceWindow w : sorted) {
            boolean inside = windows.stream().anyMatch(s -> !w.opensAt().isBefore(s.opensAt())
                    && !w.closesAt().isAfter(s.closesAt()));
            if (!inside) {
                throw new IllegalArgumentException("Orders are taken only within the service hours");
            }
        }
        for (int i = 1; i < sorted.size(); i++) {
            if (!sorted.get(i).opensAt().isAfter(sorted.get(i - 1).closesAt())) {
                throw new IllegalArgumentException("The ordering windows overlap");
            }
        }
        orderWindows.clear();
        orderWindows.addAll(sorted);
    }

    public boolean hasStaff(long userId) {
        return staff.contains(userId);
    }

    public Long getId() {
        return id;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getName() {
        return name;
    }

    public List<ServiceWindow> getWindows() {
        return List.copyOf(windows);
    }

    public List<ServiceWindow> getOrderWindows() {
        return List.copyOf(orderWindows);
    }
}
