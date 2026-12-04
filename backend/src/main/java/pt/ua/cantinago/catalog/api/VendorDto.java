package pt.ua.cantinago.catalog.api;

import java.util.List;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;

public record VendorDto(Long id, String name, boolean openNow, List<ServiceWindow> windows) {

    static VendorDto from(Vendor v, boolean openNow) {
        return new VendorDto(v.getId(), v.getName(), openNow, v.getWindows());
    }
}
