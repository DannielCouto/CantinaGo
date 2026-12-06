package pt.ua.cantinago.orders.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/** A campus building with its rooms, to pick a delivery location from a list (US8.1). */
@Entity
@Table(name = "buildings")
public class Building {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private double latitude;
    private double longitude;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "building_rooms", joinColumns = @JoinColumn(name = "building_id"))
    @OrderColumn(name = "position")
    @Column(name = "room")
    private List<String> rooms = new ArrayList<>();

    /** SCRUM-52: null when not known. */
    @Embedded
    private Entrance entrance;

    protected Building() {
        // JPA
    }

    public Building(String name, double latitude, double longitude, List<String> rooms) {
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.rooms = new ArrayList<>(rooms);
    }

    public boolean hasRoom(String room) {
        return rooms.contains(room);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public Entrance getEntrance() {
        return entrance;
    }

    public List<String> getRooms() {
        return List.copyOf(rooms);
    }
}
