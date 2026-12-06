package pt.ua.cantinago.catalog.api;

import java.util.List;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;

/** {@code windows}: service hours; {@code orderWindows}: when it takes orders (US2.3). */
public record VendorDto(Long id, String name, boolean openNow, List<ServiceWindow> windows,
        List<ServiceWindow> orderWindows) {

    static VendorDto from(Vendor v, boolean openNow) {
        return new VendorDto(v.getId(), v.getName(), openNow, v.getWindows(), v.getOrderWindows());
    }
}
