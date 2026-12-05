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
        this.staff = new HashSet<>(staff);
    }

    /** BR16 */
    public ServiceHours hours() {
        return new ServiceHours(windows);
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
}
